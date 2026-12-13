package com.xdotdex.dexbrowser;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Tiny localhost HTTP proxy that resolves hostnames through a chosen
 * DNS-over-HTTPS (DoH) provider. Android WebView has no public DoH API,
 * so DexBrowser points WebView's proxy override at this local server:
 * CONNECT (HTTPS) and absolute-URI (HTTP) requests are tunnelled to the
 * IP returned by the DoH JSON API. Falls back to system DNS on failure.
 * No dependencies beyond org.json / java.net.
 */
class DnsProxy {
    private final String dohUrl;
    private ServerSocket server;
    private Thread acceptThread;
    private volatile boolean running;
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "dex-dns-conn");
        t.setDaemon(true);
        return t;
    });
    private final ConcurrentHashMap<String, Object[]> cache = new ConcurrentHashMap<>();

    DnsProxy(String dohUrl) { this.dohUrl = dohUrl; }

    /** Starts listening on 127.0.0.1 (ephemeral port). Returns the port. */
    synchronized int start() throws IOException {
        if (running) return server.getLocalPort();
        server = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        running = true;
        acceptThread = new Thread(() -> {
            while (running) {
                try {
                    Socket c = server.accept();
                    pool.execute(() -> handle(c));
                } catch (IOException e) {
                    if (!running) break;
                } catch (RejectedExecutionException e) {
                    break;
                }
            }
        }, "dex-dns-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return server.getLocalPort();
    }

    synchronized void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        pool.shutdownNow();
        cache.clear();
    }

    private void handle(Socket client) {
        Socket upstream = null;
        try {
            client.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(client.getInputStream());
            String requestLine = readLine(in);
            if (requestLine == null) return;
            List<String> headers = new ArrayList<>();
            String line;
            long contentLength = 0;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                headers.add(line);
                String low = line.toLowerCase(Locale.US);
                if (low.startsWith("content-length:"))
                    try { contentLength = Long.parseLong(low.substring(15).trim()); }
                    catch (NumberFormatException ignored) {}
            }
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0], target = parts[1];

            String host;
            int port;
            if (method.equalsIgnoreCase("CONNECT")) {
                int colon = target.lastIndexOf(':');
                host = colon > 0 ? target.substring(0, colon) : target;
                port = colon > 0 ? parsePort(target.substring(colon + 1), 443) : 443;
                upstream = connect(host, port);
                OutputStream out = client.getOutputStream();
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n"
                        .getBytes(StandardCharsets.US_ASCII));
                out.flush();
            } else {
                // Plain HTTP: target is an absolute URI.
                URL url;
                try { url = new URL(target); }
                catch (MalformedURLException e) { sendError(client, 400); return; }
                host = url.getHost();
                port = url.getPort() > 0 ? url.getPort() : 80;
                upstream = connect(host, port);
                String path = url.getFile().isEmpty() ? "/" : url.getFile();
                OutputStream up = upstream.getOutputStream();
                StringBuilder sb = new StringBuilder();
                sb.append(method).append(' ').append(path).append(" HTTP/1.1\r\n");
                boolean hasHost = false;
                for (String h : headers) {
                    String low = h.toLowerCase(Locale.US);
                    if (low.startsWith("proxy-connection:") || low.startsWith("proxy-authorization:"))
                        continue;
                    if (low.startsWith("host:")) hasHost = true;
                    sb.append(h).append("\r\n");
                }
                if (!hasHost) sb.append("Host: ").append(host).append("\r\n");
                sb.append("\r\n");
                up.write(sb.toString().getBytes(StandardCharsets.US_ASCII));
                if (contentLength > 0) copyN(in, up, contentLength);
                up.flush();
            }
            tunnel(client, upstream);
        } catch (Exception e) {
            try { sendError(client, 502); } catch (Exception ignored) {}
        } finally {
            closeQuietly(upstream);
            closeQuietly(client);
        }
    }

    private Socket connect(String host, int port) throws IOException {
        InetAddress addr = resolve(host);
        Socket s = new Socket();
        s.connect(new InetSocketAddress(addr, port), 15000);
        s.setTcpNoDelay(true);
        return s;
    }

    /** DoH resolve with TTL cache; falls back to system DNS. */
    private InetAddress resolve(String host) throws IOException {
        if (isIpLiteral(host)) return InetAddress.getByName(host);
        Object[] hit = cache.get(host);
        if (hit != null && (Long) hit[1] > System.currentTimeMillis())
            return (InetAddress) hit[0];
        try {
            InetAddress addr = dohQuery(host, 1);          // A
            if (addr == null) addr = dohQuery(host, 28);    // AAAA
            if (addr != null) return addr;
        } catch (Exception ignored) {}
        return InetAddress.getByName(host);  // system DNS fallback
    }

    private InetAddress dohQuery(String host, int type) throws Exception {
        String q = dohUrl + (dohUrl.contains("?") ? "&" : "?")
                + "name=" + URLEncoder.encode(host, "UTF-8") + "&type=" + type;
        HttpsURLConnection c = (HttpsURLConnection) new URL(q).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setRequestProperty("Accept", "application/dns-json");
        if (c.getResponseCode() != 200) return null;
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
            String l; while ((l = r.readLine()) != null) sb.append(l);
        }
        JSONArray answers = new JSONObject(sb.toString()).optJSONArray("Answer");
        if (answers == null) return null;
        for (int i = 0; i < answers.length(); i++) {
            JSONObject a = answers.optJSONObject(i);
            if (a == null || a.optInt("type") != type) continue;
            String data = a.optString("data", "").trim();
            if (data.isEmpty()) continue;
            InetAddress addr = InetAddress.getByName(data);
            long ttlMs = Math.max(30, Math.min(3600, a.optLong("TTL", 300))) * 1000L;
            cache.put(host, new Object[]{addr, System.currentTimeMillis() + ttlMs});
            return addr;
        }
        return null;
    }

    private void tunnel(Socket a, Socket b) {
        Thread t = new Thread(() -> pipe(a, b), "dex-dns-pipe");
        t.setDaemon(true);
        t.start();
        pipe(b, a);
        closeQuietly(a);
        closeQuietly(b);
    }

    private void pipe(Socket from, Socket to) {
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); out.flush(); }
        } catch (IOException ignored) {}
        try { to.shutdownOutput(); } catch (Exception ignored) {}
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int c, prev = -1;
        while ((c = in.read()) != -1) {
            if (prev == '\r' && c == '\n') {
                byte[] b = buf.toByteArray();
                return new String(b, 0, Math.max(0, b.length - 1), StandardCharsets.US_ASCII);
            }
            buf.write(c);
            prev = c;
            if (buf.size() > 16384) break;
        }
        return buf.size() == 0 ? null : buf.toString("US-ASCII");
    }

    private static void copyN(InputStream in, OutputStream out, long n) throws IOException {
        byte[] buf = new byte[8192];
        while (n > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, n));
            if (r < 0) break;
            out.write(buf, 0, r);
            n -= r;
        }
    }

    private static void sendError(Socket s, int code) {
        try {
            s.getOutputStream().write(("HTTP/1.1 " + code + " Error\r\nContent-Length: 0\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
        } catch (IOException ignored) {}
    }

    private static int parsePort(String s, int def) {
        try { int p = Integer.parseInt(s.trim()); return p > 0 && p <= 65535 ? p : def; }
        catch (NumberFormatException e) { return def; }
    }

    private static boolean isIpLiteral(String host) {
        return host.matches("[0-9.]+") || host.contains(":");
    }

    private static void closeQuietly(Socket s) {
        try { if (s != null) s.close(); } catch (IOException ignored) {}
    }
}
