package campus.ui;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.basic.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.Arrays;

public class Theme {
    public static final Color RED=new Color(220,38,38), RED_DARK=new Color(185,28,28), RED_SOFT=new Color(254,242,242), RED_LINE=new Color(254,202,202);
    public static final Color DARK=new Color(127,29,29), INK=new Color(17,24,39), TEXT=new Color(55,65,81), MUTED=new Color(107,114,128), FAINT=new Color(156,163,175);
    public static final Color WHITE=Color.WHITE, BG=new Color(244,246,249), SURFACE=new Color(249,250,251), LINE=new Color(229,231,235), LINE_STRONG=new Color(209,213,219), HOVER=new Color(243,244,246);
    public static final Color GREEN=new Color(5,150,105), GREEN_SOFT=new Color(220,252,231), BLUE=new Color(2,132,199), BLUE_SOFT=new Color(224,242,254);
    public static final Color AMBER=new Color(217,119,6), AMBER_SOFT=new Color(254,243,199), VIOLET=new Color(124,58,237), VIOLET_SOFT=new Color(237,233,254);
    public static final Color GOLD=new Color(251,191,36), BUBBLE=new Color(254,236,236);

    private static final String FAMILY=pick("Segoe UI","Inter","Helvetica Neue","SansSerif");
    private static final String SEMIBOLD=pick("Segoe UI Semibold",FAMILY);

    private static String pick(String... names) {
        java.util.List<String> have=Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for(String n:names)if(have.contains(n)||n.equals("SansSerif"))return n;
        return "SansSerif";
    }

    public static void install() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        }
        catch(Exception ignored) {
        }
        System.setProperty("awt.useSystemAAFontSettings","on");
        for(String key:new String[] {"Label.font","TextField.font","PasswordField.font","TextArea.font","List.font","Table.font","ComboBox.font","CheckBox.font","RadioButton.font","MenuItem.font","Menu.font","PopupMenu.font","ToolTip.font","OptionPane.messageFont","OptionPane.buttonFont","TitledBorder.font","FileChooser.listFont"})
            UIManager.put(key,font(14,false));
        UIManager.put("Button.font",font(13,true));
        UIManager.put("TableHeader.font",font(12,true));
        UIManager.put("Label.foreground",INK);
        UIManager.put("Panel.background",WHITE);
        UIManager.put("OptionPane.background",WHITE);
        UIManager.put("OptionPane.messageForeground",INK);
        UIManager.put("Viewport.background",WHITE);
        UIManager.put("TextField.selectionBackground",RED_LINE);
        UIManager.put("TextArea.selectionBackground",RED_LINE);
        UIManager.put("PasswordField.selectionBackground",RED_LINE);
        UIManager.put("TextField.caretForeground",INK);
        UIManager.put("ComboBox.selectionBackground",RED_SOFT);
        UIManager.put("ComboBox.selectionForeground",RED);
        UIManager.put("ComboBox.background",WHITE);
        UIManager.put("List.selectionBackground",RED_SOFT);
        UIManager.put("List.selectionForeground",RED);
        UIManager.put("Table.selectionBackground",RED_SOFT);
        UIManager.put("Table.selectionForeground",INK);
        UIManager.put("CheckBox.background",WHITE);
        UIManager.put("PopupMenu.background",WHITE);
        UIManager.put("PopupMenu.border",new CompoundBorder(new LineBorder(LINE,1),new EmptyBorder(6,6,6,6)));
        UIManager.put("MenuItem.background",WHITE);
        UIManager.put("MenuItem.foreground",INK);
        UIManager.put("MenuItem.selectionBackground",RED_SOFT);
        UIManager.put("MenuItem.selectionForeground",RED);
        UIManager.put("MenuItem.border",new EmptyBorder(8,10,8,16));
        UIManager.put("MenuItem.acceleratorForeground",MUTED);
        UIManager.put("Separator.foreground",LINE);
        UIManager.put("ToolTip.background",INK);
        UIManager.put("ToolTip.foreground",WHITE);
        UIManager.put("ToolTip.border",new EmptyBorder(7,10,7,10));
        UIManager.put("ScrollBar.width",10);
        UIManager.put("ProgressBar.foreground",RED);
        ToolTipManager.sharedInstance().setInitialDelay(350);
    }

    public static Font font(int size,boolean bold) {
        return bold?new Font(SEMIBOLD,SEMIBOLD.equals(FAMILY)?Font.BOLD:Font.PLAIN,size):new Font(FAMILY,Font.PLAIN,size);
    }
    public static Font heavy(int size) {
        return new Font(FAMILY,Font.BOLD,size);
    }
    static Font fit(Font f,String text) {
        if(f==null||text==null||text.isEmpty()||f.canDisplayUpTo(text)<0)return f;
        return new Font("Dialog",f.getStyle()==Font.PLAIN&&f.getFamily().contains("Semibold")?Font.BOLD:f.getStyle(),f.getSize());
    }

    public static class Label extends JLabel {
        private Font base;
        public Label(String s) {
            super(s);
        }
        @Override public void setFont(Font f) {
            base=f;
            super.setFont(fit(f,getText()));
        }
        @Override public void setText(String s) {
            super.setText(s);
            if(base!=null)super.setFont(fit(base,s));
        }
    }

    public static JLabel label(String s,int size,Color color,boolean bold) {
        JLabel l=new Label(s);
        l.setFont(font(size,bold));
        l.setForeground(color);
        return l;
    }
    public static JLabel heading(String s,int size) {
        JLabel l=new Label(s);
        l.setFont(heavy(size));
        l.setForeground(INK);
        return l;
    }
    public static JLabel caption(String s) {
        JLabel l=label(s.toUpperCase(),11,MUTED,true);
        return l;
    }
    public static JPanel panel(LayoutManager layout,Color bg) {
        JPanel p=new JPanel(layout);
        p.setBackground(bg);
        return p;
    }
    public static JPanel vertical(Color bg) {
        JPanel p=panel(null,bg);
        p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));
        return p;
    }
    public static JPanel transparent(LayoutManager layout) {
        JPanel p=new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    public enum Style { PRIMARY, SECONDARY, SOFT, SUCCESS, DANGER, GHOST }

    public static JButton button(String s,boolean primary) {
        return button(s,null,primary?Style.PRIMARY:Style.SECONDARY);
    }
    public static JButton button(String s,String icon,Style style) {
        RoundButton b=new RoundButton(s);
        b.style(style);
        if(icon!=null)b.setIcon(Icons.of(icon,16,b.getForeground()));
        b.setIconTextGap(8);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(9,16,9,16));
        b.setFont(font(13,true));
        return b;
    }
    public static JButton iconButton(String icon,String tip) {
        RoundButton b=new RoundButton("");
        b.style(Style.SECONDARY);
        b.setIcon(Icons.of(icon,18,TEXT));
        b.setToolTipText(tip);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(9,9,9,9));
        b.setPreferredSize(new Dimension(40,40));
        return b;
    }
    public static void restyle(JButton b,Style style) {
        if(b instanceof RoundButton r) {
            r.style(style);
            if(r.getIcon() instanceof Icons i)r.setIcon(i.color(r.getForeground()));
        }
    }

    public static void field(JTextField f) {
        f.setForeground(INK);
        f.setBackground(SURFACE);
        f.setCaretColor(INK);
        f.setSelectionColor(RED_LINE);
        f.setFont(font(14,false));
        f.setBorder(new CompoundBorder(new RoundBorder(10),new EmptyBorder(10,13,10,13)));
        f.setMaximumSize(new Dimension(Integer.MAX_VALUE,44));
        f.setPreferredSize(new Dimension(f.getPreferredSize().width,44));
        focusRepaint(f);
    }
    public static JScrollPane area(JTextArea a) {
        a.setForeground(INK);
        a.setBackground(SURFACE);
        a.setCaretColor(INK);
        a.setSelectionColor(RED_LINE);
        a.setFont(font(14,false));
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setBorder(new EmptyBorder(10,13,10,13));
        JScrollPane s=scroll(a);
        s.setBorder(new RoundBorder(10));
        s.getViewport().setBackground(SURFACE);
        a.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) { s.repaint(); }
            public void focusLost(FocusEvent e) { s.repaint(); }
        });
        return s;
    }
    private static void focusRepaint(JComponent c) {
        c.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) { c.repaint(); }
            public void focusLost(FocusEvent e) { c.repaint(); }
        });
    }
    public static <T> JComboBox<T> combo(JComboBox<T> c) {
        c.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() {
                JButton b=new JButton(Icons.of("chevronDown",16,MUTED));
                b.setBorder(new EmptyBorder(0,6,0,12));
                b.setContentAreaFilled(false);
                b.setFocusPainted(false);
                b.setOpaque(false);
                return b;
            }
            @Override public void paintCurrentValueBackground(Graphics g,Rectangle bounds,boolean hasFocus) {
                g.setColor(comboBox.getBackground());
                g.fillRect(bounds.x,bounds.y,bounds.width,bounds.height);
            }
            @Override protected ComboPopup createPopup() {
                BasicComboPopup p=new BasicComboPopup(comboBox);
                p.setBorder(new CompoundBorder(new LineBorder(LINE,1),new EmptyBorder(4,4,4,4)));
                return p;
            }
        });
        c.setBackground(WHITE);
        c.setForeground(INK);
        c.setFont(font(14,false));
        c.setBorder(new CompoundBorder(new RoundBorder(10),new EmptyBorder(2,8,2,2)));
        c.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l,Object v,int i,boolean sel,boolean focus) {
                super.getListCellRendererComponent(l,v,i,sel,false);
                setBorder(new EmptyBorder(8,8,8,8));
                setFont(fit(font(14,false),String.valueOf(v)));
                setBackground(sel&&i>=0?RED_SOFT:WHITE);
                setForeground(sel&&i>=0?RED:INK);
                return this;
            }
        });
        c.setPreferredSize(new Dimension(Math.max(160,c.getPreferredSize().width+20),44));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE,44));
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        focusRepaint(c);
        return c;
    }
    public static JCheckBox check(JCheckBox b) {
        b.setOpaque(false);
        b.setFont(font(13,false));
        b.setForeground(TEXT);
        b.setFocusPainted(false);
        b.setIconTextGap(9);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setIcon(new CheckIcon(false));
        b.setSelectedIcon(new CheckIcon(true));
        b.setRolloverIcon(new CheckIcon(false));
        b.setRolloverSelectedIcon(new CheckIcon(true));
        return b;
    }
    private record CheckIcon(boolean on) implements Icon {
        public int getIconWidth() { return 18; }
        public int getIconHeight() { return 18; }
        public void paintIcon(Component c,Graphics raw,int x,int y) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(on?RED:WHITE);
            g.fillRoundRect(x,y,17,17,7,7);
            g.setColor(on?RED:LINE_STRONG);
            g.drawRoundRect(x,y,17,17,7,7);
            if(on)Icons.paint(g,"check",WHITE,x+8.5,y+8.5,13);
            g.dispose();
        }
    }

    public static class RoundBorder extends AbstractBorder {
        private final int radius;
        public RoundBorder(int radius) {
            this.radius=radius;
        }
        @Override public Insets getBorderInsets(Component c) {
            return new Insets(1,1,1,1);
        }
        @Override public void paintBorder(Component c,Graphics raw,int x,int y,int w,int h) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            Container parent=c.getParent();
            while(parent!=null&&!parent.isOpaque()&&!(parent instanceof RoundPanel))parent=parent.getParent();
            Color outside=parent!=null?parent.getBackground():WHITE;
            Shape inner=new RoundRectangle2D.Float(x+.5f,y+.5f,w-1f,h-1f,radius*2,radius*2);
            Area corners=new Area(new Rectangle(x,y,w,h));
            corners.subtract(new Area(inner));
            g.setColor(outside);
            g.fill(corners);
            boolean focus=focused(c);
            g.setColor(focus?new Color(248,113,113):LINE_STRONG);
            g.setStroke(new BasicStroke(focus?1.6f:1f));
            g.draw(inner);
            g.dispose();
        }
        private static boolean focused(Component c) {
            if(c.hasFocus())return true;
            if(c instanceof JScrollPane s&&s.getViewport().getView()!=null)return s.getViewport().getView().hasFocus();
            if(c instanceof JComboBox<?> b)return b.hasFocus()||b.isPopupVisible();
            return false;
        }
    }

    public static JScrollPane scroll(Component c) {
        JScrollPane s=new JScrollPane(c);
        s.setBorder(null);
        s.getVerticalScrollBar().setUnitIncrement(18);
        s.getHorizontalScrollBar().setUnitIncrement(18);
        s.getVerticalScrollBar().setUI(new SlimScrollBar());
        s.getHorizontalScrollBar().setUI(new SlimScrollBar());
        s.getVerticalScrollBar().setPreferredSize(new Dimension(10,10));
        s.getHorizontalScrollBar().setPreferredSize(new Dimension(10,10));
        s.getVerticalScrollBar().setOpaque(false);
        return s;
    }
    private static class SlimScrollBar extends BasicScrollBarUI {
        @Override protected JButton createDecreaseButton(int o) { return zero(); }
        @Override protected JButton createIncreaseButton(int o) { return zero(); }
        private static JButton zero() {
            JButton b=new JButton();
            b.setPreferredSize(new Dimension(0,0));
            b.setMinimumSize(new Dimension(0,0));
            b.setMaximumSize(new Dimension(0,0));
            return b;
        }
        @Override protected void paintTrack(Graphics g,JComponent c,Rectangle r) {
        }
        @Override protected void paintThumb(Graphics raw,JComponent c,Rectangle r) {
            if(r.isEmpty())return;
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(isThumbRollover()||isDragging?new Color(156,163,175):new Color(209,213,219));
            boolean vertical=scrollbar.getOrientation()==JScrollBar.VERTICAL;
            if(vertical)g.fillRoundRect(r.x+2,r.y+2,r.width-4,r.height-4,6,6);
            else g.fillRoundRect(r.x+2,r.y+2,r.width-4,r.height-4,6,6);
            g.dispose();
        }
    }
    public static void table(JTable t) {
        t.setRowHeight(46);
        t.setShowVerticalLines(false);
        t.setShowHorizontalLines(true);
        t.setGridColor(new Color(240,241,244));
        t.setIntercellSpacing(new Dimension(0,1));
        t.setSelectionBackground(RED_SOFT);
        t.setSelectionForeground(INK);
        t.setBackground(WHITE);
        t.setFillsViewportHeight(true);
        t.setFont(font(13,false));
        JTableHeader h=t.getTableHeader();
        h.setReorderingAllowed(false);
        h.setPreferredSize(new Dimension(h.getPreferredSize().width,40));
        h.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable table,Object v,boolean sel,boolean focus,int row,int col) {
                super.getTableCellRendererComponent(table,v==null?"":String.valueOf(v).toUpperCase(),false,false,row,col);
                setFont(font(11,true));
                setForeground(MUTED);
                setBackground(SURFACE);
                setBorder(new CompoundBorder(new MatteBorder(0,0,1,0,LINE),new EmptyBorder(0,14,0,14)));
                return this;
            }
        });
        t.setDefaultRenderer(Object.class,new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable table,Object v,boolean sel,boolean focus,int row,int col) {
                super.getTableCellRendererComponent(table,v,sel,false,row,col);
                setBorder(new EmptyBorder(0,14,0,14));
                setFont(fit(font(13,false),String.valueOf(v)));
                setForeground(INK);
                return this;
            }
        });
    }

    public static RoundPanel card(LayoutManager layout) {
        RoundPanel p=new RoundPanel(layout,WHITE,18,LINE);
        p.shadow=true;
        return p;
    }
    public static JComponent iconTile(String icon,Color fg,Color bg,int size) {
        return new JComponent() {
            {
                setPreferredSize(new Dimension(size,size));
                setMinimumSize(new Dimension(size,size));
                setMaximumSize(new Dimension(size,size));
            }
            @Override protected void paintComponent(Graphics raw) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(bg);
                g.fillRoundRect(0,0,getWidth(),getHeight(),size/2,size/2);
                g.dispose();
                Icons.paint((Graphics2D)raw,icon,fg,getWidth()/2.0,getHeight()/2.0,size*0.5);
            }
        };
    }
    public static void paintLogo(Graphics2D g0,double x,double y,double size) {
        Graphics2D g=(Graphics2D)g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        g.translate(x,y);
        g.scale(size/24.0,size/24.0);
        g.setPaint(new GradientPaint(0,0,new Color(239,68,68),24,24,RED_DARK));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(0,0,24,24,8,8));
        g.setColor(new Color(255,255,255,120));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(9.5,5,10,7.5,4,4));
        java.awt.geom.Path2D t=new java.awt.geom.Path2D.Double();
        t.moveTo(16,12);t.lineTo(18.5,14.8);t.lineTo(17.6,11.5);t.closePath();
        g.fill(t);
        g.setColor(WHITE);
        g.fill(new java.awt.geom.RoundRectangle2D.Double(4.5,8.5,11.5,8.5,4.4,4.4));
        java.awt.geom.Path2D f=new java.awt.geom.Path2D.Double();
        f.moveTo(7,16.6);f.lineTo(5.6,19.6);f.lineTo(9.8,16.6);f.closePath();
        g.fill(f);
        g.setColor(RED);
        for(int i=0;i<3;i++)g.fill(new java.awt.geom.Ellipse2D.Double(7.2+i*2.6,12.05,1.5,1.5));
        g.dispose();
    }
    public static JComponent logo(int size) {
        return new JComponent() {
            {
                setPreferredSize(new Dimension(size,size));
                setMinimumSize(new Dimension(size,size));
                setMaximumSize(new Dimension(size,size));
            }
            @Override protected void paintComponent(Graphics raw) {
                paintLogo((Graphics2D)raw,0,0,Math.min(getWidth(),getHeight()));
            }
        };
    }
    public static Image appIcon() {
        java.awt.image.BufferedImage im=new java.awt.image.BufferedImage(64,64,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=im.createGraphics();
        paintLogo(g,0,0,64);
        g.dispose();
        return im;
    }
    public static Image customImage(String name) {
        for(String ext:new String[] {".png",".jpg",".jpeg"}) {
            java.io.File f=campus.config.Folders.assets().resolve(name+ext).toFile();
            if(!f.isFile())continue;
            try {
                java.awt.image.BufferedImage im=javax.imageio.ImageIO.read(f);
                if(im!=null)return im;
            }
            catch(Exception ignored) {
            }
        }
        return null;
    }
    public static JLabel pill(String text,Color fg,Color bg) {
        JLabel l=new Label(text) {
            @Override protected void paintComponent(Graphics raw) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(getBackground());
                g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());
                g.setColor(getForeground().equals(WHITE)?getBackground():mix(getForeground(),getBackground(),0.25f));
                g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());
                g.dispose();
                super.paintComponent(raw);
            }
        };
        l.setFont(font(11,true));
        l.setForeground(fg);
        l.setBackground(bg);
        l.setOpaque(false);
        l.setBorder(new EmptyBorder(3,9,3,9));
        return l;
    }
    public static Color mix(Color a,Color b,float amount) {
        return new Color((int)(a.getRed()*amount+b.getRed()*(1-amount)),(int)(a.getGreen()*amount+b.getGreen()*(1-amount)),(int)(a.getBlue()*amount+b.getBlue()*(1-amount)));
    }
    public static JComponent avatar(String name,int size) {
        return new JComponent() {
            {
                setPreferredSize(new Dimension(size,size));
                setMinimumSize(new Dimension(size,size));
                setMaximumSize(new Dimension(size,size));
            }
            @Override protected void paintComponent(Graphics raw) {
                paintAvatar((Graphics2D)raw,name,0,0,size);
            }
        };
    }
    private static final Color[][] AVATAR={{new Color(254,226,226),RED},{new Color(220,252,231),GREEN},{new Color(224,242,254),BLUE},{new Color(254,243,199),AMBER},{new Color(237,233,254),VIOLET},{new Color(252,231,243),new Color(219,39,119)}};
    /** The strong colour of someone's avatar, e.g. for their name above group messages. */
    public static Color avatarColor(String name) {
        return AVATAR[Math.floorMod(name==null?0:name.hashCode(),AVATAR.length)][1];
    }
    public static void paintAvatar(Graphics2D raw,String name,int x,int y,int size) {
        Graphics2D g=(Graphics2D)raw.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Color[] c=AVATAR[Math.floorMod(name==null?0:name.hashCode(),AVATAR.length)];
        g.setColor(c[0]);
        g.fillOval(x,y,size,size);
        String letters=initials(name);
        g.setFont(font(Math.max(10,size*2/5),true));
        g.setColor(c[1]);
        FontMetrics m=g.getFontMetrics();
        g.drawString(letters,x+(size-m.stringWidth(letters))/2,y+(size+m.getAscent()-m.getDescent())/2);
        g.dispose();
    }
    public static String initials(String name) {
        if(name==null||name.isBlank())return "?";
        String[] parts=name.trim().split("\\s+");
        String s=parts[0].substring(0,1)+(parts.length>1?parts[parts.length-1].substring(0,1):"");
        return s.toUpperCase();
    }

    public static void error(Component c,Throwable e) {
        Dialogs.error(c,e.getMessage()==null?e.toString():e.getMessage());
    }

    public static class RoundPanel extends JPanel {
        private final int radius;
        private final Color outline;
        boolean shadow;
        private float progress = 1f;
        private Timer animation;

        public RoundPanel(LayoutManager layout, Color background, int radius, Color outline) {
            super(layout);
            setBackground(background);
            setOpaque(false);
            this.radius = radius;
            this.outline = outline;
        }

        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g = (Graphics2D) raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float w=getWidth(),h=getHeight();
            if (shadow) {
                for (int i = 3; i >= 1; i--) {
                    g.setColor(new Color(17, 24, 39, 5 + (3 - i) * 3));
                    g.fill(new RoundRectangle2D.Float(0.5f, i * 0.8f, w - 1f, h - 1f - i * 0.8f, radius, radius));
                }
                h -= 2.5f;
            }
            Shape shape = new RoundRectangle2D.Float(0.5f, 0.5f, w-1f, h-1f, radius, radius);
            g.setColor(getBackground());
            g.fill(shape);
            if (outline != null) { g.setColor(outline); g.draw(shape); }
            g.dispose();
            super.paintComponent(raw);
        }

        public void animateIn() {
            if (animation != null) animation.stop();
            progress = 0f;
            final long start = System.nanoTime();
            animation = new Timer(15, e -> {
                progress = Math.min(1f, (System.nanoTime()-start)/240_000_000f);
                repaint();
                if (progress >= 1f) ((Timer)e.getSource()).stop();
            });
            animation.start();
        }

        @Override public void paint(Graphics raw) {
            if (progress >= 1f) { super.paint(raw); return; }
            Graphics2D g = (Graphics2D) raw.create();
            float ease = 1f - (1f-progress)*(1f-progress);
            g.setComposite(AlphaComposite.SrcOver.derive(Math.max(0.05f, ease)));
            g.translate(0, Math.round(9*(1f-ease)));
            super.paint(g);
            g.dispose();
        }
    }

    static class RoundButton extends JButton {
        private float hover;
        private final Timer timer;
        private Style style=Style.SECONDARY;
        RoundButton(String s) {
            super(s);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            timer = new Timer(15, e -> {
                float target = getModel().isRollover() && isEnabled() ? 1f : 0f;
                hover += (target-hover)*0.24f;
                if (Math.abs(target-hover)<0.02f) { hover=target; ((Timer)e.getSource()).stop(); }
                repaint();
            });
            getModel().addChangeListener(e -> { if (!timer.isRunning()) timer.start(); });
        }
        void style(Style s) {
            style=s;
            switch(s) {
                case PRIMARY -> { setBackground(RED); setForeground(WHITE); }
                case SUCCESS -> { setBackground(GREEN); setForeground(WHITE); }
                case SOFT -> { setBackground(RED_SOFT); setForeground(RED); }
                case DANGER -> { setBackground(WHITE); setForeground(RED); }
                case GHOST -> { setBackground(new Color(0,0,0,0)); setForeground(TEXT); }
                default -> { setBackground(WHITE); setForeground(INK); }
            }
            repaint();
        }
        @Override public void setText(String s) {
            super.setText(s);
            Font f=getFont();
            if(f!=null&&s!=null&&f.canDisplayUpTo(s)>=0)super.setFont(fit(f,s));
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            if(!isEnabled())g.setComposite(AlphaComposite.SrcOver.derive(0.5f));
            Color base=getBackground();
            int w=getWidth(),h=getHeight();
            boolean outlined=base.getAlpha()==0||base.equals(WHITE);
            Color fill;
            if(base.getAlpha()==0)fill=new Color(243,244,246,(int)(255*Math.max(hover,getModel().isPressed()?1:0)));
            else if(outlined)fill=mix(HOVER,WHITE,getModel().isPressed()?1f:hover);
            else {
                float shade=getModel().isPressed()?0.16f:0.09f*hover;
                fill=new Color((int)(base.getRed()*(1-shade)),(int)(base.getGreen()*(1-shade)),(int)(base.getBlue()*(1-shade)));
            }
            g.setColor(fill);
            g.fillRoundRect(0,0,w-1,h-1,12,12);
            if(outlined&&base.getAlpha()!=0) {
                g.setColor(style==Style.DANGER?RED_LINE:LINE_STRONG);
                g.drawRoundRect(0,0,w-1,h-1,12,12);
            }
            else if(style==Style.SOFT) {
                g.setColor(RED_LINE);
                g.drawRoundRect(0,0,w-1,h-1,12,12);
            }
            g.dispose();
            if(!isEnabled()) {
                Graphics2D t=(Graphics2D)raw.create();
                t.setComposite(AlphaComposite.SrcOver.derive(outlined||base.getAlpha()==0?0.55f:0.95f));
                super.paintComponent(t);
                t.dispose();
            }
            else super.paintComponent(raw);
        }
        @Override public void setForeground(Color c) {
            super.setForeground(c);
            if(getIcon() instanceof Icons i)super.setIcon(i.color(c));
        }
    }
    public static class HintField extends JTextField {
        private final String hint;
        public HintField(String hint) {
            this.hint=hint;
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if(getText().isEmpty()) {
                ((Graphics2D)g).setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(getFont());
                g.setColor(FAINT);
                Insets i=getInsets();
                g.drawString(hint,i.left+1,(getHeight()+g.getFontMetrics().getAscent()-g.getFontMetrics().getDescent())/2);
            }
        }
    }
    public static class HintPassword extends JPasswordField {
        private final String hint;
        public HintPassword(String hint) {
            this.hint=hint;
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if(getPassword().length==0) {
                ((Graphics2D)g).setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(getFont());
                g.setColor(FAINT);
                Insets i=getInsets();
                g.drawString(hint,i.left+1,(getHeight()+g.getFontMetrics().getAscent()-g.getFontMetrics().getDescent())/2);
            }
        }
    }
    public static class HintArea extends JTextArea {
        private final String hint;
        public HintArea(String hint,int rows,int cols) {
            super(rows,cols);
            this.hint=hint;
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if(getText().isEmpty()) {
                ((Graphics2D)g).setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(getFont());
                g.setColor(FAINT);
                Insets i=getInsets();
                g.drawString(hint,i.left+1,i.top+g.getFontMetrics().getAscent());
            }
        }
    }
    public static String html(String s) {
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\n","<br>");
    }

    public static void paintBadge(Graphics2D g0,int count,int cx,int cy,Color fill) {
        if(count<=0)return;
        Graphics2D g=(Graphics2D)g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        String s=count>99?"99+":Integer.toString(count);
        g.setFont(font(10,true));
        FontMetrics m=g.getFontMetrics();
        int h=17,w=Math.max(h,m.stringWidth(s)+10);
        g.setColor(WHITE);
        g.fillRoundRect(cx-w/2-2,cy-h/2-2,w+4,h+4,h+4,h+4);
        g.setColor(fill);
        g.fillRoundRect(cx-w/2,cy-h/2,w,h,h,h);
        g.setColor(WHITE);
        g.drawString(s,cx-m.stringWidth(s)/2,cy+(m.getAscent()-m.getDescent())/2);
        g.dispose();
    }
    public static JPanel pageTitle(String icon,String title,String subtitle) {
        JPanel p=transparent(new BorderLayout(14,0));
        p.add(iconTile(icon,RED,RED_SOFT,46),BorderLayout.WEST);
        JPanel words=transparent(new GridLayout(subtitle==null?1:2,1,0,1));
        words.add(heading(title,22));
        if(subtitle!=null)words.add(label(subtitle,13,MUTED,false));
        p.add(words,BorderLayout.CENTER);
        return p;
    }
    public static JPanel cardTitle(String title,JComponent pill,String subtitle) {
        JPanel p=transparent(null);
        p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));
        JPanel line=transparent(null);
        line.setLayout(new BoxLayout(line,BoxLayout.X_AXIS));
        line.add(label(title,16,INK,true));
        if(pill!=null) {
            line.add(Box.createHorizontalStrut(10));
            line.add(pill);
        }
        line.setAlignmentX(0);
        p.add(line);
        if(subtitle!=null) {
            p.add(Box.createVerticalStrut(3));
            JLabel s=label(subtitle,12,MUTED,false);
            s.setAlignmentX(0);
            p.add(s);
        }
        return p;
    }
    public static class Page extends JPanel implements Scrollable {
        public Page(LayoutManager layout) {
            super(layout);
            setBackground(BG);
        }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r,int o,int d) { return 18; }
        public int getScrollableBlockIncrement(Rectangle r,int o,int d) { return Math.max(18,r.height-40); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport v&&v.getHeight()>getPreferredSize().height;
        }
        public JScrollPane scroller() {
            JScrollPane s=scroll(this);
            s.setBorder(null);
            s.getViewport().setBackground(getBackground());
            return s;
        }
    }
    public static class Segmented extends JComponent {
        private final String[] options;
        private int selected,hover=-1;
        private final java.util.List<java.util.function.IntConsumer> listeners=new java.util.ArrayList<>();
        public Segmented(String... options) {
            this.options=options.clone();
            setFont(font(12,true));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter m=new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    int i=at(e.getX());
                    if(i>=0&&i!=selected) {
                        select(i);
                        for(var l:listeners)l.accept(i);
                    }
                }
                @Override public void mouseMoved(MouseEvent e) {
                    int i=at(e.getX());
                    if(i!=hover) {
                        hover=i;
                        repaint();
                    }
                }
                @Override public void mouseExited(MouseEvent e) {
                    hover=-1;
                    repaint();
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }
        public void onChange(java.util.function.IntConsumer l) { listeners.add(l); }
        public int selected() { return selected; }
        public void select(int i) {
            selected=i;
            repaint();
        }
        public void setText(int i,String text) {
            options[i]=text;
            revalidate();
            repaint();
        }
        private int width(int i) { return getFontMetrics(getFont()).stringWidth(options[i])+28; }
        private int at(int x) {
            int left=4;
            for(int i=0;i<options.length;i++) {
                int w=width(i);
                if(x>=left&&x<left+w)return i;
                left+=w;
            }
            return -1;
        }
        @Override public Dimension getPreferredSize() {
            int w=8;
            for(int i=0;i<options.length;i++)w+=width(i);
            return new Dimension(w,38);
        }
        @Override public Dimension getMaximumSize() { return getPreferredSize(); }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int h=getHeight();
            g.setColor(HOVER);
            g.fillRoundRect(0,0,getWidth()-1,h-1,12,12);
            g.setColor(LINE);
            g.drawRoundRect(0,0,getWidth()-1,h-1,12,12);
            FontMetrics m=g.getFontMetrics(getFont());
            int left=4;
            for(int i=0;i<options.length;i++) {
                int w=width(i);
                if(i==selected) {
                    g.setColor(new Color(17,24,39,14));
                    g.fillRoundRect(left,5,w,h-9,9,9);
                    g.setColor(WHITE);
                    g.fillRoundRect(left,4,w,h-9,9,9);
                    g.setColor(LINE);
                    g.drawRoundRect(left,4,w,h-9,9,9);
                }
                g.setFont(getFont());
                g.setColor(i==selected?INK:i==hover?TEXT:MUTED);
                g.drawString(options[i],left+(w-m.stringWidth(options[i]))/2,(h+m.getAscent()-m.getDescent())/2);
                left+=w;
            }
            g.dispose();
        }
    }
}
