package campus.ui;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Supplier;

public final class Dialogs {
    public enum Kind { INFO, SUCCESS, WARNING, ERROR, QUESTION, FORM }

    private Dialogs() {
    }

    public static void info(Component parent, String title, String message) {
        message(parent, title, message, Kind.INFO);
    }

    public static void success(Component parent, String title, String message) {
        message(parent, title, message, Kind.SUCCESS);
    }

    public static void warning(Component parent, String title, String message) {
        message(parent, title, message, Kind.WARNING);
    }

    public static void error(Component parent, String message) {
        message(parent, "Something went wrong", message, Kind.ERROR);
    }

    public static void message(Component parent, String title, String message, Kind kind) {
        show(parent, kind, null, title, null, text(message), new String[]{"OK"}, 0, false, null);
    }

    public static boolean confirm(Component parent, String title, String message, String yes, boolean danger) {
        return show(parent, danger ? Kind.WARNING : Kind.QUESTION, null, title, null, text(message), new String[]{"Cancel", yes}, 1, danger, null) == 1;
    }

    public static int options(Component parent, String title, String message, Kind kind, String... buttons) {
        return show(parent, kind, null, title, null, text(message), buttons, buttons.length - 1, false, null);
    }

    public static boolean form(Component parent, String icon, String title, String subtitle, JComponent body, String ok, Supplier<String> validator) {
        return show(parent, Kind.FORM, icon, title, subtitle, body, new String[]{"Cancel", ok}, 1, false, validator) == 1;
    }

    public static boolean form(Component parent, String icon, String title, String subtitle, JComponent body, String ok) {
        return form(parent, icon, title, subtitle, body, ok, null);
    }

    public static void view(Component parent, String icon, String title, String subtitle, JComponent body) {
        show(parent, Kind.FORM, icon, title, subtitle, body, new String[]{"Close"}, 0, false, null);
    }

    public static int panel(Component parent, String icon, String title, String subtitle, JComponent body, String... buttons) {
        return show(parent, Kind.FORM, icon, title, subtitle, body, buttons, buttons.length - 1, false, null);
    }

    public static String input(Component parent, String icon, String title, String label, String initial) {
        JTextField f = new JTextField(initial == null ? "" : initial, 24);
        Form form = new Form(1).field(label, true, f, null);
        SwingUtilities.invokeLater(f::requestFocusInWindow);
        return form(parent, icon, title, null, form, "Save") ? f.getText() : null;
    }

    public static <T> T choose(Component parent, String icon, String title, String label, T[] options) {
        JComboBox<T> box = new JComboBox<>(options);
        Form form = new Form(1).field(label, true, box, null);
        return form(parent, icon, title, null, form, "Continue") ? options[Math.max(0, box.getSelectedIndex())] : null;
    }

    private static JComponent text(String message) {
        JTextArea t = new JTextArea(message == null ? "" : message);
        t.setFont(Theme.fit(Theme.font(14, false), message));
        t.setForeground(Theme.TEXT);
        t.setEditable(false);
        t.setFocusable(false);
        t.setOpaque(false);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setBorder(null);
        int width = Math.min(460, Math.max(300, t.getFontMetrics(t.getFont()).stringWidth(longestLine(message)) + 10));
        t.setSize(new Dimension(width, Short.MAX_VALUE));
        t.setPreferredSize(new Dimension(width, t.getPreferredSize().height));
        return t;
    }

    private static String longestLine(String s) {
        String best = "";
        if (s != null) for (String line : s.split("\n")) if (line.length() > best.length()) best = line;
        return best;
    }

    private static String iconFor(Kind kind) {
        return switch (kind) {
            case SUCCESS -> "checkCircle";
            case WARNING -> "alert";
            case ERROR -> "xCircle";
            case QUESTION -> "help";
            default -> "info";
        };
    }

    private static Color[] colors(Kind kind) {
        return switch (kind) {
            case SUCCESS -> new Color[]{Theme.GREEN, Theme.GREEN_SOFT};
            case WARNING -> new Color[]{Theme.AMBER, Theme.AMBER_SOFT};
            case ERROR, FORM -> new Color[]{Theme.RED, Theme.RED_SOFT};
            default -> new Color[]{Theme.BLUE, Theme.BLUE_SOFT};
        };
    }

    private static int show(Component parent, Kind kind, String icon, String title, String subtitle, JComponent body,
                            String[] buttons, int primary, boolean danger, Supplier<String> validator) {
        if (!SwingUtilities.isEventDispatchThread()) {
            int[] answer = {-1};
            try {
                SwingUtilities.invokeAndWait(() -> answer[0] = show(parent, kind, icon, title, subtitle, body, buttons, primary, danger, validator));
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            }
            return answer[0];
        }
        Window owner = parent == null ? null : parent instanceof Window w ? w : SwingUtilities.getWindowAncestor(parent);
        JDialog d = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        d.setUndecorated(true);
        boolean glass = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                .isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
        int margin = glass ? 18 : 0;
        if (glass) d.setBackground(new Color(0, 0, 0, 0));
        final int[] result = {-1};

        JPanel outer = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics raw) {
                if (!glass) return;
                Graphics2D g = (Graphics2D) raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                for (int i = margin; i > 0; i -= 2) {
                    g.setColor(new Color(17, 24, 39, Math.max(1, (margin - i) / 2)));
                    g.fill(new RoundRectangle2D.Float(margin - i, margin - i + 4, getWidth() - 2 * (margin - i), getHeight() - 2 * (margin - i) - 4, 20 + i * 2, 20 + i * 2));
                }
                g.dispose();
            }
        };
        outer.setOpaque(false);
        outer.setBorder(new EmptyBorder(margin, margin, margin, margin));
        Theme.RoundPanel card = new Theme.RoundPanel(new BorderLayout(), Theme.WHITE, glass ? 20 : 0, Theme.LINE);
        if (!glass) card.setBorder(new LineBorder(Theme.LINE_STRONG, 1));
        outer.add(card);

        JPanel head = Theme.transparent(new BorderLayout(14, 0));
        head.setBorder(new EmptyBorder(22, 24, 6, 18));
        Color[] c = colors(kind);
        head.add(Theme.iconTile(icon != null ? icon : iconFor(kind), c[0], c[1], 44), BorderLayout.WEST);
        JPanel words = Theme.transparent(null);
        words.setLayout(new BoxLayout(words, BoxLayout.Y_AXIS));
        JLabel t = Theme.heading(title, 18);
        words.add(Box.createVerticalGlue());
        words.add(t);
        if (subtitle != null && !subtitle.isBlank()) {
            words.add(Box.createVerticalStrut(3));
            words.add(Theme.label(subtitle, 13, Theme.MUTED, false));
        }
        words.add(Box.createVerticalGlue());
        head.add(words, BorderLayout.CENTER);
        JButton close = Theme.iconButton("x", "Close");
        Theme.restyle(close, Theme.Style.GHOST);
        close.setPreferredSize(new Dimension(34, 34));
        close.addActionListener(e -> d.dispose());
        JPanel closeBox = Theme.transparent(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        closeBox.add(close);
        head.add(closeBox, BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);

        JPanel middle = Theme.transparent(new BorderLayout(0, 10));
        middle.setBorder(new EmptyBorder(kind == Kind.FORM ? 16 : 10, kind == Kind.FORM ? 24 : 82, 18, 24));
        body.setOpaque(false);
        middle.add(body, BorderLayout.CENTER);
        JLabel problem = Theme.label(" ", 13, Theme.RED, true);
        problem.setIcon(Icons.of("alert", 15, Theme.RED));
        problem.setIconTextGap(8);
        problem.setVisible(false);
        middle.add(problem, BorderLayout.SOUTH);
        card.add(middle, BorderLayout.CENTER);

        JPanel foot = Theme.transparent(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, Theme.LINE), new EmptyBorder(14, 24, 16, 14)));
        for (int i = 0; i < buttons.length; i++) {
            int index = i;
            JButton b = Theme.button(buttons[i], null, i == primary ? (danger ? Theme.Style.PRIMARY : Theme.Style.PRIMARY) : Theme.Style.SECONDARY);
            b.setPreferredSize(new Dimension(Math.max(96, b.getPreferredSize().width), 40));
            b.addActionListener(e -> {
                if (index == primary && validator != null) {
                    String error = validator.get();
                    if (error != null) {
                        problem.setText(error);
                        problem.setVisible(true);
                        d.pack();
                        return;
                    }
                }
                result[0] = index;
                d.dispose();
            });
            foot.add(b);
            if (i == primary) d.getRootPane().setDefaultButton(b);
        }
        card.add(foot, BorderLayout.SOUTH);

        MouseAdapter drag = new MouseAdapter() {
            Point start;
            @Override public void mousePressed(MouseEvent e) { start = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                if (start == null) return;
                Point p = d.getLocation();
                d.setLocation(p.x + e.getX() - start.x, p.y + e.getY() - start.y);
            }
        };
        head.addMouseListener(drag);
        head.addMouseMotionListener(drag);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        JPanel root = (JPanel) d.getContentPane();
        root.setOpaque(false);
        root.setLayout(new BorderLayout());
        root.add(outer);
        d.pack();
        Dimension size = d.getSize();
        d.setSize(Math.max(size.width, 420 + 2 * margin), size.height);
        d.setLocationRelativeTo(owner != null && owner.isShowing() ? owner : null);
        if (owner == null) d.setAlwaysOnTop(true);
        d.setVisible(true);
        return result[0];
    }
}
