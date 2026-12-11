package campus.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;

/**
 * The moving parts of the sign-in picture, painted over the still photo every frame: messages travelling between the
 * two laptops through the Wi-Fi hub, typing dots on both screens, light rings on the floor, the turning sun, birds
 * circling it and the slow red wave. web/login.js draws the same animation with the same numbers, so the sign-in
 * page in the browser and in the desktop app look and move alike. Coordinates marked "photo" are pixels of
 * assets/login-hero.jpg (1330 x 765).
 */
final class LoginArt {
    static final double PHOTO_W = 1330, PHOTO_H = 765;
    /** Photo: the network line from the left laptop, over the hub, to the right laptop (quadratic curve). */
    private static final double[] LINE = {397, 415, 664, 228, 931, 412};
    /** Photo: centre and radius of the Wi-Fi hub circle. */
    private static final double HUB_X = 664, HUB_Y = 326, HUB_R = 80;
    /** Photo: the typing dots inside the chat bubble on each screen, and each bubble's centre. */
    private static final double[][] DOTS = {{289, 505, 310, 505, 330, 505}, {1004, 503, 1024, 503, 1044, 503}};
    private static final double[][] SCREENS = {{301, 506}, {1029, 503}};
    private static final double TRIP = 2.6;
    private static final Color GLOW = new Color(255, 236, 228), GOLD = new Color(255, 214, 64);

    private LoginArt() {
    }

    /** Where the photo is drawn in a hero panel of pw x ph: x, y, width, height. */
    static Rectangle2D photoBounds(double pw, double ph, double iw, double ih) {
        double k = Math.min(pw * 1.12 / iw, ph * 0.86 / ih);
        double dw = iw * k, dh = ih * k;
        return new Rectangle2D.Double(pw / 2.0 - dw * 0.5, ph * 0.53 - dh * 0.444, dw, dh);
    }

    /** Sun of the flag ribbon: centre x, centre y, ray radius. */
    static double[] sun(double pw, double ph) {
        double fh = Math.min(ph * 0.30, pw * 0.40), r = fh * 0.21;
        return new double[] {pw - Math.max(r * 1.9, pw * 0.105), fh * 0.27, r};
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    private static Point2D.Double onLine(double u) {
        double a = (1 - u) * (1 - u), b = 2 * (1 - u) * u, c = u * u;
        return new Point2D.Double(a * LINE[0] + b * LINE[2] + c * LINE[4], a * LINE[1] + b * LINE[3] + c * LINE[5]);
    }

    private static void glow(Graphics2D g, double x, double y, double r, Color c, float alpha) {
        if (alpha <= 0.01 || r <= 0.5) return;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[] {0f, .35f, 1f},
                new Color[] {Motion.alpha(c, alpha), Motion.alpha(c, alpha * .45f), Motion.alpha(c, 0)}));
        g.fill(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
    }

    /**
     * The network animation over the photo. {@code photo} is where the photo is drawn, {@code bubble} the colour
     * inside a chat bubble (to cover the photo's own still dots), {@code t} the time in seconds.
     */
    static void network(Graphics2D g0, Rectangle2D photo, Color bubble, double t) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(photo.getX(), photo.getY());
        double k = photo.getWidth() / PHOTO_W;
        g.scale(k, k);

        // Light rings spreading over the floor under the laptops.
        g.setStroke(new BasicStroke(2.2f));
        for (int i = 0; i < 3; i++) {
            double p = frac(t / 4.2 + i / 3.0), rx = 90 + p * 520, ry = rx * 0.15;
            g.setColor(Motion.alpha(new Color(255, 150, 140), (float) (0.45 * Math.sin(Math.PI * p))));
            g.draw(new Ellipse2D.Double(HUB_X + 4 - rx, 606 - ry, rx * 2, ry * 2));
        }

        // Signal rings leaving the Wi-Fi hub.
        for (int i = 0; i < 2; i++) {
            double p = frac(t / 1.8 + i / 2.0), r = HUB_R + p * 58;
            g.setStroke(new BasicStroke((float) (3.2 * (1 - p) + 0.6)));
            g.setColor(Motion.alpha(GLOW, (float) (0.75 * (1 - p) * (1 - p))));
            g.draw(new Ellipse2D.Double(HUB_X - r, HUB_Y - r, r * 2, r * 2));
        }
        glow(g, HUB_X, HUB_Y, HUB_R * 1.25, new Color(255, 90, 80), (float) (0.18 + 0.12 * Math.sin(t * 2.4)));

        // Each screen lights up as a message arrives.
        for (int s = 0; s < 2; s++) {
            double best = 0;
            for (int i = 0; i < 3; i++) {
                double u = frac(t / TRIP + i / 3.0 + (s == 0 ? 1 / 6.0 : 0));
                double since = (1 - u) * TRIP;
                if (since < 0.6) best = Math.max(best, 1 - since / 0.6);
            }
            glow(g, SCREENS[s][0], SCREENS[s][1], 120, new Color(255, 200, 190), (float) (0.35 * best));
        }

        // Typing dots: cover the photo's still dots, then draw dots that bounce one after the other.
        for (int s = 0; s < 2; s++) {
            double[] d = DOTS[s];
            g.setColor(bubble);
            g.fill(new RoundRectangle2D.Double(d[0] - 11, d[1] - 13, d[4] - d[0] + 22, 26, 12, 12));
            for (int i = 0; i < 3; i++) {
                double p = frac(t / 1.25 - i * 0.16 + s * 0.5), lift = p < 0.4 ? Math.sin(Math.PI * p / 0.4) : 0;
                double x = d[i * 2], y = d[i * 2 + 1] - lift * 6, r = 5 + lift * 1.4;
                glow(g, x, y, r * 2.6, GLOW, (float) (0.35 + 0.4 * lift));
                g.setColor(Motion.alpha(Color.WHITE, (float) (0.78 + 0.22 * lift)));
                g.fill(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
            }
        }

        // Messages: white ones from left to right, gold ones back from right to left, each with a short trail.
        for (int dir = 0; dir < 2; dir++) {
            for (int i = 0; i < 3; i++) {
                double u = frac(t / TRIP + i / 3.0 + (dir == 1 ? 1 / 6.0 : 0));
                if (dir == 1) u = 1 - u;
                Color c = dir == 0 ? GLOW : GOLD;
                for (int tail = 4; tail >= 0; tail--) {
                    double v = u + (dir == 0 ? -1 : 1) * tail * 0.012;
                    if (v < 0 || v > 1) continue;
                    Point2D.Double p = onLine(v);
                    double inHub = Math.hypot(p.x - HUB_X, p.y - HUB_Y) < HUB_R - 6 ? 0.25 : 1;
                    float a = (float) (inHub * (tail == 0 ? 1 : 0.5 * (1 - tail / 5.0)));
                    if (tail == 0) glow(g, p.x, p.y, 20, c, 0.75f * a);
                    double r = tail == 0 ? 5.5 : 4 - tail * 0.5;
                    g.setColor(Motion.alpha(tail == 0 ? Color.WHITE : c, a));
                    g.fill(new Ellipse2D.Double(p.x - r, p.y - r, r * 2, r * 2));
                }
            }
        }
        g.dispose();
    }

    /** The colour inside the left chat bubble of the photo, beside the dots. */
    static Color bubbleColor(BufferedImage photo) {
        if (photo == null) return new Color(120, 8, 10);
        double f = photo.getWidth() / PHOTO_W;
        int x = (int) Math.round(DOTS[0][2] * f), y = (int) Math.round((DOTS[0][3] - 20) * f);
        long r = 0, gr = 0, b = 0;
        int n = 0;
        for (int dx = -14; dx <= 14; dx += 2) {
            int p = photo.getRGB(Math.max(0, Math.min(photo.getWidth() - 1, x + (int) (dx * f))), Math.max(0, y));
            r += (p >> 16) & 255;
            gr += (p >> 8) & 255;
            b += p & 255;
            n++;
        }
        return new Color((int) (r / n), (int) (gr / n), (int) (b / n));
    }

    /** One bird: wings beat with {@code flap} (-1 = up, 1 = down). */
    private static void bird(Graphics2D g, double x, double y, double s, double flap, Color c) {
        double tip = y + (-0.42 + 0.62 * flap) * s, bend = y - (0.38 - 0.22 * flap) * s;
        Path2D p = new Path2D.Double();
        p.moveTo(x - s, tip);
        p.quadTo(x - s * 0.5, bend, x, y);
        p.quadTo(x + s * 0.5, bend, x + s, tip);
        g.setStroke(new BasicStroke((float) Math.max(1.2, s * 0.17), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(c);
        g.draw(p);
        g.fill(new Ellipse2D.Double(x - s * 0.11, y - s * 0.06, s * 0.22, s * 0.2));
    }

    private static final int BIRDS = 6;

    /** The sun with turning rays and a soft halo, and birds circling it. {@code pw, ph}: hero panel size. */
    static void sunAndBirds(Graphics2D g0, double pw, double ph, double t) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double[] sun = sun(pw, ph);
        double cx = sun[0], cy = sun[1], r = sun[2];
        double[][] birds = new double[BIRDS][];
        for (int i = 0; i < BIRDS; i++) {
            double a = r * (1.4 + 0.12 * i), b = a * 0.46, ang = i * 1.05 + t * (0.62 + 0.06 * i), tilt = Math.toRadians(-10);
            double ex = Math.cos(ang) * a, ey = Math.sin(ang) * b;
            double x = cx + ex * Math.cos(tilt) - ey * Math.sin(tilt), y = cy + ex * Math.sin(tilt) + ey * Math.cos(tilt);
            double depth = (Math.sin(ang) + 1) / 2;
            birds[i] = new double[] {x, y, r * 0.27 * (0.7 + 0.45 * depth), Math.sin(t * (7.5 + i * 0.6) + i * 1.7), depth};
        }
        for (double[] b : birds) if (b[4] < 0.5) bird(g, b[0], b[1], b[2], b[3], new Color(52, 18, 24, 150));
        glow(g, cx, cy, r * 1.55, new Color(255, 230, 120), (float) (0.42 + 0.12 * Math.sin(t * 1.6)));
        Path2D rays = new Path2D.Double();
        double turn = Math.toRadians(t * 9);
        for (int i = 0; i < 24; i++) {
            double a = Math.toRadians(i * 15) + turn, half = Math.toRadians(5.2), in = r * 0.52;
            rays.moveTo(cx + Math.cos(a - half) * in, cy + Math.sin(a - half) * in);
            rays.lineTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
            rays.lineTo(cx + Math.cos(a + half) * in, cy + Math.sin(a + half) * in);
            rays.closePath();
        }
        g.setColor(new Color(255, 212, 12));
        g.fill(rays);
        double ring = r * 0.48;
        g.setColor(new Color(0, 104, 196));
        g.fill(new Ellipse2D.Double(cx - ring, cy - ring, ring * 2, ring * 2));
        double disk = r * 0.40;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - disk * 0.25, cy - disk * 0.25), (float) (disk * 1.3),
                new float[] {0f, 1f}, new Color[] {new Color(255, 236, 90), new Color(248, 196, 0)}));
        g.fill(new Ellipse2D.Double(cx - disk, cy - disk, disk * 2, disk * 2));
        for (double[] b : birds) if (b[4] >= 0.5) bird(g, b[0], b[1], b[2], b[3], new Color(40, 12, 18, 225));
        g.dispose();
    }

    /** Height of the strip at the bottom of the window that the wave can cover. */
    static int waveHeight(int h) {
        return (int) Math.ceil(170 * waveScale(h));
    }

    private static double waveScale(int h) {
        return Math.min(1.25, Math.max(0.8, h / 760.0));
    }

    /** The red wave along the bottom of the window, swaying slowly with time {@code t}. */
    static void wave(Graphics2D g0, int w, int h, int split, double t) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double s = waveScale(h), a = Math.sin(t * 0.9), b = Math.sin(t * 0.7 + 1.3), c = Math.sin(t * 0.55 + 2.1);
        Path2D back = new Path2D.Double();
        back.moveTo(0, h - (88 + 8 * b) * s);
        back.curveTo(w * 0.13, h - (58 - 7 * a) * s, w * 0.24, h - (26 + 6 * c) * s, w * 0.36, h - 22 * s);
        back.curveTo(w * 0.42, h - (20 - 4 * b) * s, w * 0.46, h - (30 + 5 * a) * s, split, h - (40 + 6 * c) * s);
        back.lineTo(split, h);
        back.lineTo(0, h);
        back.closePath();
        g.setColor(new Color(239, 68, 68, 55));
        g.fill(back);
        Path2D top = new Path2D.Double();
        top.moveTo(0, h - (70 + 6 * a) * s);
        top.curveTo(w * 0.12, h - (40 + 7 * b) * s, w * 0.24, h - (10 + 3 * c) * s, w * 0.36, h - 8 * s);
        top.curveTo(w * 0.45, h - (6 + 3 * a) * s, w * 0.52, h - (34 + 6 * b) * s, w * 0.62, h - (58 + 7 * c) * s);
        top.curveTo(w * 0.74, h - (86 - 8 * a) * s, w * 0.88, h - (104 + 8 * b) * s, w + 2, h - (150 + 8 * c) * s);
        Path2D fill = new Path2D.Double(top);
        fill.lineTo(w + 2, h + 2);
        fill.lineTo(0, h + 2);
        fill.closePath();
        g.setPaint(new LinearGradientPaint(0, 0, w, 0, new float[] {0f, .45f, 1f},
                new Color[] {new Color(214, 12, 20), new Color(236, 26, 32), new Color(205, 8, 16)}));
        g.fill(fill);
        Graphics2D shade = (Graphics2D) g.create();
        shade.clip(fill);
        shade.setPaint(new GradientPaint(0, (float) (h - 110 * s), new Color(120, 0, 0, 0), 0, h, new Color(120, 0, 0, 110)));
        shade.fillRect(0, (int) (h - 170 * s), w, (int) (170 * s) + 2);
        // A soft light running along the crest.
        double run = frac(t / 7.0);
        float x0 = (float) (w * (run * 1.6 - 0.3)), band = (float) Math.max(40, w * 0.25);
        shade.setPaint(new LinearGradientPaint(x0, 0, x0 + band, 0, new float[] {0f, .5f, 1f},
                new Color[] {new Color(255, 255, 255, 0), new Color(255, 255, 255, 46), new Color(255, 255, 255, 0)}));
        shade.fillRect(0, (int) (h - 170 * s), w, (int) (170 * s) + 2);
        shade.dispose();
        g.setStroke(new BasicStroke((float) (2.2 * s), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(255, 120, 112, 200));
        g.draw(top);
        g.dispose();
    }
}
