package campus.media;

import javax.sound.sampled.*;
import java.awt.Toolkit;
import java.util.prefs.Preferences;

public final class Notifier {
    private static final Preferences PREF = Preferences.userNodeForPackage(Notifier.class);
    private static volatile long last;

    private Notifier() {
    }

    public static boolean soundOn(String user) {
        return PREF.getBoolean(user + ".messageSound", true);
    }

    public static void setSoundOn(String user, boolean on) {
        PREF.putBoolean(user + ".messageSound", on);
    }

    public static void chime() {
        long now = System.currentTimeMillis();
        if (now - last < 600) return;
        last = now;
        Thread t = new Thread(() -> {
            try {
                int rate = 22050;
                double[][] notes = {{0.0, 0.16, 988}, {0.13, 0.42, 1319}};
                int samples = (int) (rate * 0.45);
                byte[] data = new byte[samples * 2];
                for (int i = 0; i < samples; i++) {
                    double sec = (double) i / rate, v = 0;
                    for (double[] n : notes) {
                        if (sec < n[0] || sec > n[1]) continue;
                        double local = sec - n[0];
                        double envelope = Math.min(1, local * 200) * Math.exp(-local * 9);
                        v += envelope * Math.sin(2 * Math.PI * n[2] * local);
                    }
                    short s = (short) (Math.max(-1, Math.min(1, v * 0.5)) * 12000);
                    data[2 * i] = (byte) s;
                    data[2 * i + 1] = (byte) (s >> 8);
                }
                Clip clip = AudioSystem.getClip();
                clip.open(new AudioFormat(rate, 16, 1, true, false), data, 0, data.length);
                clip.addLineListener(e -> {
                    if (e.getType() == LineEvent.Type.STOP) clip.close();
                });
                clip.start();
            } catch (Exception e) {
                Toolkit.getDefaultToolkit().beep();
            }
        }, "message-sound");
        t.setDaemon(true);
        t.start();
    }
}
