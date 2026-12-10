package campus.ui;

import javax.swing.Icon;
import java.awt.*;
import java.awt.geom.*;

public final class Icons implements Icon {
    private final String name;
    private final int size;
    private final Color color;

    private Icons(String name, int size, Color color) {
        this.name = name;
        this.size = size;
        this.color = color;
    }

    public static Icons of(String name, int size, Color color) {
        return new Icons(name, size, color);
    }

    public Icons color(Color c) {
        return new Icons(name, size, c);
    }

    public String name() {
        return name;
    }

    @Override public int getIconWidth() {
        return size;
    }

    @Override public int getIconHeight() {
        return size;
    }

    @Override public void paintIcon(Component c, Graphics raw, int x, int y) {
        Graphics2D g = (Graphics2D) raw.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.translate(x, y);
        double s = size / 24.0;
        g.scale(s, s);
        g.setColor(color);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        draw(g, name);
        g.dispose();
    }

    public static void paint(Graphics2D g, String name, Color color, double cx, double cy, double size) {
        Graphics2D h = (Graphics2D) g.create();
        h.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        h.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        h.translate(cx - size / 2, cy - size / 2);
        h.scale(size / 24.0, size / 24.0);
        h.setColor(color);
        h.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        draw(h, name);
        h.dispose();
    }

    private static void line(Graphics2D g, double x1, double y1, double x2, double y2) {
        g.draw(new Line2D.Double(x1, y1, x2, y2));
    }

    private static void poly(Graphics2D g, double... p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        g.draw(path);
    }

    private static void circle(Graphics2D g, double cx, double cy, double r) {
        g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    }

    private static void dot(Graphics2D g, double cx, double cy, double r) {
        g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    }

    private static void rect(Graphics2D g, double x, double y, double w, double h, double r) {
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r));
    }

    private static void user(Graphics2D g, double cx, double top, double scale) {
        circle(g, cx, top + 4 * scale, 4 * scale);
        Path2D.Double p = new Path2D.Double();
        p.moveTo(cx - 8 * scale, top + 17 * scale);
        p.curveTo(cx - 8 * scale, top + 12.6 * scale, cx - 4.4 * scale, top + 10 * scale, cx, top + 10 * scale);
        p.curveTo(cx + 4.4 * scale, top + 10 * scale, cx + 8 * scale, top + 12.6 * scale, cx + 8 * scale, top + 17 * scale);
        g.draw(p);
    }

    private static void draw(Graphics2D g, String name) {
        switch (name) {
            case "grid" -> {
                rect(g, 3, 3, 7, 7, 1.5); rect(g, 14, 3, 7, 7, 1.5); rect(g, 14, 14, 7, 7, 1.5); rect(g, 3, 14, 7, 7, 1.5);
            }
            case "chat" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(7, 4); p.lineTo(17, 4); p.quadTo(21, 4, 21, 8); p.lineTo(21, 13); p.quadTo(21, 17, 17, 17);
                p.lineTo(11, 17); p.lineTo(6.5, 20.5); p.lineTo(7, 17); p.quadTo(3, 17, 3, 13); p.lineTo(3, 8); p.quadTo(3, 4, 7, 4); p.closePath();
                g.draw(p);
            }
            case "chatDots" -> {
                draw(g, "chat");
                dot(g, 8, 10.5, 1.2); dot(g, 12, 10.5, 1.2); dot(g, 16, 10.5, 1.2);
            }
            case "mail" -> {
                rect(g, 3, 5, 18, 14, 2.5); poly(g, 3.5, 7, 12, 13, 20.5, 7);
            }
            case "inbox" -> {
                poly(g, 22, 12, 16, 12, 14, 15, 10, 15, 8, 12, 2, 12);
                Path2D.Double p = new Path2D.Double();
                p.moveTo(5.5, 5); p.lineTo(18.5, 5); p.lineTo(22, 12); p.lineTo(22, 18); p.quadTo(22, 20, 20, 20);
                p.lineTo(4, 20); p.quadTo(2, 20, 2, 18); p.lineTo(2, 12); p.closePath();
                g.draw(p);
            }
            case "monitor" -> {
                rect(g, 2.5, 3.5, 19, 13, 2); line(g, 12, 16.5, 12, 20.5); line(g, 8, 20.5, 16, 20.5);
            }
            case "network" -> {
                rect(g, 9, 2.5, 6, 5, 1); rect(g, 2.5, 16.5, 6, 5, 1); rect(g, 15.5, 16.5, 6, 5, 1);
                poly(g, 12, 7.5, 12, 12); poly(g, 5.5, 16.5, 5.5, 12, 18.5, 12, 18.5, 16.5);
            }
            case "radar" -> {
                circle(g, 12, 12, 9.5); circle(g, 12, 12, 5.5); dot(g, 12, 12, 1.6); line(g, 12, 12, 18.7, 5.3);
            }
            case "bell" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(6, 8.5); p.curveTo(6, 5, 8.7, 2.5, 12, 2.5); p.curveTo(15.3, 2.5, 18, 5, 18, 8.5);
                p.curveTo(18, 14.5, 20.5, 16.5, 20.5, 16.5); p.lineTo(3.5, 16.5); p.curveTo(3.5, 16.5, 6, 14.5, 6, 8.5); p.closePath();
                g.draw(p);
                Path2D.Double c = new Path2D.Double();
                c.moveTo(10, 20.5); c.quadTo(12, 22.3, 14, 20.5);
                g.draw(c);
            }
            case "music" -> {
                circle(g, 6, 18, 3); circle(g, 18, 16, 3); poly(g, 9, 18, 9, 5, 21, 3, 21, 16);
            }
            case "volume" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(11, 5); p.lineTo(6, 9); p.lineTo(2.5, 9); p.lineTo(2.5, 15); p.lineTo(6, 15); p.lineTo(11, 19); p.closePath();
                g.draw(p);
                g.draw(new Arc2D.Double(9, 7.5, 7, 9, -50, 100, Arc2D.OPEN));
                g.draw(new Arc2D.Double(9, 4, 12, 16, -55, 110, Arc2D.OPEN));
            }
            case "logout" -> {
                poly(g, 9, 20.5, 5, 20.5, 3.5, 19, 3.5, 5, 5, 3.5, 9, 3.5);
                poly(g, 16, 16.5, 20.5, 12, 16, 7.5); line(g, 20.5, 12, 9, 12);
            }
            case "refresh" -> {
                g.draw(new Arc2D.Double(3.5, 3.5, 17, 17, 70, 280, Arc2D.OPEN));
                poly(g, 13, 2, 16.5, 4.3, 13.6, 7.4);
            }
            case "menu" -> {
                line(g, 4, 6, 20, 6); line(g, 4, 12, 20, 12); line(g, 4, 18, 20, 18);
            }
            case "chevronDown" -> poly(g, 6, 9, 12, 15, 18, 9);
            case "chevronRight" -> poly(g, 9, 6, 15, 12, 9, 18);
            case "chevronLeft" -> poly(g, 15, 6, 9, 12, 15, 18);
            case "arrowRight" -> {
                line(g, 4, 12, 20, 12); poly(g, 14, 6, 20, 12, 14, 18);
            }
            case "arrowLeft" -> {
                line(g, 20, 12, 4, 12); poly(g, 10, 6, 4, 12, 10, 18);
            }
            case "user" -> user(g, 12, 3, 1.05);
            case "users" -> {
                user(g, 9, 4, 0.95);
                Path2D.Double p = new Path2D.Double();
                p.moveTo(16, 4.4); p.curveTo(18, 5, 18.8, 7.8, 17.8, 9.6); p.curveTo(17.3, 10.4, 16.7, 10.9, 16, 11.2);
                g.draw(p);
                Path2D.Double q = new Path2D.Double();
                q.moveTo(18.5, 14.3); q.curveTo(20.5, 15.1, 22, 17, 22, 20.2);
                g.draw(q);
            }
            case "userPlus" -> {
                user(g, 9.5, 3.5, 1.0); line(g, 19, 8, 19, 14); line(g, 16, 11, 22, 11);
            }
            case "phone" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(5, 3.5); p.lineTo(8.3, 3.5); p.lineTo(10, 8.3); p.lineTo(7.7, 9.9);
                p.curveTo(8.9, 12.4, 11.6, 15.1, 14.1, 16.3); p.lineTo(15.7, 14); p.lineTo(20.5, 15.7); p.lineTo(20.5, 19);
                p.curveTo(20.5, 20, 19.6, 20.9, 18.5, 20.8); p.curveTo(10.3, 20.3, 3.7, 13.7, 3.2, 5.5); p.curveTo(3.1, 4.4, 4, 3.5, 5, 3.5); p.closePath();
                g.draw(p);
            }
            case "phoneOff" -> {
                draw(g, "phone"); line(g, 22, 2, 2, 22);
            }
            case "smartphone" -> {
                rect(g, 6, 2, 12, 20, 2.5); line(g, 11, 18, 13, 18);
            }
            case "video" -> {
                rect(g, 2, 6, 14, 12, 2.5); poly(g, 16, 10.5, 22, 7, 22, 17, 16, 13.5);
            }
            case "videoOff" -> {
                draw(g, "video"); line(g, 2, 2, 22, 22);
            }
            case "mic" -> {
                rect(g, 9, 2.5, 6, 11.5, 3);
                Path2D.Double p = new Path2D.Double();
                p.moveTo(5.5, 11); p.curveTo(5.5, 14.6, 8.4, 17.5, 12, 17.5); p.curveTo(15.6, 17.5, 18.5, 14.6, 18.5, 11);
                g.draw(p);
                line(g, 12, 17.5, 12, 21.5);
            }
            case "micOff" -> {
                draw(g, "mic"); line(g, 3, 3, 21, 21);
            }
            case "search" -> {
                circle(g, 11, 11, 7); line(g, 20.5, 20.5, 16.2, 16.2);
            }
            case "plus" -> {
                line(g, 12, 5, 12, 19); line(g, 5, 12, 19, 12);
            }
            case "send" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(21.5, 2.5); p.lineTo(14.5, 21.5); p.lineTo(10.8, 13.2); p.lineTo(2.5, 9.5); p.closePath();
                g.draw(p);
                line(g, 21.5, 2.5, 10.8, 13.2);
            }
            case "image" -> {
                rect(g, 3, 3, 18, 18, 2.5); circle(g, 9, 9, 2); poly(g, 21, 15, 16, 10, 5, 21);
            }
            case "check" -> poly(g, 20, 6.5, 9.5, 17, 4, 11.5);
            case "checks" -> {
                poly(g, 17, 6.5, 7.5, 16.5, 3, 12); poly(g, 22, 6.5, 12.5, 16.5, 11, 15);
            }
            case "x" -> {
                line(g, 18, 6, 6, 18); line(g, 6, 6, 18, 18);
            }
            case "info" -> {
                circle(g, 12, 12, 9.5); line(g, 12, 16.5, 12, 11.5); dot(g, 12, 7.8, 1.3);
            }
            case "alert" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(10.3, 3.9); p.quadTo(12, 1.2, 13.7, 3.9); p.lineTo(21.6, 17.6); p.quadTo(23, 20.5, 19.8, 20.5);
                p.lineTo(4.2, 20.5); p.quadTo(1, 20.5, 2.4, 17.6); p.closePath();
                g.draw(p);
                line(g, 12, 9, 12, 13.5); dot(g, 12, 17, 1.3);
            }
            case "checkCircle" -> {
                circle(g, 12, 12, 9.5); poly(g, 16.5, 9, 10.5, 15, 7.5, 12);
            }
            case "xCircle" -> {
                circle(g, 12, 12, 9.5); line(g, 15, 9, 9, 15); line(g, 9, 9, 15, 15);
            }
            case "help" -> {
                circle(g, 12, 12, 9.5);
                Path2D.Double p = new Path2D.Double();
                p.moveTo(9.2, 9.2); p.curveTo(9.5, 6.3, 14.8, 6.3, 14.8, 9.4); p.curveTo(14.8, 11.4, 12, 11.6, 12, 13.6);
                g.draw(p);
                dot(g, 12, 17, 1.3);
            }
            case "shield" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(12, 21.5); p.curveTo(12, 21.5, 20, 17.7, 20, 11.5); p.lineTo(20, 5); p.lineTo(12, 2.5); p.lineTo(4, 5);
                p.lineTo(4, 11.5); p.curveTo(4, 17.7, 12, 21.5, 12, 21.5); p.closePath();
                g.draw(p);
            }
            case "shieldCheck" -> {
                draw(g, "shield"); poly(g, 15.5, 9.5, 11, 14, 8.5, 11.5);
            }
            case "ban" -> {
                circle(g, 12, 12, 9.5); line(g, 5.3, 5.3, 18.7, 18.7);
            }
            case "trash" -> {
                line(g, 3, 6, 21, 6); poly(g, 19, 6, 18, 20, 16.5, 21.5, 7.5, 21.5, 6, 20, 5, 6); poly(g, 9, 6, 9, 3, 15, 3, 15, 6);
                line(g, 10, 11, 10, 17); line(g, 14, 11, 14, 17);
            }
            case "edit" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(16.5, 3.5); p.lineTo(20.5, 7.5); p.lineTo(8, 20); p.lineTo(3.5, 20.5); p.lineTo(4, 16); p.closePath();
                g.draw(p);
            }
            case "wifi" -> {
                g.draw(new Arc2D.Double(2, 6, 20, 18, 40, 100, Arc2D.OPEN));
                g.draw(new Arc2D.Double(5.5, 9.5, 13, 12, 40, 100, Arc2D.OPEN));
                dot(g, 12, 18.5, 1.6);
            }
            case "server" -> {
                rect(g, 3, 3, 18, 8, 2); rect(g, 3, 13, 18, 8, 2); dot(g, 7, 7, 1.2); dot(g, 7, 17, 1.2);
            }
            case "lock" -> {
                rect(g, 4.5, 10.5, 15, 11, 2.5);
                Path2D.Double p = new Path2D.Double();
                p.moveTo(8, 10.5); p.lineTo(8, 7); p.curveTo(8, 4.6, 9.8, 2.8, 12, 2.8); p.curveTo(14.2, 2.8, 16, 4.6, 16, 7); p.lineTo(16, 10.5);
                g.draw(p);
            }
            case "eye" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(2, 12); p.curveTo(4.5, 7, 8, 5, 12, 5); p.curveTo(16, 5, 19.5, 7, 22, 12);
                p.curveTo(19.5, 17, 16, 19, 12, 19); p.curveTo(8, 19, 4.5, 17, 2, 12); p.closePath();
                g.draw(p);
                circle(g, 12, 12, 3);
            }
            case "clock" -> {
                circle(g, 12, 12, 9.5); poly(g, 12, 6.5, 12, 12, 15.5, 14);
            }
            case "activity" -> poly(g, 22, 12, 18, 12, 15, 20.5, 9, 3.5, 6, 12, 2, 12);
            case "trendUp" -> {
                poly(g, 22, 7, 13.5, 15.5, 8.5, 10.5, 2, 17); poly(g, 16, 7, 22, 7, 22, 13);
            }
            case "sliders" -> {
                line(g, 4, 6, 20, 6); line(g, 4, 12, 20, 12); line(g, 4, 18, 20, 18);
                g.setColor(g.getColor());
                dot(g, 8, 6, 2.2); dot(g, 15, 12, 2.2); dot(g, 10, 18, 2.2);
            }
            case "download" -> {
                line(g, 12, 3, 12, 15); poly(g, 7, 10, 12, 15, 17, 10); poly(g, 3, 15, 3, 19, 5, 21, 19, 21, 21, 19, 21, 15);
            }
            case "filter" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(3, 4); p.lineTo(21, 4); p.lineTo(14, 12.5); p.lineTo(14, 19); p.lineTo(10, 21); p.lineTo(10, 12.5); p.closePath();
                g.draw(p);
            }
            case "calendar" -> {
                rect(g, 3, 4.5, 18, 17, 2.5); line(g, 16, 2.5, 16, 6.5); line(g, 8, 2.5, 8, 6.5); line(g, 3, 10, 21, 10);
            }
            case "group" -> {
                circle(g, 12, 7.5, 3.2); circle(g, 5.3, 10, 2.4); circle(g, 18.7, 10, 2.4);
                Path2D.Double p = new Path2D.Double();
                p.moveTo(6.5, 20); p.curveTo(6.5, 16, 9, 13.5, 12, 13.5); p.curveTo(15, 13.5, 17.5, 16, 17.5, 20);
                g.draw(p);
                Path2D.Double l = new Path2D.Double();
                l.moveTo(1.5, 19); l.curveTo(1.5, 16.2, 3, 14.6, 5, 14.5);
                g.draw(l);
                Path2D.Double r = new Path2D.Double();
                r.moveTo(22.5, 19); r.curveTo(22.5, 16.2, 21, 14.6, 19, 14.5);
                g.draw(r);
            }
            case "sun" -> {
                circle(g, 12, 12, 4);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    line(g, 12 + Math.cos(a) * 7, 12 + Math.sin(a) * 7, 12 + Math.cos(a) * 9.5, 12 + Math.sin(a) * 9.5);
                }
            }
            case "eyeOff" -> {
                Path2D.Double p = new Path2D.Double();
                p.moveTo(2, 12); p.curveTo(4.5, 7, 8, 5, 12, 5); p.curveTo(16, 5, 19.5, 7, 22, 12);
                p.curveTo(19.5, 17, 16, 19, 12, 19); p.curveTo(8, 19, 4.5, 17, 2, 12); p.closePath();
                g.draw(p);
                circle(g, 12, 12, 3);
                line(g, 3.5, 3.5, 20.5, 20.5);
            }
            case "wifiOff" -> {
                g.draw(new Arc2D.Double(1, 4, 22, 20, 40, 100, Arc2D.OPEN));
                g.draw(new Arc2D.Double(4.5, 8, 15, 14, 40, 100, Arc2D.OPEN));
                g.draw(new Arc2D.Double(8, 12, 8, 7.5, 40, 100, Arc2D.OPEN));
                dot(g, 12, 19.5, 1.5);
                line(g, 3, 3, 21, 21);
            }
            case "settings" -> {
                Path2D.Double p = new Path2D.Double();
                for (int i = 0; i < 8; i++) {
                    double c = Math.toRadians(i * 45);
                    double[][] pts = {{-17, 7.4}, {-10, 10.2}, {10, 10.2}, {17, 7.4}};
                    for (int k = 0; k < pts.length; k++) {
                        double t = c + Math.toRadians(pts[k][0]), r = pts[k][1];
                        double x = 12 + Math.cos(t) * r, y = 12 + Math.sin(t) * r;
                        if (i == 0 && k == 0) p.moveTo(x, y); else p.lineTo(x, y);
                    }
                }
                p.closePath();
                g.draw(p);
                circle(g, 12, 12, 3.2);
            }
            case "dot" -> dot(g, 12, 12, 5);
            case "home" -> {
                poly(g, 3, 10.5, 12, 3, 21, 10.5); poly(g, 5.5, 9, 5.5, 20.5, 18.5, 20.5, 18.5, 9); poly(g, 10, 20.5, 10, 14.5, 14, 14.5, 14, 20.5);
            }
            default -> circle(g, 12, 12, 8);
        }
    }
}
