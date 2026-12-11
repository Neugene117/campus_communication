package campus.media;
import com.sun.net.httpserver.*;
import java.awt.Desktop;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
public class CameraBridge implements AutoCloseable {
    private final HttpServer server;private final String token=UUID.randomUUID().toString();
    private final java.util.concurrent.ExecutorService workers=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"camera-local");t.setDaemon(true);return t;});
    private final String url; private volatile boolean closed;
    public CameraBridge(Consumer<byte[]> send,Consumer<String> status)throws IOException {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);url="http://127.0.0.1:"+server.getAddress().getPort()+"/"+token;
        server.setExecutor(workers);
        server.createContext("/"+token,e->{try{
            if(!e.getRequestURI().getPath().equals("/"+token)||!e.getRequestMethod().equals("GET")){e.sendResponseHeaders(404,-1);return;}
            byte[] html=PAGE.replace("__TOKEN__",token).getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");e.getResponseHeaders().set("Cache-Control","no-store");e.sendResponseHeaders(200,html.length);e.getResponseBody().write(html);
        }finally{e.close();}});
        server.createContext("/"+token+"/frame",e->{try{
            String origin=e.getRequestHeaders().getFirst("Origin");String allowed="http://127.0.0.1:"+server.getAddress().getPort();
            if(closed||!e.getRequestMethod().equals("POST")||!allowed.equals(origin)){e.sendResponseHeaders(403,-1);return;}
            byte[] bytes=e.getRequestBody().readNBytes(130001);if(bytes.length>130000||bytes.length<4||bytes[0]!=(byte)0xff||bytes[1]!=(byte)0xd8){e.sendResponseHeaders(400,-1);return;}
            send.accept(bytes);e.sendResponseHeaders(204,-1);
        }catch(Exception ex){try{e.sendResponseHeaders(503,-1);}catch(Exception ignored){}}finally{e.close();}});
        server.start();
        Thread t=new Thread(()->{try{if(!Desktop.isDesktopSupported()||!Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))throw new IOException();Desktop.getDesktop().browse(URI.create(url));status.accept("Camera page opened. Click Start camera and allow access.");}catch(Exception e){status.accept("Open camera page manually: "+url);}},"open-camera");t.setDaemon(true);t.start();
    }
    public String url(){return url;}
    public void close(){closed=true;server.stop(0);workers.shutdownNow();}
    private static final String PAGE="""
        <!doctype html><html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Campus Connect Camera</title>
        <style>body{font:16px system-ui;background:#f4f6f8;color:#172332;max-width:650px;margin:45px auto;padding:20px}video{width:100%;background:#202a35;border-radius:20px}button{background:#cd1c2a;color:white;border:0;padding:12px 20px;border-radius:12px;margin:10px 5px 10px 0;font:inherit}#status{color:#52606e}</style>
        <h1>Campus Connect · Camera</h1><p>Allow camera access for your local video call. Audio is handled by the Java application. Keep this tab open while calling.</p>
        <video id="preview" autoplay muted playsinline></video><canvas hidden id="canvas" width="320" height="240"></canvas><br><button id="start">Start camera</button><button id="stop">Stop camera</button><p id="status">Camera is off.</p>
        <script>const v=document.querySelector('#preview'),c=document.querySelector('#canvas'),s=document.querySelector('#status');let stream=null,timer=null,busy=false;
        function stop(){clearInterval(timer);timer=null;if(stream)stream.getTracks().forEach(t=>t.stop());stream=null;v.srcObject=null;s.textContent='Camera is off.';}
        document.querySelector('#stop').onclick=stop;window.addEventListener('pagehide',stop);
        document.querySelector('#start').onclick=async()=>{if(stream)return;try{stream=await navigator.mediaDevices.getUserMedia({video:{width:{ideal:320},height:{ideal:240}},audio:false});v.srcObject=stream;await v.play();s.textContent='Camera on · sending over local network';timer=setInterval(()=>{if(busy||!stream||v.readyState<2)return;busy=true;c.getContext('2d').drawImage(v,0,0,320,240);c.toBlob(async b=>{try{const r=await fetch('/__TOKEN__/frame',{method:'POST',body:b});if(!r.ok)throw Error();}catch(e){stop();s.textContent='Call ended or camera connection closed.';}finally{busy=false;}},'image/jpeg',0.65);},160);}catch(e){stop();s.textContent='Camera unavailable: '+e.message;}};
        </script></html>
        """;
}
