package campus.ui;

import javax.swing.Timer;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Small animation toolkit: easing curves and tweens, all driven by one shared Swing timer that only runs while something moves. */
public final class Motion {
    private static final List<Tween> active = new ArrayList<>();
    private static final Timer clock = new Timer(15, e -> tick());

    private Motion() {
    }

    public static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    public static float clamp(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** Linear progress 0..1 of an animation that starts {@code delay} ms after {@code start} and lasts {@code ms}. */
    public static float progress(long start, long now, int delay, int ms) {
        return clamp((now - start - delay) / (float) ms);
    }

    public static float outCubic(float t) {
        float u = 1 - t;
        return 1 - u * u * u;
    }

    public static float outQuint(float t) {
        float u = 1 - t;
        return 1 - u * u * u * u * u;
    }

    public static float inOutCubic(float t) {
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    public static float outBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1, u = t - 1;
        return 1 + c3 * u * u * u + c1 * u * u;
    }

    /** A smooth 0 → 1 → 0 bump over t in 0..1. */
    public static float bump(float t) {
        return t <= 0 || t >= 1 ? 0 : (float) Math.sin(Math.PI * t);
    }

    /** Blends from a to b (t = 0 gives a), including alpha. */
    public static Color mix(Color a, Color b, float t) {
        t = clamp(t);
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    public static Color alpha(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(clamp(a) * c.getAlpha()));
    }

    /** Multiplies the graphics' current opacity by {@code a}, so nested fades combine instead of overriding each other. */
    public static void fade(Graphics2D g, float a) {
        float base = g.getComposite() instanceof AlphaComposite c && c.getRule() == AlphaComposite.SRC_OVER ? c.getAlpha() : 1f;
        g.setComposite(AlphaComposite.SrcOver.derive(clamp(base * a)));
    }

    /** Repaints {@code owner} every frame for the next {@code ms} milliseconds. */
    public static void play(Component owner, int ms) {
        Tween t = new Tween(owner, ms, 0);
        t.from = 0;
        t.to = 1;
        t.start = now();
        schedule(t);
    }

    private static void schedule(Tween t) {
        if (!active.contains(t)) active.add(t);
        if (!clock.isRunning()) clock.start();
    }

    private static void tick() {
        long n = now();
        for (Tween t : new ArrayList<>(active)) {
            t.owner.repaint();
            if (n - t.start >= t.ms) active.remove(t);
        }
        if (active.isEmpty()) clock.stop();
    }

    /** A value that glides to new targets with an ease-out curve and repaints its owner while it moves. */
    public static final class Tween {
        private final Component owner;
        private final int ms;
        private float from, to;
        private long start;
        private boolean back;

        public Tween(Component owner, int ms, float value) {
            this.owner = owner;
            this.ms = ms;
            from = to = value;
        }

        /** Uses a slight overshoot, for things that "pop" into place. */
        public Tween back() {
            back = true;
            return this;
        }

        public float value() {
            float p = clamp((now() - start) / (float) ms);
            return from + (to - from) * (back ? outBack(p) : outCubic(p));
        }

        public float target() {
            return to;
        }

        public void to(float target) {
            if (target == to) return;
            from = value();
            to = target;
            start = now();
            schedule(this);
        }

        public void set(float value) {
            from = to = value;
            start = 0;
            owner.repaint();
        }
    }
}
