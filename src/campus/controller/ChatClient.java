package campus.controller;
import campus.model.Packet;
import campus.net.DeviceId;
import campus.net.NetworkInfo;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
public class ChatClient implements AutoCloseable {
    private final Socket socket;
    private final DataOutputStream out;
    private final ConcurrentMap<Integer,CompletableFuture<Packet>> pending=new ConcurrentHashMap<>();
    private final AtomicInteger ids=new AtomicInteger();
    private volatile boolean closed;
    private volatile String deniedStatus,deniedMessage;
    private volatile Consumer<Packet> callEvents=p->{},notices=p->{};
    private volatile Runnable onChange=()->{},onDisconnect=()->{};
    public ChatClient(String host,int port)throws IOException {
        this(host,port,3000);
    }
    public ChatClient(String host,int port,int connectTimeoutMs)throws IOException {
        socket=new Socket();
        socket.connect(new InetSocketAddress(host,port),connectTimeoutMs);
        socket.setTcpNoDelay(true);
        out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        synchronized(out) {
            Packet.of("HELLO",0,DeviceId.get(),NetworkInfo.hostName(),"2").write(out);
        }
        Thread reader=new Thread(this::listen,"campus-client-reader");
        reader.setDaemon(true);
        reader.start();
    }
    public void callEvents(Consumer<Packet> receiver){callEvents=receiver;}
    public void notices(Consumer<Packet> receiver){notices=receiver;}
    public void events(Runnable change,Runnable disconnect) {
        onChange=change;
        onDisconnect=disconnect;
    }
    public void media(String id,String kind,String data)throws IOException {if(closed)return;synchronized(out){Packet.of("CALL_MEDIA",0,id,kind,data).write(out);}}
    private void listen() {
        try {
            DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            while(!closed) {
                Packet p=Packet.read(in);
                switch(p.type()) {
                    case "CALL_EVENT","CALL_MEDIA" -> callEvents.accept(p);
                    case "EVENT" -> onChange.run();
                    case "NOTICE" -> notices.accept(p);
                    case "DENIED" -> {
                        String[] f=p.fields();
                        deniedStatus=f.length>0?f[0]:"BLOCKED";
                        deniedMessage=f.length>2?f[2]:"This computer is not allowed to use Campus Connect.";
                        close();
                        onDisconnect.run();
                        return;
                    }
                    default -> {
                        var f=pending.get(p.id());
                        if(f!=null)f.complete(p);
                    }
                }
            }
        }
        catch(IOException e) {
            if(!closed) {
                close();
                onDisconnect.run();
            }
        }
    }
    public List<String[]> request(String type,String...fields)throws Exception {
        return requestRows(type,Collections.singletonList(fields));
    }
    public List<String[]> requestRows(String type,List<String[]> rows)throws Exception {
        if(closed)throw new IOException(reason("Server disconnected"));
        int id=ids.incrementAndGet();
        var f=new CompletableFuture<Packet>();
        pending.put(id,f);
        try {
            try {
                synchronized(out) {
                    Packet.rows(type,id,rows).write(out);
                }
            }
            catch(IOException e) {
                for(int i=0;i<10&&deniedMessage==null&&!closed;i++)Thread.sleep(100);
                throw new IOException(reason(e.getMessage()),e);
            }
            Packet p=f.get(15,TimeUnit.SECONDS);
            if(p.type().equals("ERROR"))throw new IllegalArgumentException(p.fields()[0]);
            return p.rows();
        }
        catch(TimeoutException e) {
            close();
            onDisconnect.run();
            throw new IOException("Server response timed out. Sign in again.");
        }
        catch(ExecutionException e) {
            throw new IOException(reason("Connection lost"),e);
        }
        finally {
            pending.remove(id);
        }
    }
    private String reason(String fallback){String m=deniedMessage;return m!=null?m:fallback;}
    public boolean connected() {
        return !closed;
    }
    public String deniedStatus(){return deniedStatus;}
    public String deniedMessage(){return deniedMessage;}
    public void close() {
        closed=true;
        try {
            socket.close();
        }
        catch(IOException ignored) {
        }
        for(var f:pending.values())f.completeExceptionally(new IOException(reason("Connection closed")));
    }
}
