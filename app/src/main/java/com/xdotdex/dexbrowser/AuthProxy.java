package com.xdotdex.dexbrowser;
import java.io.*; import java.net.*; import java.nio.charset.StandardCharsets; import java.util.*; import java.util.concurrent.*;
/** Localhost forwarder: WebView proxy rules with user:pass crash some
 *  WebViews, so WebView points here (no auth) and we add
 *  Proxy-Authorization when forwarding to the real proxy. */
class AuthProxy {
 private final String host,user,pass; private final int port;
 private ServerSocket server; private volatile boolean running;
 private final ExecutorService pool=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"dex-authproxy");t.setDaemon(true);return t;});
 AuthProxy(String h,int p,String u,String pw){host=h;port=p;user=u;pass=pw;}
 synchronized int start() throws IOException{
  if(running)return server.getLocalPort();
  server=new ServerSocket(0,64,InetAddress.getByName("127.0.0.1"));running=true;
  Thread a=new Thread(()->{while(running){try{Socket c=server.accept();pool.execute(()->handle(c));}catch(IOException e){if(!running)break;}}},"dex-authproxy-accept");
  a.setDaemon(true);a.start();return server.getLocalPort();}
 synchronized void stop(){running=false;try{if(server!=null)server.close();}catch(IOException ignored){}pool.shutdownNow();}
 private void handle(Socket client){Socket up=null;
  try{client.setSoTimeout(30000);InputStream in=new BufferedInputStream(client.getInputStream());
   String req=readLine(in);if(req==null)return;
   List<String> headers=new ArrayList<>();String line;
   while((line=readLine(in))!=null&&!line.isEmpty())headers.add(line);
   up=new Socket();up.connect(new InetSocketAddress(host,port),15000);up.setTcpNoDelay(true);
   OutputStream uo=up.getOutputStream();StringBuilder sb=new StringBuilder();
   sb.append(req).append("\r\n");
   for(String h:headers){String low=h.toLowerCase(Locale.US);
    if(low.startsWith("proxy-authorization:"))continue;sb.append(h).append("\r\n");}
   if(!user.isEmpty()){String cred=Base64.getEncoder().encodeToString((user+":"+pass).getBytes(StandardCharsets.UTF_8));
    sb.append("Proxy-Authorization: Basic ").append(cred).append("\r\n");}
   sb.append("\r\n");uo.write(sb.toString().getBytes(StandardCharsets.US_ASCII));uo.flush();
   // forward any already-buffered body bytes
   int avail=in.available();if(avail>0){byte[] b=new byte[avail];int n=in.read(b);if(n>0){uo.write(b,0,n);uo.flush();}}
   tunnel(client,up,in);
  }catch(Exception e){try{client.getOutputStream().write("HTTP/1.1 502 Error\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));}catch(Exception ignored){}}
  finally{close(up);close(client);}}
 private void tunnel(Socket a,Socket b,InputStream aIn){
  Thread t=new Thread(()->pipe(aIn,b),"dex-authproxy-pipe");t.setDaemon(true);t.start();
  try{pipe(b.getInputStream(),a);}catch(IOException ignored){}
  close(a);close(b);}
 private void pipe(InputStream in,Socket to){try{OutputStream out=to.getOutputStream();byte[] buf=new byte[16384];int n;
  while((n=in.read(buf))>0){out.write(buf,0,n);out.flush();}}catch(IOException ignored){}
  try{to.shutdownOutput();}catch(Exception ignored){}}
 private static String readLine(InputStream in)throws IOException{ByteArrayOutputStream buf=new ByteArrayOutputStream();int c,prev=-1;
  while((c=in.read())!=-1){if(prev=='\r'&&c=='\n'){byte[] b=buf.toByteArray();return new String(b,0,Math.max(0,b.length-1),StandardCharsets.US_ASCII);}
   buf.write(c);prev=c;if(buf.size()>16384)break;}
  return buf.size()==0?null:buf.toString("US-ASCII");}
 private static void close(Socket s){try{if(s!=null)s.close();}catch(IOException ignored){}}
}
