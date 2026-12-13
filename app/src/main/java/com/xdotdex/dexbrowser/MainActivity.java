package com.xdotdex.dexbrowser;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.URLEncoder;
import java.util.*;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String HOME = "dex://home";
    private static final int REQ_EXPORT = 1001;
    private static final int REQ_IMPORT = 1002;
    private static final int BACKUP_VERSION = 1;
    private static final String[] AD_HOSTS = {
        "doubleclick.net","googlesyndication.com","googleadservices.com","adservice.google.com",
        "amazon-adsystem.com","ads.yahoo.com","adnxs.com","criteo.com","taboola.com","outbrain.com",
        "scorecardresearch.com","moatads.com","adsrvr.org","rubiconproject.com","pubmatic.com",
        "openx.net","smartadserver.com","adcolony.com","applovin.com","unityads.unity3d.com",
        "vungle.com","inmobi.com","mopub.com","chartboost.com","popads.net","propellerads.com",
        "adsterra.com","exoclick.com","juicyads.com","trafficjunky.net","adsco.re","mgid.com"
    };
    private final List<WebView> tabs = new ArrayList<>();
    private int current = 0;
    private FrameLayout container;
    private EditText urlBar;
    private ProgressBar progress;
    private TextView tabCount;
    private SharedPreferences prefs;
    private boolean night, desktop, adblock = true;
    private String mobileUA;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("dex", MODE_PRIVATE);
        night = prefs.getBoolean("night", false);
        desktop = prefs.getBoolean("desktop", false);
        adblock = prefs.getBoolean("adblock", true);
        applySavedProxy(false);
        buildUi();
        String start = getIntent() != null && getIntent().getData() != null
                ? getIntent().getDataString() : HOME;
        newTab(start);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(night ? 0xFF111111 : 0xFFFFFFFF);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));

        urlBar = new EditText(this);
        urlBar.setHint("Search or type URL");
        urlBar.setSingleLine(true);
        urlBar.setTextSize(15);
        urlBar.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        urlBar.setOnEditorActionListener((v, id, e) -> { loadInput(urlBar.getText().toString()); return true; });
        urlBar.setOnFocusChangeListener((v, f) -> { if (f) urlBar.selectAll(); });
        bar.addView(urlBar, new LinearLayout.LayoutParams(0, dp(44), 1));

        tabCount = btn("1", v -> showTabs());
        bar.addView(tabCount);
        bar.addView(btn("☰", v -> showMenu()));
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER);
        bottom.addView(btn("◀", v -> { WebView w = web(); if (w.canGoBack()) w.goBack(); }), weight());
        bottom.addView(btn("▶", v -> { WebView w = web(); if (w.canGoForward()) w.goForward(); }), weight());
        bottom.addView(btn("⌂", v -> load(HOME)), weight());
        bottom.addView(btn("↻", v -> web().reload()), weight());
        bottom.addView(btn("＋", v -> newTab(HOME)), weight());
        root.addView(bottom);
        setContentView(root);
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, dp(48), 1); }

    private Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(16); b.setOnClickListener(l);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setTextColor(night ? Color.WHITE : 0xFF111111);
        return b;
    }

    private WebView web() { return tabs.get(current); }

    private WebView makeWebView() {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        mobileUA = s.getUserAgentString();
        applyUa(s);
        if (Build.VERSION.SDK_INT >= 29) s.setForceDark(night ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);

        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("dex://")) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception ignored) {}
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("dex://home")) return homeResponse();
                if (adblock && isAd(r.getUrl().getHost()))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public void onPageFinished(WebView v, String u) {
                if (v == web()) { urlBar.setText(u.startsWith("dex://") ? "" : u); progress.setVisibility(View.GONE); }
                if (!u.startsWith("dex://")) addHistory(v.getTitle(), u);
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                if (v == web()) { progress.setProgress(p); progress.setVisibility(p >= 100 ? View.GONE : View.VISIBLE); }
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                cb.onReceiveValue(null); return true;
            }
        });
        w.setDownloadListener((url, ua, cd, mime, len) -> download(url, mime));
        w.setOnLongClickListener(v -> {
            WebView.HitTestResult r = w.getHitTestResult();
            if (r != null && r.getExtra() != null && (r.getType() == WebView.HitTestResult.SRC_ANCHOR_TYPE
                    || r.getType() == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)) {
                String link = r.getExtra();
                new AlertDialog.Builder(this).setTitle(link)
                    .setItems(new String[]{"Open in new tab", "Copy link", "Download"}, (d, i) -> {
                        if (i == 0) newTab(link);
                        else if (i == 1) ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                .setPrimaryClip(ClipData.newPlainText("link", link));
                        else download(link, null);
                    }).show();
                return true;
            }
            return false;
        });
        return w;
    }

    private void applyUa(WebSettings s) {
        if (desktop) s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36");
        else if (mobileUA != null) s.setUserAgentString(mobileUA);
    }

    private boolean isAd(String host) {
        if (host == null) return false;
        for (String h : AD_HOSTS) if (host.equals(h) || host.endsWith("." + h)) return true;
        return false;
    }

    private WebResourceResponse homeResponse() {
        String bg = night ? "#111" : "#fff", fg = night ? "#eee" : "#111";
        String[][] sites = {{"Google","https://www.google.com"},{"YouTube","https://m.youtube.com"},
            {"Telegram","https://web.telegram.org"},{"GitHub","https://github.com"},
            {"X","https://x.com"},{"Facebook","https://m.facebook.com"},
            {"Binance","https://www.binance.com"},{"Wikipedia","https://en.wikipedia.org"}};
        StringBuilder sb = new StringBuilder("<html><head><meta name=viewport content='width=device-width,initial-scale=1'>")
            .append("<style>body{font-family:sans-serif;background:").append(bg).append(";color:").append(fg)
            .append(";text-align:center;padding:24px}h1{font-size:30px}.g{display:grid;grid-template-columns:repeat(4,1fr);gap:14px;margin-top:26px}")
            .append("a{color:").append(fg).append(";text-decoration:none;font-size:13px}.i{width:52px;height:52px;line-height:52px;margin:auto;border-radius:14px;background:#22c55e;color:#fff;font-size:22px;font-weight:bold}</style></head><body>")
            .append("<h1>DexBrowser</h1><p>Fast &amp; light</p><div class=g>");
        for (String[] s : sites)
            sb.append("<a href='").append(s[1]).append("'><div class=i>").append(s[0].charAt(0))
              .append("</div>").append(s[0]).append("</a>");
        sb.append("</div></body></html>");
        return new WebResourceResponse("text/html", "utf-8",
                new ByteArrayInputStream(sb.toString().getBytes()));
    }

    private void newTab(String url) {
        WebView w = makeWebView();
        tabs.add(w);
        current = tabs.size() - 1;
        showCurrent();
        load(url);
    }

    private void showCurrent() {
        container.removeAllViews();
        container.addView(web(), new FrameLayout.LayoutParams(-1, -1));
        tabCount.setText(String.valueOf(tabs.size()));
        String u = web().getUrl();
        urlBar.setText(u == null || u.startsWith("dex://") ? "" : u);
    }

    private void load(String url) { web().loadUrl(url); }

    private void loadInput(String input) {
        String q = input.trim();
        if (q.isEmpty()) return;
        if (!q.contains(" ") && q.contains(".")) {
            load(q.startsWith("http") ? q : "https://" + q);
        } else {
            try { load("https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8")); }
            catch (Exception e) { load("https://www.google.com/search?q=" + q); }
        }
    }

    private void download(String url, String mime) {
        try {
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            String name = URLUtil.guessFileName(url, null, mime);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            r.setTitle(name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            toast("Downloading " + name);
        } catch (Exception e) { toast("Download failed"); }
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private List<String[]> readList(String key) {
        List<String[]> out = new ArrayList<>();
        String raw = prefs.getString(key, "");
        if (!raw.isEmpty()) for (String line : raw.split("\n")) {
            String[] p = line.split("\t", 2); if (p.length == 2) out.add(p);
        }
        return out;
    }
    private void writeList(String key, List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        for (String[] p : list) sb.append(p[0].replace("\n"," ")).append("\t").append(p[1]).append("\n");
        prefs.edit().putString(key, sb.toString()).apply();
    }
    private void addHistory(String title, String url) {
        List<String[]> h = readList("history");
        h.removeIf(p -> p[1].equals(url));
        h.add(0, new String[]{TextUtils.isEmpty(title) ? url : title, url});
        while (h.size() > 200) h.remove(h.size() - 1);
        writeList("history", h);
    }

    private void showList(String key, String title) {
        List<String[]> list = readList(key);
        if (list.isEmpty()) { toast("Empty"); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i)[0] + "\n" + list.get(i)[1];
        new AlertDialog.Builder(this).setTitle(title).setItems(names, (d, i) -> load(list.get(i)[1]))
            .setNeutralButton("Clear", (d, i) -> writeList(key, new ArrayList<>()))
            .setNegativeButton("Close", null).show();
    }

    private void showTabs() {
        String[] names = new String[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) {
            String t = tabs.get(i).getTitle();
            names[i] = (i == current ? "● " : "○ ") + (TextUtils.isEmpty(t) ? "Home" : t);
        }
        new AlertDialog.Builder(this).setTitle("Tabs").setItems(names, (d, i) -> { current = i; showCurrent(); })
            .setPositiveButton("New tab", (d, i) -> newTab(HOME))
            .setNeutralButton("Close current", (d, i) -> {
                if (tabs.size() > 1) { tabs.remove(current).destroy(); current = Math.max(0, current - 1); showCurrent(); }
            }).setNegativeButton("Cancel", null).show();
    }

    private void findInPage() {
        EditText e = new EditText(this); e.setHint("Find in page");
        new AlertDialog.Builder(this).setTitle("Find").setView(e)
            .setPositiveButton("Find", (d, i) -> web().findAllAsync(e.getText().toString()))
            .setNeutralButton("Next", (d, i) -> web().findNext(true))
            .setNegativeButton("Close", (d, i) -> web().clearMatches()).show();
    }

    private boolean proxySupported() {
        return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
    }

    /** Applies the saved proxy (if enabled) process-wide via AndroidX ProxyController.
     *  Rule scheme carries the type: http://, https://, socks4:// or socks5:// host:port. */
    private void applySavedProxy(boolean notify) {
        if (!proxySupported()) {
            if (notify) toast("Proxy not supported on this WebView");
            return;
        }
        boolean enabled = prefs.getBoolean("proxy_enabled", false);
        String host = prefs.getString("proxy_host", "").trim();
        int port = prefs.getInt("proxy_port", 0);
        String type = prefs.getString("proxy_type", "http");
        String user = prefs.getString("proxy_user", "").trim();
        String pass = prefs.getString("proxy_pass", "");
        java.util.concurrent.Executor ui = r -> runOnUiThread(r);
        if (enabled && !host.isEmpty() && port >= 1 && port <= 65535) {
            String auth = "";
            if (!user.isEmpty() && (type.equals("http") || type.equals("https"))) {
                try {
                    auth = URLEncoder.encode(user, "UTF-8") + ":"
                            + URLEncoder.encode(pass, "UTF-8") + "@";
                } catch (Exception ignored) {}
            }
            String rule = type + "://" + auth + host + ":" + port;
            ProxyConfig config = new ProxyConfig.Builder()
                    .addProxyRule(rule)
                    .build();
            ProxyController.getInstance().setProxyOverride(config, ui, () -> {
                if (notify) { toast("Proxy ON: " + type.toUpperCase() + " " + host + ":" + port); if (!tabs.isEmpty()) web().reload(); }
            });
        } else {
            ProxyController.getInstance().clearProxyOverride(ui, () -> {
                if (notify) { toast("Proxy OFF"); if (!tabs.isEmpty()) web().reload(); }
            });
        }
    }

    private void showProxyDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);

        CheckBox enable = new CheckBox(this);
        enable.setText("Use proxy");
        enable.setChecked(prefs.getBoolean("proxy_enabled", false));
        box.addView(enable);

        final String[] types = {"http", "https", "socks4", "socks5"};
        final String[] typeLabels = {"HTTP", "HTTPS", "SOCKS4", "SOCKS5"};
        Spinner typeIn = new Spinner(this);
        typeIn.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, typeLabels));
        int savedType = Arrays.asList(types).indexOf(prefs.getString("proxy_type", "http"));
        typeIn.setSelection(savedType >= 0 ? savedType : 0);
        box.addView(typeIn);

        EditText hostIn = new EditText(this);
        hostIn.setHint("Proxy host (e.g. 1.2.3.4 or proxy.example.com)");
        hostIn.setSingleLine(true);
        hostIn.setText(prefs.getString("proxy_host", ""));
        box.addView(hostIn);

        EditText portIn = new EditText(this);
        portIn.setHint("Port (e.g. 8080)");
        portIn.setSingleLine(true);
        portIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        int savedPort = prefs.getInt("proxy_port", 0);
        if (savedPort > 0) portIn.setText(String.valueOf(savedPort));
        box.addView(portIn);

        EditText userIn = new EditText(this);
        userIn.setHint("Username (optional)");
        userIn.setSingleLine(true);
        userIn.setText(prefs.getString("proxy_user", ""));
        box.addView(userIn);

        EditText passIn = new EditText(this);
        passIn.setHint("Password (optional)");
        passIn.setSingleLine(true);
        passIn.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passIn.setText(prefs.getString("proxy_pass", ""));
        box.addView(passIn);

        TextView note = new TextView(this);
        note.setText("All proxy types supported: HTTP, HTTPS, SOCKS4, SOCKS5. Username/password is passed for HTTP/HTTPS proxies; some WebView versions may ignore proxy authentication.");
        note.setTextSize(12);
        note.setPadding(0, dp(8), 0, 0);
        box.addView(note);

        new AlertDialog.Builder(this).setTitle("🌐 Proxy").setView(box)
            .setPositiveButton("Apply", (d, i) -> {
                String host = hostIn.getText().toString().trim()
                        .replaceFirst("(?i)^https?://", "").replaceAll("/.*$", "");
                String portText = portIn.getText().toString().trim();
                if (enable.isChecked()) {
                    int port;
                    try { port = Integer.parseInt(portText); }
                    catch (NumberFormatException e) { toast("Enter a valid port (1-65535)"); return; }
                    if (host.isEmpty() || host.contains(" ") || host.contains(":")
                            || !host.matches("[A-Za-z0-9._-]+")) {
                        toast("Enter a valid proxy host"); return;
                    }
                    if (port < 1 || port > 65535) { toast("Port must be 1-65535"); return; }
                    prefs.edit().putBoolean("proxy_enabled", true)
                            .putString("proxy_type", types[typeIn.getSelectedItemPosition()])
                            .putString("proxy_host", host).putInt("proxy_port", port)
                            .putString("proxy_user", userIn.getText().toString().trim())
                            .putString("proxy_pass", passIn.getText().toString()).apply();
                } else {
                    int port = 0;
                    try { port = Integer.parseInt(portText); } catch (Exception ignored) {}
                    prefs.edit().putBoolean("proxy_enabled", false)
                            .putString("proxy_type", types[typeIn.getSelectedItemPosition()])
                            .putString("proxy_host", host).putInt("proxy_port", port)
                            .putString("proxy_user", userIn.getText().toString().trim())
                            .putString("proxy_pass", passIn.getText().toString()).apply();
                }
                applySavedProxy(true);
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void showMenu() {
        String[] items = {"★ Add bookmark", "Bookmarks", "History", "Find in page",
            (night ? "☀ Day mode" : "🌙 Night mode"),
            (desktop ? "📱 Mobile mode" : "🖥 Desktop mode"),
            (adblock ? "🛡 Ad-block: ON" : "🛡 Ad-block: OFF"),
            (prefs.getBoolean("proxy_enabled", false)
                ? "🌐 Proxy: ON (" + prefs.getString("proxy_type", "http").toUpperCase() + " "
                  + prefs.getString("proxy_host", "") + ":" + prefs.getInt("proxy_port", 0) + ")"
                : "🌐 Proxy: OFF"),
            "💾 Export settings", "📥 Import settings",
            "Share page", "Clear data"};
        new AlertDialog.Builder(this).setTitle("DexBrowser").setItems(items, (d, i) -> {
            switch (i) {
                case 0: {
                    String u = web().getUrl();
                    if (u != null && !u.startsWith("dex://")) {
                        List<String[]> b = readList("bookmarks");
                        b.add(0, new String[]{TextUtils.isEmpty(web().getTitle()) ? u : web().getTitle(), u});
                        writeList("bookmarks", b); toast("Bookmarked");
                    } break; }
                case 1: showList("bookmarks", "Bookmarks"); break;
                case 2: showList("history", "History"); break;
                case 3: findInPage(); break;
                case 4: night = !night; prefs.edit().putBoolean("night", night).apply(); recreate(); break;
                case 5: desktop = !desktop; prefs.edit().putBoolean("desktop", desktop).apply();
                        for (WebView w : tabs) { applyUa(w.getSettings()); w.reload(); } break;
                case 6: adblock = !adblock; prefs.edit().putBoolean("adblock", adblock).apply();
                        toast("Ad-block " + (adblock ? "ON" : "OFF")); web().reload(); break;
                case 7: showProxyDialog(); break;
                case 8: exportSettings(); break;
                case 9: importSettings(); break;
                case 10: {
                    Intent s = new Intent(Intent.ACTION_SEND); s.setType("text/plain");
                    s.putExtra(Intent.EXTRA_TEXT, web().getUrl());
                    startActivity(Intent.createChooser(s, "Share")); break; }
                case 11: {
                    CookieManager.getInstance().removeAllCookies(null);
                    WebStorage.getInstance().deleteAllData();
                    web().clearCache(true); web().clearHistory();
                    writeList("history", new ArrayList<>()); toast("Data cleared"); break; }
            }
        }).show();
    }


    // ---------- Settings backup: export / import (JSON using Storage Access Framework) ----------

    private void exportSettings() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "dexbrowser-backup.json");
        try { startActivityForResult(i, REQ_EXPORT); }
        catch (Exception e) { toast("No file picker available"); }
    }

    private void importSettings() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"application/json", "text/plain", "application/octet-stream"});
        try { startActivityForResult(i, REQ_IMPORT); }
        catch (Exception e) { toast("No file picker available"); }
    }

    private JSONArray listToJson(String key) throws Exception {
        JSONArray arr = new JSONArray();
        for (String[] e : readList(key))
            arr.put(new JSONObject().put("title", e[0]).put("url", e[1]));
        return arr;
    }

    private String buildBackupJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "DexBrowser");
        root.put("version", BACKUP_VERSION);
        root.put("exportedAt", System.currentTimeMillis());
        // All SharedPreferences, type-tagged so values restore exactly.
        JSONObject prefJson = new JSONObject();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            Object v = e.getValue();
            JSONObject item = new JSONObject();
            if (v instanceof Boolean) { item.put("t", "boolean"); item.put("v", v); }
            else if (v instanceof Integer) { item.put("t", "int"); item.put("v", v); }
            else if (v instanceof Long) { item.put("t", "long"); item.put("v", v); }
            else if (v instanceof Float) { item.put("t", "float"); item.put("v", ((Float) v).doubleValue()); }
            else if (v instanceof Set) {
                item.put("t", "stringset");
                JSONArray a = new JSONArray();
                for (Object o : (Set<?>) v) a.put(String.valueOf(o));
                item.put("v", a);
            } else { item.put("t", "string"); item.put("v", String.valueOf(v)); }
            prefJson.put(e.getKey(), item);
        }
        root.put("prefs", prefJson);
        root.put("bookmarks", listToJson("bookmarks"));
        root.put("history", listToJson("history"));
        return root.toString(2);
    }

    private int restoreList(JSONArray arr, String key) throws Exception {
        List<String[]> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String url = o.optString("url", "").trim();
            if (url.isEmpty()) continue;
            String title = o.optString("title", url);
            list.add(new String[]{title, url});
        }
        if (key.equals("history")) while (list.size() > 200) list.remove(list.size() - 1);
        writeList(key, list);
        return list.size();
    }

    private void applyBackupJson(String text) throws Exception {
        JSONObject root = new JSONObject(text);
        String app = root.optString("app", "");
        if (!app.isEmpty() && !app.equals("DexBrowser"))
            throw new Exception("Not a DexBrowser backup");
        int version = root.optInt("version", 0);
        if (version < 1) throw new Exception("Missing backup version");
        if (version > BACKUP_VERSION) throw new Exception("Backup is from a newer version");

        boolean oldNight = night;
        SharedPreferences.Editor ed = prefs.edit();
        int prefCount = 0;
        JSONObject prefJson = root.optJSONObject("prefs");
        if (prefJson != null) {
            Iterator<String> keys = prefJson.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject item = prefJson.optJSONObject(k);
                if (item == null) continue;
                String t = item.optString("t", "string");
                switch (t) {
                    case "boolean": ed.putBoolean(k, item.optBoolean("v")); break;
                    case "int": ed.putInt(k, item.optInt("v")); break;
                    case "long": ed.putLong(k, item.optLong("v")); break;
                    case "float": ed.putFloat(k, (float) item.optDouble("v")); break;
                    case "stringset": {
                        Set<String> set = new HashSet<>();
                        JSONArray a = item.optJSONArray("v");
                        if (a != null) for (int i = 0; i < a.length(); i++) set.add(a.optString(i));
                        ed.putStringSet(k, set); break; }
                    default: ed.putString(k, item.optString("v", "")); break;
                }
                prefCount++;
            }
        }
        ed.commit();

        int bookmarkCount = -1, historyCount = -1;
        JSONArray bookmarks = root.optJSONArray("bookmarks");
        if (bookmarks != null) bookmarkCount = restoreList(bookmarks, "bookmarks");
        JSONArray history = root.optJSONArray("history");
        if (history != null) historyCount = restoreList(history, "history");

        // Apply restored settings immediately.
        night = prefs.getBoolean("night", false);
        desktop = prefs.getBoolean("desktop", false);
        adblock = prefs.getBoolean("adblock", true);
        applySavedProxy(false);
        for (WebView w : tabs) {
            applyUa(w.getSettings());
            if (Build.VERSION.SDK_INT >= 29)
                w.getSettings().setForceDark(night ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        }
        String msg = "Imported: " + prefCount + " settings"
                + (bookmarkCount >= 0 ? ", " + bookmarkCount + " bookmarks" : "")
                + (historyCount >= 0 ? ", " + historyCount + " history" : "");
        toast(msg);
        if (night != oldNight) recreate();  // rebuild UI colours, like the night toggle
        else if (!tabs.isEmpty()) web().reload();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new Exception("Cannot open file");
                out.write(buildBackupJson().getBytes("UTF-8"));
                out.flush();
                toast("Settings exported: " + readList("bookmarks").size() + " bookmarks, "
                        + readList("history").size() + " history");
            } catch (Exception e) {
                toast("Export failed: " + e.getMessage());
            }
        } else if (requestCode == REQ_IMPORT) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("Cannot open file");
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int n;
                while ((n = in.read(chunk)) > 0) {
                    buf.write(chunk, 0, n);
                    if (buf.size() > 10 * 1024 * 1024) throw new Exception("File too large");
                }
                applyBackupJson(buf.toString("UTF-8"));
            } catch (Exception e) {
                toast("Import failed: " + (e.getMessage() == null ? "bad backup file" : e.getMessage()));
            }
        }
    }

    @Override public void onBackPressed() {
        if (web().canGoBack()) web().goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        for (WebView w : tabs) w.destroy();
        super.onDestroy();
    }
}
