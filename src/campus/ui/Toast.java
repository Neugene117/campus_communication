package campus.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;

final class Toast {
    private static JWindow window;
    private static Timer hide;

    private Toast() {
    }

    static void show(String title, String body, Runnable onClick) {
        close();
        JWindow w = new JWindow();
        w.setAlwaysOnTop(true);
        w.setFocusableWindowState(false);
        boolean clear = translucent();
        if (clear) w.setBackground(new Color(0, 0, 0, 0));
        String t = title.toLowerCase();
        String icon = t.contains("computer") ? "monitor" : t.contains("email") ? "mail" : t.contains("call") ? "phone" : "chatDots";
        Color fg = t.contains("computer") ? Theme.AMBER : t.contains("email") ? Theme.BLUE : Theme.RED;
        Color bg = t.contains("computer") ? Theme.AMBER_SOFT : t.contains("email") ? Theme.BLUE_SOFT : Theme.RED_SOFT;

        Theme.RoundPanel card = new Theme.RoundPanel(new BorderLayout(14, 0), Theme.WHITE, 18, Theme.LINE);
        card.shadow = clear;
        card.setBorder(new EmptyBorder(14, 14, 16, 12));
        JPanel tile = Theme.transparent(new BorderLayout());
        tile.add(Theme.iconTile(icon, fg, bg, 42), BorderLayout.NORTH);
        card.add(tile, BorderLayout.WEST);
        JPanel text = Theme.transparent(null);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel head = Theme.label(shorten(title, 42), 14, Theme.INK, true);
        JLabel line = Theme.label(shorten(body, 58), 13, Theme.TEXT, false);
        text.add(head);
        text.add(Box.createVerticalStrut(4));
        text.add(line);
        if (onClick != null) {
            text.add(Box.createVerticalStrut(6));
            JLabel open = Theme.label("Click to open", 12, fg, true);
            open.setIcon(Icons.of("arrowRight", 14, fg));
            open.setHorizontalTextPosition(SwingConstants.LEFT);
            text.add(open);
        }
        card.add(text, BorderLayout.CENTER);
        JButton x = Theme.button("", "x", Theme.Style.GHOST);
        x.setBorder(new EmptyBorder(4, 4, 4, 4));
        x.setToolTipText("Dismiss");
        x.addActionListener(e -> close());
        JPanel corner = Theme.transparent(new BorderLayout());
        corner.add(x, BorderLayout.NORTH);
        card.add(corner, BorderLayout.EAST);

        JPanel root = new JPanel(new BorderLayout());
        root.setOpaque(!clear);
        root.setBackground(Theme.WHITE);
        root.setBorder(clear ? new EmptyBorder(6, 6, 10, 6) : BorderFactory.createLineBorder(Theme.LINE));
        root.add(card);
        w.setContentPane(root);
        w.pack();
        w.setSize(Math.max(360, Math.min(440, w.getWidth())), w.getHeight());
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        w.setLocation(screen.x + screen.width - w.getWidth() - 14, screen.y + screen.height - w.getHeight() - 14);
        MouseAdapter click = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                close();
                if (onClick != null) onClick.run();
            }
        };
        card.addMouseListener(click);
        for (Component c : text.getComponents()) c.addMouseListener(click);
        if (onClick != null) card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        window = w;
        hide = new Timer(6500, e -> close());
        hide.setRepeats(false);
        hide.start();
        w.setVisible(true);
    }

    static void close() {
        if (hide != null) hide.stop();
        if (window != null) window.dispose();
        window = null;
    }

    private static boolean translucent() {
        try {
            return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                    .isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
        } catch (Exception e) {
            return false;
        }
    }

    private static String shorten(String s, int max) {
        s = s.replace('\n', ' ').trim();
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }
}
