package campus.media;
import javax.sound.sampled.*;
import java.util.prefs.Preferences;
public class Ringtone implements AutoCloseable {
    public static final String[] NAMES={"Campus bell","Soft pulse","Classic ring","Silent"};
    private static final Preferences PREF=Preferences.userNodeForPackage(Ringtone.class);
    public static String get(String user){return PREF.get(user,NAMES[0]);}
    public static void save(String user,String tone){PREF.put(user,tone);}
    private volatile boolean playing=true;private volatile Clip clip;
    public Ringtone(String name){if(name.equals("Silent"))return;Thread t=new Thread(()->{try{
        int rate=16000;byte[] data=new byte[rate*3*2];int[] notes=name.equals(NAMES[1])?new int[]{440,550}:name.equals(NAMES[2])?new int[]{480,620}:new int[]{660,880};
        for(int i=0;i<rate*3;i++){double sec=(double)i/rate;double phase=sec%0.45;boolean sound=sec<1.35&&phase<0.27;double envelope=Math.min(1,Math.min(phase,0.27-phase)*60);short v=sound?(short)(5500*Math.max(0,envelope)*Math.sin(2*Math.PI*notes[(int)(sec/0.45)%2]*sec)):0;data[2*i]=(byte)v;data[2*i+1]=(byte)(v>>8);}
        Clip c=AudioSystem.getClip();clip=c;c.open(new AudioFormat(rate,16,1,true,false),data,0,data.length);if(playing)c.loop(Clip.LOOP_CONTINUOUSLY);else c.close();
    }catch(Exception e){System.err.println("Ringtone unavailable: "+e.getMessage());}},"ringtone");t.setDaemon(true);t.start();}
    public void close(){playing=false;if(clip!=null){clip.stop();clip.close();}}
}
