package campus.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public final class Form extends JPanel {
    private final int columns;
    private int column, row;

    public Form(int columns) {
        super(new GridBagLayout());
        this.columns = columns;
        setOpaque(false);
    }

    public Form field(String label, boolean required, JComponent input, String help) {
        return add(label, required, input, help, 1);
    }

    public Form wide(String label, boolean required, JComponent input, String help) {
        if (column != 0) { column = 0; row++; }
        return add(label, required, input, help, columns);
    }

    public Form full(JComponent c) {
        if (column != 0) { column = 0; row++; }
        GridBagConstraints g = constraints(columns);
        c.setAlignmentX(0);
        add(c, g);
        row++;
        return this;
    }

    private Form add(String label, boolean required, JComponent input, String help, int span) {
        JPanel cell = new JPanel() {
            @Override public Dimension getMinimumSize() { return new Dimension(90, getPreferredSize().height); }
        };
        cell.setOpaque(false);
        cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
        if (label != null) {
            JLabel l = Theme.label("<html>" + Theme.html(label) + (required ? " <font color='#dc2626'>*</font>" : "") + "</html>", 13, Theme.INK, true);
            l.setAlignmentX(0);
            cell.add(l);
            cell.add(Box.createVerticalStrut(7));
        }
        JComponent shown = style(input);
        shown.setAlignmentX(0);
        cell.add(shown);
        if (help != null && !help.isBlank()) {
            cell.add(Box.createVerticalStrut(6));
            JLabel h = Theme.label(help, 12, Theme.MUTED, false);
            h.setAlignmentX(0);
            cell.add(h);
        }
        add(cell, constraints(span));
        column += span;
        if (column >= columns) { column = 0; row++; }
        return this;
    }

    private GridBagConstraints constraints(int span) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = column;
        g.gridy = row;
        g.gridwidth = span;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.NORTHWEST;
        boolean last = column + span >= columns;
        g.insets = new Insets(0, 0, 18, last ? 0 : 22);
        return g;
    }

    static JComponent style(JComponent input) {
        if (input instanceof JTextArea a) return Theme.area(a);
        if (input instanceof JTextField f && !(f.getBorder() instanceof javax.swing.border.CompoundBorder c && c.getOutsideBorder() instanceof Theme.RoundBorder)) Theme.field(f);
        if (input instanceof JComboBox<?> c && !(c.getUI() instanceof javax.swing.plaf.basic.BasicComboBoxUI && c.getBorder() instanceof javax.swing.border.CompoundBorder)) Theme.combo(c);
        if (input instanceof JCheckBox b) Theme.check(b);
        if (input.getPreferredSize().width < 220 && !(input instanceof JCheckBox))
            input.setPreferredSize(new Dimension(260, input.getPreferredSize().height));
        return input;
    }

    public static JLabel note(String text) {
        JLabel l = Theme.label("<html>" + Theme.html(text) + "</html>", 12, Theme.MUTED, false);
        l.setBorder(new EmptyBorder(0, 0, 0, 0));
        return l;
    }
}
