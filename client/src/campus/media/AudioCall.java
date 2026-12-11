package campus.media;
import javax.sound.sampled.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.*;
public class AudioCall implements AutoCloseable {
    private static final AudioFormat FORMAT=new AudioFormat(16000,16,1,true,false);
    private final Map<Integer,Speaker> speakers=new ConcurrentHashMap<>();
    private volatile boolean running=true,muted=false;
    private volatile TargetDataLine mic;
    public AudioCall(Consumer<byte[]> send,Consumer<String> error){
        Thread t=new Thread(()->{try{
            TargetDataLine line=AudioSystem.getTargetDataLine(FORMAT);mic=line;line.open(FORMAT,3200);if(!running)return;line.start();
            byte[] buffer=new byte[640];while(running){int n=line.read(buffer,0,buffer.length);if(n>0&&!muted)send.accept(Arrays.copyOf(buffer,n));}
        }catch(Exception e){if(running)error.accept("Microphone unavailable: "+e.getMessage());}finally{if(mic!=null)mic.close();}},"microphone");t.setDaemon(true);t.start();
    }
    public void mute(boolean value){muted=value;}
    public synchronized void play(int from,byte[] data){if(running&&data.length<=4000&&data.length%2==0)speakers.computeIfAbsent(from,k->new Speaker()).offer(data);}
    public synchronized void remove(int from){Speaker s=speakers.remove(from);if(s!=null)s.close();}
    public synchronized void close(){running=false;if(mic!=null)mic.close();speakers.values().forEach(Speaker::close);speakers.clear();}
    private static class Speaker {
        final BlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(8);volatile boolean open=true;volatile SourceDataLine line;
        Speaker(){Thread t=new Thread(()->{try{line=AudioSystem.getSourceDataLine(FORMAT);line.open(FORMAT,3200);if(!open)return;line.start();while(open){byte[] b=queue.poll(300,TimeUnit.MILLISECONDS);if(b!=null)line.write(b,0,b.length);}}catch(Exception e){System.err.println("Playback: "+e.getMessage());}finally{if(line!=null)line.close();open=false;}},"speaker");t.setDaemon(true);t.start();}
        void offer(byte[] data){if(open&&!queue.offer(data)){queue.poll();queue.offer(data);}}
        void close(){open=false;if(line!=null)line.close();}
    }
}
