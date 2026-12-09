package campus.ui;
import campus.controller.ChatClient;
import campus.media.Notifier;
import campus.model.Packet;
import campus.model.User;
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

public class MainFrame extends JFrame {
    final ChatClient client;
    final User user;
    final DashboardPanel dashboard;
    final ChatPanel chat;
    final EmailPanel mail;
    final CallWindow calls;
    final AdminPanel admin;
    private final CardLayout cards=new CardLayout();
    private final JPanel content=Theme.panel(cards,Theme.BG);
    private final JLabel crumbs=new JLabel();
    private final JLabel status=Theme.label("CONNECTED TO LAN",10,Theme.GREEN,true);
    private final NavItem home,chats,emails,manage;
    private final List<NavItem> items=new ArrayList<>();
    private final List<JComponent> expandedOnly=new ArrayList<>();
    private final JPanel sidebar=Theme.vertical(Theme.WHITE);
    private final JPanel statusCard;
    private boolean collapsed;
    private int unreadChats,unreadMail,requests;
    private JComponent bell;
    private final ExecutorService queue=Executors.newSingleThreadExecutor(r-> {
        Thread t=new Thread(r,"campus-ui-network");
        t.setDaemon(true);
        return t;
    });
    private final javax.swing.Timer periodic,debounce;
    private boolean refreshing,again,leaving;
    private String page="dashboard";
    public MainFrame(ChatClient client,User user) {
        super("Campus Connect | "+user.name());
        this.client=client;
        this.user=user;
        setIconImage(Theme.appIcon());
        calls=new CallWindow(this);
        admin=user.role().equals("Admin")?new AdminPanel(this):null;
        client.callEvents(calls::receive);
        client.notices(p->SwingUtilities.invokeLater(()->notice(p)));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1040,660));
        Rectangle screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1380,screen.width-24),Math.min(840,screen.height-24));
        setLocationRelativeTo(null);
        JPanel root=Theme.panel(new BorderLayout(),Theme.BG);

        sidebar.setBorder(new CompoundBorder(new MatteBorder(0,0,0,1,Theme.LINE),new EmptyBorder(18,14,16,14)));
        JPanel brand=Theme.transparent(new BorderLayout(12,0));
        brand.add(Theme.logo(42),BorderLayout.WEST);
        JPanel brandWords=Theme.transparent(new GridLayout(2,1));
        brandWords.add(Theme.label("Campus Connect",16,Theme.INK,true));
        brandWords.add(Theme.label("Campus communication portal",11,Theme.MUTED,false));
        brand.add(brandWords,BorderLayout.CENTER);
        expandedOnly.add(brandWords);
        brand.setAlignmentX(0);
        brand.setMaximumSize(new Dimension(Integer.MAX_VALUE,46));
        sidebar.add(brand);
        sidebar.add(Box.createVerticalStrut(22));
        section("MAIN");
        home=nav("grid","Dashboard",()->showPage("dashboard"));
        chats=nav("chatDots","Chats",()->showPage("chat"));
        emails=nav("mail","Email",()->showPage("mail"));
        if(admin!=null) {
            section("ADMINISTRATION");
            manage=nav("monitor","Network computers",()->showPage("admin"));
            manage.setToolTipText("Network computers: approve or block");
        }
        else manage=null;
        section("SETTINGS");
        nav("music","Ringtones & sounds",()->calls.ringtoneSettings());
        nav("logout","Sign out",this::leave);
        sidebar.add(Box.createVerticalGlue());
        statusCard=new Theme.RoundPanel(new BorderLayout(10,0),Theme.SURFACE,16,Theme.LINE);
        statusCard.setBorder(new EmptyBorder(12,12,12,12));
        statusCard.add(Theme.logo(34),BorderLayout.WEST);
        JPanel statusWords=Theme.transparent(new GridLayout(2,1));
        statusWords.add(Theme.label("Campus Connect",13,Theme.INK,true));
        status.setIcon(dot(Theme.GREEN));
        status.setIconTextGap(6);
        statusWords.add(status);
        statusCard.add(statusWords,BorderLayout.CENTER);
        statusCard.setAlignmentX(0);
        statusCard.setMaximumSize(new Dimension(Integer.MAX_VALUE,64));
        sidebar.add(statusCard);
        sidebar.setPreferredSize(new Dimension(256,600));
        root.add(sidebar,BorderLayout.WEST);

        JPanel main=Theme.panel(new BorderLayout(),Theme.BG);
        JPanel top=Theme.panel(new BorderLayout(16,0),Theme.WHITE);
        top.setBorder(new CompoundBorder(new MatteBorder(0,0,1,0,Theme.LINE),new EmptyBorder(12,20,12,22)));
        JPanel left=Theme.transparent(new FlowLayout(FlowLayout.LEFT,14,0));
        JButton menu=Theme.iconButton("menu","Show or hide the menu");
        menu.addActionListener(e->toggleSidebar());
        left.add(menu);
        crumbs.setFont(Theme.font(14,true));
        left.add(crumbs);
        top.add(left,BorderLayout.CENTER);
        JPanel right=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,10,0));
        JButton bellButton=Theme.iconButton("bell","Notifications");
        bellButton.addActionListener(e->notifications(bellButton));
        bell=new JPanel(new BorderLayout()) {
            @Override protected void paintChildren(Graphics g) {
                super.paintChildren(g);
                Theme.paintBadge((Graphics2D)g,unreadChats+unreadMail+requests,getWidth()-9,9,Theme.RED);
            }
        };
        bell.setOpaque(false);
        bell.setBorder(new EmptyBorder(4,0,0,6));
        bell.add(bellButton);
        right.add(bell);
        JButton sounds=Theme.iconButton("volume","Ringtones & sounds");
        sounds.addActionListener(e->calls.ringtoneSettings());
        right.add(sounds);
        JPanel sep=Theme.panel(null,Theme.LINE);
        sep.setPreferredSize(new Dimension(1,30));
        right.add(sep);
        right.add(account());
        top.add(right,BorderLayout.EAST);
        main.add(top,BorderLayout.NORTH);

        dashboard=new DashboardPanel(this);
        chat=new ChatPanel(this);
        mail=new EmailPanel(this);
        content.add(dashboard,"dashboard");
        content.add(chat,"chat");
        content.add(mail,"mail");
        if(admin!=null)content.add(admin,"admin");
        main.add(content,BorderLayout.CENTER);
        root.add(main,BorderLayout.CENTER);
        setContentPane(root);

        debounce=new javax.swing.Timer(100,e->refresh());
        debounce.setRepeats(false);
        periodic=new javax.swing.Timer(2500,e->refresh());
        periodic.start();
        client.events(()->SwingUtilities.invokeLater(()-> {
            if(!leaving)debounce.restart();
        }),()->SwingUtilities.invokeLater(this::disconnected));
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                leave();
            }
        });
        addWindowFocusListener(new WindowAdapter() {
            public void windowGainedFocus(WindowEvent e) {
                refresh();
            }
        });
        showPage("dashboard");
    }

    private void section(String name) {
        JLabel l=Theme.label(name,11,Theme.FAINT,true);
        l.setBorder(new EmptyBorder(14,12,8,0));
        l.setAlignmentX(0);
        sidebar.add(l);
        expandedOnly.add(l);
    }
    private NavItem nav(String icon,String text,Runnable action) {
        NavItem n=new NavItem(icon,text,action);
        n.setAlignmentX(0);
        sidebar.add(n);
        sidebar.add(Box.createVerticalStrut(4));
        items.add(n);
        return n;
    }
    private void toggleSidebar() {
        collapsed=!collapsed;
        for(JComponent c:expandedOnly)c.setVisible(!collapsed);
        statusCard.setVisible(!collapsed);
        for(NavItem n:items)n.setToolTipText(collapsed?n.text:null);
        sidebar.setBorder(new CompoundBorder(new MatteBorder(0,0,0,1,Theme.LINE),new EmptyBorder(18,collapsed?12:14,16,collapsed?12:14)));
        sidebar.setPreferredSize(new Dimension(collapsed?78:256,600));
        sidebar.revalidate();
        sidebar.repaint();
    }
    private JComponent account() {
        JPanel a=new JPanel(new BorderLayout(10,0)) {
            boolean over;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) {
                        over=true;
                        repaint();
                    }
                    @Override public void mouseExited(MouseEvent e) {
                        over=false;
                        repaint();
                    }
                    @Override public void mousePressed(MouseEvent e) {
                        accountMenu((JComponent)e.getComponent());
                    }
                });
            }
            @Override protected void paintComponent(Graphics raw) {
                if(!over)return;
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.HOVER);
                g.fillRoundRect(0,0,getWidth(),getHeight(),12,12);
                g.dispose();
            }
        };
        a.setOpaque(false);
        a.setBorder(new EmptyBorder(3,6,3,8));
        a.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        a.add(Theme.avatar(user.name(),38),BorderLayout.WEST);
        JPanel words=Theme.transparent(new GridLayout(2,1));
        words.add(Theme.label(user.name(),13,Theme.INK,true));
        words.add(Theme.label(user.role(),12,Theme.RED,true));
        a.add(words,BorderLayout.CENTER);
        JLabel chevron=new JLabel(Icons.of("chevronDown",16,Theme.MUTED));
        a.add(chevron,BorderLayout.EAST);
        return a;
    }
    private void accountMenu(JComponent anchor) {
        JPopupMenu m=new JPopupMenu();
        JMenuItem who=new JMenuItem("@"+user.username()+"  ·  "+user.role(),Icons.of("user",16,Theme.MUTED));
        who.setEnabled(false);
        m.add(who);
        m.addSeparator();
        JMenuItem tones=new JMenuItem("Ringtones & sounds",Icons.of("music",16,Theme.TEXT));
        tones.addActionListener(e->calls.ringtoneSettings());
        m.add(tones);
        JMenuItem out=new JMenuItem("Sign out",Icons.of("logout",16,Theme.RED));
        out.setForeground(Theme.RED);
        out.addActionListener(e->leave());
        m.add(out);
        m.show(anchor,anchor.getWidth()-m.getPreferredSize().width,anchor.getHeight()+6);
    }
    private void notifications(JComponent anchor) {
        JPopupMenu m=new JPopupMenu();
        JMenuItem head=new JMenuItem("Notifications");
        head.setFont(Theme.font(13,true));
        head.setEnabled(false);
        m.add(head);
        m.addSeparator();
        if(unreadChats>0) {
            JMenuItem i=new JMenuItem(unreadChats+" unread message"+(unreadChats==1?"":"s"),Icons.of("chatDots",16,Theme.RED));
            i.addActionListener(e->showPage("chat"));
            m.add(i);
        }
        if(unreadMail>0) {
            JMenuItem i=new JMenuItem(unreadMail+" unread email"+(unreadMail==1?"":"s"),Icons.of("mail",16,Theme.BLUE));
            i.addActionListener(e->showPage("mail"));
            m.add(i);
        }
        if(requests>0&&admin!=null) {
            JMenuItem i=new JMenuItem(requests+" computer"+(requests==1?"":"s")+" waiting for approval",Icons.of("monitor",16,Theme.AMBER));
            i.addActionListener(e->showPage("admin"));
            m.add(i);
        }
        if(unreadChats+unreadMail+(admin!=null?requests:0)==0) {
            JMenuItem none=new JMenuItem("You are all caught up",Icons.of("checkCircle",16,Theme.GREEN));
            none.setEnabled(false);
            m.add(none);
        }
        m.show(anchor,anchor.getWidth()-Math.max(260,m.getPreferredSize().width),anchor.getHeight()+6);
    }
    private static Icon dot(Color c) {
        return new Icon() {
            public int getIconWidth() { return 8; }
            public int getIconHeight() { return 8; }
            public void paintIcon(Component comp,Graphics raw,int x,int y) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(c);
                g.fillOval(x,y,8,8);
                g.dispose();
            }
        };
    }
    private void setStatus(String text,Color c) {
        status.setText(text);
        status.setForeground(c);
        status.setIcon(dot(c));
    }

    void showPage(String p) {
        page=p;
        cards.show(content,p);
        String name=switch(p) {
            case "chat" -> "Chats";
            case "mail" -> "Internal email";
            case "admin" -> "Network computers";
            default -> "Dashboard";
        };
        crumbs.setText("<html><font color='#6b7280'>"+(p.equals("admin")?"Administration":"Home")+"</font>&nbsp;&nbsp;<font color='#d1d5db'>/</font>&nbsp;&nbsp;<font color='#dc2626'>"+name+"</font></html>");
        if(admin!=null)admin.setActive(p.equals("admin"));
        home.setActive(p.equals("dashboard"));
        chats.setActive(p.equals("chat"));
        emails.setActive(p.equals("mail"));
        if(manage!=null)manage.setActive(p.equals("admin"));
        refresh();
    }
    boolean readingChats() {
        return page.equals("chat")&&isFocused()&&(getExtendedState()&ICONIFIED)==0;
    }
    interface Work<T> {
        T run()throws Exception;
    }
    interface Done<T> {
        void accept(T value);
    }
    <T> void job(Work<T> work,Done<T> done) {
        if(leaving)return;
        queue.submit(()-> {
            try {
                T data=work.run();
                SwingUtilities.invokeLater(()-> {
                    if(!leaving)done.accept(data);
                });
            }
            catch(Exception e) {
                SwingUtilities.invokeLater(()-> {
                    if(!leaving) {
                        if(!client.connected())disconnected();
                        else Theme.error(this,e);
                    }
                });
            }
        });
    }
    private record Snapshot(List<String[]> people,List<String[]> groups,List<String[]> inbox,List<String[]> sent,List<String[]> devices,List<String[]> history,ChatPanel.Target target,List<String[]> arrived) {
    }
    void refresh() {
        if(leaving)return;
        if(refreshing) {
            again=true;
            return;
        }
        refreshing=true;
        ChatPanel.Target target=chat.target();
        boolean needSent=page.equals("mail")||page.equals("dashboard");
        boolean needDevices=admin!=null&&page.equals("dashboard");
        long knownThrough=chat.knownThrough();
        queue.submit(()-> {
            try {
                var pending=client.request("PENDING");
                if(!pending.isEmpty()) {
                    List<String[]> ids=new ArrayList<>();
                    for(String[] row:pending)ids.add(new String[] {row[0]});
                    client.requestRows("DELIVERED",ids);
                }
                var people=client.request("CONTACTS");
                var groups=client.request("GROUPS");
                var inbox=client.request("INBOX");
                var sent=needSent?client.request("SENT"):null;
                List<String[]> devices=null;
                if(needDevices) {
                    try {
                        devices=client.request("DEVICES");
                    }
                    catch(Exception e) {
                        if(!client.connected())throw e;
                    }
                }
                List<String[]> hist=null;
                if(target!=null) {
                    boolean exists=(target.group()?groups:people).stream().anyMatch(r->r[0].equals(target.id()));
                    if(exists)hist=client.request("HISTORY",target.kind(),target.id(),Long.toString(Long.MAX_VALUE),Long.toString(knownThrough));
                }
                Snapshot s=new Snapshot(people,groups,inbox,sent,devices,hist,target,pending);
                SwingUtilities.invokeLater(()-> {
                    if(leaving)return;
                    setStatus("CONNECTED TO LAN",Theme.GREEN);
                    chat.updateLists(s.people,s.groups);
                    mail.update(s.people,s.inbox,s.sent);
                    dashboard.update(s.people,s.groups,s.inbox,s.sent,s.devices);
                    int unread=0;
                    for(String[] r:s.people)unread+=Integer.parseInt(r[4]);
                    for(String[] r:s.groups)unread+=Integer.parseInt(r[4]);
                    unreadChats=unread;
                    chats.setBadge(unread);
                    unreadMail=(int)s.inbox.stream().filter(r->r[4].equals("0")).count();
                    emails.setBadge(unreadMail);
                    if(s.devices!=null)adminRequests((int)s.devices.stream().filter(r->r[3].equals("PENDING")).count());
                    bell.repaint();
                    if(s.history!=null&&Objects.equals(chat.target(),s.target)) {
                        chat.updateHistory(s.history);
                        if(readingChats())chat.ackVisible();
                    }
                    if(!s.arrived.isEmpty())arrived(s.arrived);
                    refreshing=false;
                    if(again) {
                        again=false;
                        debounce.restart();
                    }
                });
            }
            catch(Exception e) {
                SwingUtilities.invokeLater(()-> {
                    refreshing=false;
                    if(leaving)return;
                    if(!client.connected())disconnected();
                    else setStatus("REQUEST FAILED · RETRYING",Theme.RED);
                });
            }
        });
    }
    private void arrived(List<String[]> rows) {
        if(Notifier.soundOn(user.username()))Notifier.chime();
        String[] last=rows.get(rows.size()-1);
        boolean group=!last[5].isEmpty();
        ChatPanel.Target t=new ChatPanel.Target(group,group?last[5]:last[1],group?last[6]:last[2]);
        ChatPanel.Target open=chat.target();
        boolean viewing=readingChats()&&open!=null&&open.group()==t.group()&&open.id().equals(t.id());
        if(viewing)return;
        String text=last[3].isBlank()?"[Photo] "+last[4]:last[3];
        String heading=rows.size()==1?(group?last[2]+" in "+last[6]:last[2]):rows.size()+" new messages";
        Toast.show(heading,(rows.size()>1||group?last[2]+": ":"")+text,()->openChat(t));
        attention();
    }
    private void notice(Packet p) {
        if(leaving||admin==null)return;
        String[] a=p.fields();
        if(a.length>=3&&a[0].equals("ACCESS_REQUEST")) {
            if(Notifier.soundOn(user.username()))Notifier.chime();
            Toast.show("Computer requests access",(a[2].isEmpty()?"":a[2]+"  ")+"("+a[1]+")",()-> {
                restore();
                showPage("admin");
            });
            attention();
            if(requests==0)adminRequests(1);
        }
        if(page.equals("admin"))admin.load();
        else if(page.equals("dashboard"))refresh();
    }
    void adminRequests(int n) {
        requests=n;
        if(manage!=null)manage.setBadge(n);
        if(bell!=null)bell.repaint();
    }
    void openChat(ChatPanel.Target t) {
        restore();
        showPage("chat");
        chat.open(t);
    }
    void openEmail(String id) {
        showPage("mail");
        mail.openId(id);
    }
    private void restore() {
        if((getExtendedState()&ICONIFIED)!=0)setExtendedState(getExtendedState()&~ICONIFIED);
        setVisible(true);
        toFront();
        requestFocus();
    }
    private void attention() {
        if(isFocused())return;
        try {
            if(Taskbar.isTaskbarSupported()&&Taskbar.getTaskbar().isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW))Taskbar.getTaskbar().requestWindowUserAttention(this);
        }
        catch(Exception ignored) {
        }
    }
    void leave() {
        if(leaving)return;
        leaving=true;
        Toast.close();
        if(admin!=null)admin.setActive(false);
        periodic.stop();
        debounce.stop();
        calls.close();
        client.close();
        queue.shutdownNow();
        dispose();
        new LoginFrame().setVisible(true);
    }
    private void disconnected() {
        if(leaving)return;
        String denied=client.deniedMessage();
        if(denied!=null)Dialogs.warning(this,"Access ended",denied);
        else Dialogs.message(this,"Connection lost","Connection to the campus server was lost.\nYour saved messages remain on the server. Sign in again when the server returns.",Dialogs.Kind.INFO);
        leave();
    }

    private final class NavItem extends JComponent {
        final String icon,text;
        private int badge;
        private boolean active,over;
        NavItem(String icon,String text,Runnable action) {
            this.icon=icon;
            this.text=text;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(Theme.font(14,true));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) {
                    over=true;
                    repaint();
                }
                @Override public void mouseExited(MouseEvent e) {
                    over=false;
                    repaint();
                }
                @Override public void mouseReleased(MouseEvent e) {
                    if(contains(e.getPoint())&&SwingUtilities.isLeftMouseButton(e))action.run();
                }
            });
        }
        void setActive(boolean a) {
            active=a;
            repaint();
        }
        void setBadge(int n) {
            if(n!=badge) {
                badge=n;
                repaint();
            }
        }
        @Override public Dimension getPreferredSize() { return new Dimension(collapsed?52:226,44); }
        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,44); }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight();
            if(active||over) {
                g.setColor(active?Theme.RED_SOFT:Theme.HOVER);
                g.fillRoundRect(0,0,w,h,12,12);
            }
            if(active) {
                g.setColor(Theme.RED);
                g.fillRoundRect(0,10,3,h-20,3,3);
            }
            Color c=active?Theme.RED:over?Theme.INK:Theme.TEXT;
            double cx=collapsed?w/2.0:24;
            Icons.paint(g,icon,active?Theme.RED:over?Theme.INK:Theme.MUTED,cx,h/2.0,20);
            if(!collapsed) {
                g.setFont(Theme.fit(getFont(),text));
                g.setColor(c);
                FontMetrics m=g.getFontMetrics();
                g.drawString(text,46,(h+m.getAscent()-m.getDescent())/2);
                if(badge>0)Theme.paintBadge(g,badge,w-22,h/2,Theme.RED);
            }
            else if(badge>0)Theme.paintBadge(g,badge,(int)cx+12,12,Theme.RED);
            g.dispose();
        }
    }
}
