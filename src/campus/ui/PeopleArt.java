package campus.ui;

import java.awt.*;
import java.awt.geom.*;

public final class PeopleArt {
    static final double W = 640, H = 420;
    private static final double GROUND = 366;

    private PeopleArt() {
    }

    private enum Hair { AFRO, FADE, SIDE_PART, LONG }
    private enum Pose { PHONE, GESTURE, TABLET, RELAXED }

    private record Person(double x, double height, boolean facingRight, Color skin, Color hair, Hair style,
                          Color shirt, Color pants, boolean skirt, Pose pose, Color shoes) {
    }

    public static void paint(Graphics2D raw, double x, double y, double w, double h) {
        Graphics2D g = (Graphics2D) raw.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.clip(new Rectangle2D.Double(x, y, w, h));
        double s = Math.max(w / W, h / H);
        g.translate(x + (w - W * s) / 2, y + (h - H * s) / 2);
        g.scale(s, s);
        scene(g);
        g.dispose();
    }

    private static void scene(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(255, 247, 245), 0, (float) GROUND, new Color(253, 232, 230)));
        g.fill(new Rectangle2D.Double(0, 0, W, H));
        g.setColor(new Color(248, 220, 216));
        g.fill(new Rectangle2D.Double(0, GROUND - 4, W, H - GROUND + 4));
        g.setColor(new Color(241, 205, 200));
        g.fill(new Rectangle2D.Double(0, GROUND - 4, W, 3));

        RoundRectangle2D win = new RoundRectangle2D.Double(208, 34, 196, 120, 14, 14);
        g.setPaint(new GradientPaint(0, 34, new Color(219, 234, 254), 0, 154, new Color(239, 246, 255)));
        g.fill(win);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(6));
        g.draw(win);
        g.draw(new Line2D.Double(306, 36, 306, 152));
        g.setStroke(new BasicStroke(4));
        g.draw(new Line2D.Double(210, 94, 402, 94));
        g.setColor(new Color(255, 255, 255, 170));
        g.fill(new Ellipse2D.Double(228, 58, 46, 16));
        g.fill(new Ellipse2D.Double(330, 112, 52, 16));

        g.setColor(new Color(254, 226, 226));
        g.fill(new RoundRectangle2D.Double(470, 52, 74, 58, 10, 10));
        g.setColor(new Color(248, 113, 113));
        g.fill(new Ellipse2D.Double(487, 66, 18, 18));
        Path2D.Double hill = new Path2D.Double();
        hill.moveTo(474, 106); hill.lineTo(500, 84); hill.lineTo(516, 96); hill.lineTo(528, 86); hill.lineTo(540, 106); hill.closePath();
        g.setColor(new Color(220, 38, 38));
        g.fill(hill);
        plant(g, 612, GROUND);
        plant(g, 26, GROUND);

        g.setColor(new Color(219, 160, 155, 90));
        for (double px : new double[]{100, 215, 468, 560}) g.fill(new Ellipse2D.Double(px - 46, GROUND - 9, 92, 16));
        g.fill(new Ellipse2D.Double(250, GROUND - 9, 200, 16));

        g.setColor(new Color(239, 68, 68, 150));
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{2f, 7f}, 0f));
        Path2D.Double links = new Path2D.Double();
        links.moveTo(140, 50); links.quadTo(220, 12, 306, 30);
        links.moveTo(306, 30); links.quadTo(350, 20, 382, 50); links.moveTo(468, 50); links.quadTo(510, 40, 548, 62);
        links.moveTo(306, 30); links.quadTo(330, 90, 372, 170);
        g.draw(links);
        hub(g, 306, 30);

        Person woman = new Person(104, 262, true, new Color(124, 78, 48), new Color(34, 24, 20), Hair.AFRO,
                new Color(234, 88, 12), new Color(51, 65, 85), false, Pose.PHONE, new Color(30, 41, 59));
        Person colleague = new Person(470, 280, false, new Color(96, 60, 38), new Color(26, 20, 17), Hair.FADE,
                new Color(5, 150, 105), new Color(68, 64, 60), false, Pose.GESTURE, new Color(41, 37, 36));
        Person friend = new Person(566, 258, false, new Color(250, 222, 201), new Color(222, 177, 92), Hair.LONG,
                new Color(220, 38, 38), new Color(30, 41, 59), true, Pose.TABLET, new Color(127, 29, 29));

        desk(g);
        seatedMan(g);
        person(g, woman);
        person(g, colleague);
        person(g, friend);

        bubble(g, 44, 30, 96, 44, true);
        phoneWaves(g, 92, 52);
        bubble(g, 382, 36, 86, 42, false);
        dots(g, 425, 57);
        bubble(g, 548, 44, 70, 42, false);
        Icons.paint(g, "check", new Color(220, 38, 38), 583, 65, 24);
    }

    private static void plant(Graphics2D g, double x, double ground) {
        g.setColor(new Color(22, 101, 52));
        double[][] leaves = {{-26, -96, 30, 60, -25}, {-6, -118, 26, 70, 10}, {8, -94, 30, 58, 35}, {-18, -70, 24, 44, -45}, {6, -72, 24, 44, 50}};
        for (double[] l : leaves) {
            Graphics2D h = (Graphics2D) g.create();
            h.translate(x + l[0] + l[2] / 2, ground - 40 + l[1] + l[3] / 2);
            h.rotate(Math.toRadians(l[4]));
            h.setColor(l[4] > 0 ? new Color(21, 128, 61) : new Color(22, 101, 52));
            h.fill(new Ellipse2D.Double(-l[2] / 2, -l[3] / 2, l[2], l[3]));
            h.dispose();
        }
        Path2D.Double pot = new Path2D.Double();
        pot.moveTo(x - 22, ground - 44); pot.lineTo(x + 22, ground - 44); pot.lineTo(x + 16, ground); pot.lineTo(x - 16, ground); pot.closePath();
        g.setColor(new Color(255, 255, 255));
        g.fill(pot);
        g.setColor(new Color(241, 205, 200));
        g.fill(new Rectangle2D.Double(x - 22, ground - 44, 44, 6));
    }

    private static void hub(Graphics2D g, double cx, double cy) {
        g.setColor(new Color(220, 38, 38, 40));
        g.fill(new Ellipse2D.Double(cx - 30, cy - 30, 60, 60));
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(cx - 21, cy - 21, 42, 42));
        g.setColor(new Color(254, 202, 202));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Ellipse2D.Double(cx - 21, cy - 21, 42, 42));
        Icons.paint(g, "wifi", new Color(220, 38, 38), cx, cy + 1, 24);
    }

    private static void bubble(Graphics2D g, double x, double y, double w, double h, boolean tailLeft) {
        Path2D.Double tail = new Path2D.Double();
        double tx = tailLeft ? x + 22 : x + w - 22;
        tail.moveTo(tx - 9, y + h - 2); tail.lineTo(tx + (tailLeft ? 2 : -2), y + h + 14); tail.lineTo(tx + 9, y + h - 2); tail.closePath();
        Area shape = new Area(new RoundRectangle2D.Double(x, y, w, h, 20, 20));
        shape.add(new Area(tail));
        g.setColor(new Color(17, 24, 39, 20));
        Graphics2D s = (Graphics2D) g.create();
        s.translate(0, 3);
        s.fill(shape);
        s.dispose();
        g.setColor(Color.WHITE);
        g.fill(shape);
        g.setColor(new Color(254, 202, 202));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(shape);
    }

    private static void dots(Graphics2D g, double cx, double cy) {
        g.setColor(new Color(220, 38, 38));
        for (int i = -1; i <= 1; i++) g.fill(new Ellipse2D.Double(cx + i * 14 - 4.5, cy - 4.5, 9, 9));
    }

    private static void phoneWaves(Graphics2D g, double cx, double cy) {
        Icons.paint(g, "phone", new Color(220, 38, 38), cx - 14, cy, 22);
        g.setColor(new Color(220, 38, 38));
        g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(cx - 4, cy - 9, 14, 18, -50, 100, Arc2D.OPEN));
        g.draw(new Arc2D.Double(cx - 2, cy - 15, 26, 30, -50, 100, Arc2D.OPEN));
    }

    private static void desk(Graphics2D g) {
        g.setColor(new Color(148, 163, 184));
        g.fill(new RoundRectangle2D.Double(262, 270, 8, 94, 4, 4));
        g.fill(new RoundRectangle2D.Double(424, 270, 8, 94, 4, 4));
        g.setColor(new Color(203, 213, 225));
        g.fill(new Rectangle2D.Double(270, 300, 154, 5));
        g.setColor(new Color(71, 85, 105));
        g.fill(new RoundRectangle2D.Double(354, 236, 12, 24, 4, 4));
        g.fill(new RoundRectangle2D.Double(336, 256, 48, 7, 6, 6));
        g.setColor(new Color(30, 41, 59));
        g.fill(new RoundRectangle2D.Double(304, 160, 112, 80, 12, 12));
        g.setColor(new Color(248, 250, 252));
        g.fill(new RoundRectangle2D.Double(310, 166, 100, 66, 7, 7));
        g.setColor(new Color(220, 38, 38));
        g.fill(new RoundRectangle2D.Double(310, 166, 24, 66, 7, 7));
        g.fill(new Rectangle2D.Double(326, 166, 8, 66));
        g.setColor(new Color(255, 255, 255, 200));
        for (int i = 0; i < 3; i++) g.fill(new Ellipse2D.Double(317, 174 + i * 15, 10, 10));
        g.setColor(new Color(226, 232, 240));
        g.fill(new RoundRectangle2D.Double(340, 174, 44, 11, 10, 10));
        g.fill(new RoundRectangle2D.Double(340, 206, 36, 11, 10, 10));
        g.setColor(new Color(254, 202, 202));
        g.fill(new RoundRectangle2D.Double(360, 190, 44, 11, 10, 10));
        g.setColor(new Color(226, 232, 240));
        g.fill(new RoundRectangle2D.Double(340, 222, 64, 6, 6, 6));
        g.setColor(new Color(212, 163, 115));
        g.fill(new RoundRectangle2D.Double(248, 262, 196, 12, 6, 6));
        g.setColor(new Color(176, 125, 82));
        g.fill(new Rectangle2D.Double(250, 271, 192, 3));
        g.setColor(new Color(226, 232, 240));
        g.fill(new RoundRectangle2D.Double(282, 255, 58, 8, 4, 4));
        g.setColor(new Color(148, 163, 184));
        for (int i = 0; i < 9; i++) g.fill(new Rectangle2D.Double(286 + i * 6, 257.5, 3.5, 2));
        g.setColor(new Color(226, 232, 240));
        g.fill(new Ellipse2D.Double(392, 255, 13, 8));
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Double(418, 244, 16, 19, 4, 4));
        g.setColor(new Color(220, 38, 38));
        g.setStroke(new BasicStroke(2.5f));
        g.draw(new Arc2D.Double(429, 248, 10, 10, -90, 180, Arc2D.OPEN));
        g.fill(new Rectangle2D.Double(418, 249, 16, 4));
    }

    private static void seatedMan(Graphics2D g) {
        Color skin = new Color(247, 214, 190), shirt = new Color(37, 99, 235), pants = new Color(55, 65, 81);
        g.setColor(new Color(71, 85, 105));
        g.fill(new RoundRectangle2D.Double(178, 196, 16, 104, 10, 10));
        g.fill(new RoundRectangle2D.Double(182, 290, 70, 10, 8, 8));
        g.setColor(new Color(100, 116, 139));
        g.fill(new Rectangle2D.Double(212, 300, 7, 52));
        g.fill(new RoundRectangle2D.Double(188, 348, 56, 6, 6, 6));
        g.setColor(new Color(51, 65, 85));
        g.fill(new Ellipse2D.Double(185, 351, 9, 9));
        g.fill(new Ellipse2D.Double(238, 351, 9, 9));
        stroke(g, pants.darker(), 17, 212, 286, 266, 292);
        stroke(g, pants, 17, 205, 288, 262, 290, 266, 352);
        shoe(g, 268, GROUND - 6, true, new Color(30, 41, 59));
        stroke(g, shade(shirt, 0.82f), 14, 222, 214, 246, 246, 292, 252);
        hand(g, skin, 295, 252);
        Path2D.Double torso = new Path2D.Double();
        torso.moveTo(194, 290); torso.lineTo(196, 214); torso.quadTo(198, 200, 212, 198);
        torso.lineTo(232, 198); torso.quadTo(246, 200, 246, 214); torso.lineTo(242, 290); torso.closePath();
        g.setColor(shirt);
        g.fill(torso);
        g.setColor(shade(shirt, 0.9f));
        g.fill(new Rectangle2D.Double(219, 204, 3, 82));
        g.setColor(shade(skin, 0.92f));
        g.fill(new RoundRectangle2D.Double(214, 182, 14, 20, 6, 6));
        head(g, 223, 166, skin, new Color(107, 68, 35), Hair.SIDE_PART, true);
        stroke(g, shirt, 14, 236, 214, 262, 240, 306, 250);
        hand(g, skin, 309, 251);
    }

    private static void person(Graphics2D g, Person p) {
        double k = p.height / 270.0;
        Graphics2D h = (Graphics2D) g.create();
        h.translate(p.x, GROUND);
        if (!p.facingRight) h.scale(-1, 1);
        h.scale(k, k);
        Color sleeve = p.shirt, backSleeve = shade(p.shirt, 0.8f);

        switch (p.pose) {
            case TABLET -> stroke(h, backSleeve, 14, -16, -192, -6, -150, 12, -160);
            case PHONE -> {
            }
            default -> stroke(h, backSleeve, 14, -18, -192, -26, -150, -22, -112);
        }
        if (p.pose != Pose.TABLET && p.pose != Pose.PHONE) hand(h, shade(p.skin, 0.94f), -22, -108);

        if (p.skirt) {
            h.setColor(shade(p.skin, 0.95f));
            h.fill(new RoundRectangle2D.Double(-14, -76, 11, 70, 6, 6));
            h.fill(new RoundRectangle2D.Double(4, -76, 11, 70, 6, 6));
            Path2D.Double skirt = new Path2D.Double();
            skirt.moveTo(-24, -124); skirt.lineTo(24, -124); skirt.lineTo(32, -66); skirt.quadTo(0, -60, -32, -66); skirt.closePath();
            h.setColor(p.pants);
            h.fill(skirt);
        } else {
            h.setColor(shade(p.pants, 0.85f));
            h.fill(new RoundRectangle2D.Double(-19, -124, 17, 120, 8, 8));
            h.setColor(p.pants);
            h.fill(new RoundRectangle2D.Double(1, -124, 17, 120, 8, 8));
            h.fill(new RoundRectangle2D.Double(-20, -128, 39, 22, 8, 8));
        }
        shoe(h, -12, -6, true, p.shoes);
        shoe(h, 10, -6, true, p.shoes);

        Path2D.Double torso = new Path2D.Double();
        double sw = p.skirt ? 27 : 31, ww = p.skirt ? 21 : 26;
        torso.moveTo(-sw, -194); torso.quadTo(-sw, -208, -sw + 12, -209); torso.lineTo(sw - 12, -209); torso.quadTo(sw, -208, sw, -194);
        torso.lineTo(ww, -120); torso.lineTo(-ww, -120); torso.closePath();
        h.setColor(sleeve);
        h.fill(torso);
        h.setColor(shade(sleeve, 0.88f));
        Path2D.Double collar = new Path2D.Double();
        collar.moveTo(-9, -209); collar.lineTo(0, -196); collar.lineTo(9, -209); collar.closePath();
        h.setColor(shade(p.skin, 0.92f));
        h.fill(collar);

        h.setColor(shade(p.skin, 0.9f));
        h.fill(new RoundRectangle2D.Double(-7, -224, 14, 18, 6, 6));
        head(h, 2, -242, p.skin, p.hair, p.style, true);

        switch (p.pose) {
            case PHONE -> {
                stroke(h, backSleeve, 14, -20, -194, -40, -168, -26, -232);
                h.setColor(new Color(17, 24, 39));
                Graphics2D ph = (Graphics2D) h.create();
                ph.translate(-25, -246);
                ph.rotate(Math.toRadians(-12));
                ph.fill(new RoundRectangle2D.Double(-5, -13, 11, 25, 4, 4));
                ph.dispose();
                hand(h, shade(p.skin, 0.96f), -27, -236);
                stroke(h, sleeve, 14, 18, -194, 26, -150, 22, -112);
                hand(h, p.skin, 22, -108);
            }
            case GESTURE -> {
                stroke(h, sleeve, 14, 18, -194, 36, -150, 56, -168);
                Graphics2D palm = (Graphics2D) h.create();
                palm.translate(60, -172);
                palm.rotate(Math.toRadians(-30));
                palm.setColor(p.skin);
                palm.fill(new Ellipse2D.Double(-7, -9, 14, 18));
                palm.fill(new RoundRectangle2D.Double(-2, -18, 5, 12, 5, 5));
                palm.dispose();
            }
            case TABLET -> {
                Graphics2D tab = (Graphics2D) h.create();
                tab.translate(22, -168);
                tab.rotate(Math.toRadians(-18));
                tab.setColor(new Color(30, 41, 59));
                tab.fill(new RoundRectangle2D.Double(-16, -24, 32, 44, 6, 6));
                tab.setColor(new Color(224, 242, 254));
                tab.fill(new RoundRectangle2D.Double(-13, -21, 26, 38, 4, 4));
                tab.setColor(new Color(220, 38, 38));
                tab.fill(new RoundRectangle2D.Double(-9, -16, 14, 5, 4, 4));
                tab.setColor(new Color(148, 163, 184));
                tab.fill(new RoundRectangle2D.Double(-9, -7, 18, 4, 4, 4));
                tab.fill(new RoundRectangle2D.Double(-9, 0, 12, 4, 4, 4));
                tab.dispose();
                hand(h, shade(p.skin, 0.95f), 10, -158);
                stroke(h, sleeve, 14, 16, -194, 24, -150, 30, -156);
                hand(h, p.skin, 32, -156);
            }
            default -> {
                stroke(h, sleeve, 14, 18, -194, 26, -150, 22, -112);
                hand(h, p.skin, 22, -108);
            }
        }
        h.dispose();
    }

    private static void head(Graphics2D g, double cx, double cy, Color skin, Color hair, Hair style, boolean right) {
        double rx = 19, ry = 22;
        Ellipse2D face = new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry);
        g.setColor(hair);
        switch (style) {
            case AFRO -> {
                g.fill(new Ellipse2D.Double(cx - 31, cy - 36, 58, 56));
                g.fill(new Ellipse2D.Double(cx - 34, cy - 18, 26, 30));
            }
            case LONG -> {
                g.fill(new RoundRectangle2D.Double(cx - 25, cy - 26, 44, 70, 22, 22));
                g.setColor(shade(hair, 0.86f));
                g.fill(new RoundRectangle2D.Double(cx - 25, cy + 4, 20, 40, 14, 14));
                g.setColor(hair);
            }
            default -> {
            }
        }
        g.setColor(shade(skin, 0.9f));
        g.fill(new Ellipse2D.Double(cx - rx - 4, cy - 4, 10, 13));
        g.setColor(skin);
        g.fill(face);
        g.setColor(hair);
        Area top;
        switch (style) {
            case AFRO -> {
                top = new Area(new Ellipse2D.Double(cx - 24, cy - 32, 48, 26));
                g.fill(top);
            }
            case FADE -> {
                Area cap = new Area(new Ellipse2D.Double(cx - rx - 1, cy - ry - 3, 2 * rx + 2, 2 * ry + 2));
                cap.intersect(new Area(new Rectangle2D.Double(cx - 30, cy - 40, 60, 28)));
                g.fill(cap);
                Area side = new Area(new Ellipse2D.Double(cx - rx - 1, cy - ry - 2, 2 * rx, 2 * ry));
                side.intersect(new Area(new Rectangle2D.Double(cx - rx - 2, cy - 14, 11, 16)));
                g.fill(side);
                Area beard = new Area(face);
                beard.intersect(new Area(new Rectangle2D.Double(cx - 30, cy + 5, 60, 30)));
                beard.subtract(new Area(new Ellipse2D.Double(cx - 1, cy + 6, 16, 8)));
                g.setColor(shade(hair, 1.1f));
                g.fill(beard);
            }
            case SIDE_PART -> {
                Area cap = new Area(new Ellipse2D.Double(cx - rx - 2, cy - ry - 4, 2 * rx + 4, 2 * ry + 2));
                cap.intersect(new Area(new Rectangle2D.Double(cx - 30, cy - 40, 60, 30)));
                g.fill(cap);
                Path2D.Double quiff = new Path2D.Double();
                quiff.moveTo(cx - 14, cy - 18); quiff.quadTo(cx + 4, cy - 34, cx + 22, cy - 14); quiff.quadTo(cx + 8, cy - 20, cx - 2, cy - 10); quiff.closePath();
                g.fill(quiff);
                Area side = new Area(new Ellipse2D.Double(cx - rx - 2, cy - ry - 2, 2 * rx, 2 * ry));
                side.intersect(new Area(new Rectangle2D.Double(cx - rx - 3, cy - 14, 10, 14)));
                g.fill(side);
            }
            case LONG -> {
                Area cap = new Area(new Ellipse2D.Double(cx - rx - 3, cy - ry - 5, 2 * rx + 6, 2 * ry + 4));
                cap.intersect(new Area(new Rectangle2D.Double(cx - 30, cy - 40, 60, 29)));
                g.fill(cap);
                Path2D.Double fringe = new Path2D.Double();
                fringe.moveTo(cx - 8, cy - 22); fringe.quadTo(cx + 14, cy - 22, cx + 20, cy - 4); fringe.quadTo(cx + 8, cy - 14, cx - 4, cy - 12); fringe.closePath();
                g.fill(fringe);
                g.fill(new RoundRectangle2D.Double(cx - rx - 4, cy - 16, 12, 40, 10, 10));
            }
        }
        Color ink = new Color(31, 22, 18);
        g.setColor(ink);
        double ex = right ? 6 : -6;
        g.fill(new Ellipse2D.Double(cx + ex - 4, cy - 3, 4.6, 5.4));
        g.fill(new Ellipse2D.Double(cx + ex + 7, cy - 3, 4.6, 5.4));
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(cx + ex - 2.6, cy - 2.2, 1.6, 1.6));
        g.fill(new Ellipse2D.Double(cx + ex + 8.4, cy - 2.2, 1.6, 1.6));
        g.setColor(style == Hair.LONG || style == Hair.SIDE_PART ? shade(hair, 0.7f) : ink);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + ex - 4.5, cy - 7.5, cx + ex + 0.5, cy - 8.5));
        g.draw(new Line2D.Double(cx + ex + 7, cy - 8.5, cx + ex + 12, cy - 7.5));
        g.setColor(shade(skin, 0.78f));
        g.draw(new Arc2D.Double(cx + ex + 1, cy + 1, 7, 7, 200, 120, Arc2D.OPEN));
        Color lips = style == Hair.FADE ? new Color(240, 225, 215) : skin.getRed() < 160 ? new Color(70, 32, 24) : new Color(190, 80, 70);
        g.setColor(lips);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(cx + ex - 1, cy + 4, 12, 8, 200, 140, Arc2D.OPEN));
        if (skin.getRed() > 200) {
            g.setColor(new Color(244, 114, 114, 60));
            g.fill(new Ellipse2D.Double(cx + ex - 7, cy + 2, 8, 5));
            g.fill(new Ellipse2D.Double(cx + ex + 11, cy + 2, 8, 5));
        }
    }

    private static void stroke(Graphics2D g, Color c, float width, double... points) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(points[0], points[1]);
        if (points.length == 6) p.quadTo(points[2], points[3], points[4], points[5]);
        else for (int i = 2; i < points.length; i += 2) p.lineTo(points[i], points[i + 1]);
        g.setColor(c);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(p);
    }

    private static void hand(Graphics2D g, Color skin, double x, double y) {
        g.setColor(skin);
        g.fill(new Ellipse2D.Double(x - 6.5, y - 6.5, 13, 13));
    }

    private static void shoe(Graphics2D g, double x, double y, boolean right, Color c) {
        g.setColor(c);
        g.fill(new RoundRectangle2D.Double(x - 11 + (right ? 3 : -3), y - 4, 24, 11, 10, 10));
    }

    private static Color shade(Color c, float f) {
        return new Color(Math.min(255, (int) (c.getRed() * f)), Math.min(255, (int) (c.getGreen() * f)), Math.min(255, (int) (c.getBlue() * f)));
    }
}
