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
    final ChatPanel chat;
    final EmailPanel mail;
    final CallWindow calls;
    final AdminPanel admin;
    private final CardLayout cards=new CardLayout();
    private final PageHolder content=new PageHolder(cards);
    private final Rail rail=new Rail();
    private final RailButton chats,emails,manage;
    private int unreadChats,unreadMail,requests;
    private RailButton bell;
    private final ExecutorService queue=Executors.newSingleThreadExecutor(r-> {
        Thread t=new Thread(r,"campus-ui-network");
        t.setDaemon(true);
        return t;
    });
    private final javax.swing.Timer periodic,debounce;
    private boolean refreshing,again,leaving;
    private int ticks;
    private String page="chat";
    private Color linkColor=Theme.GREEN;
    private String linkText="Connected to the campus network";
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
        setMinimumSize(new Dimension(980,640));
        Rectangle screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1380,screen.width-24),Math.min(840,screen.height-24));
        setLocationRelativeTo(null);
        JPanel root=Theme.panel(new BorderLayout(),Theme.WHITE);

        // WhatsApp-style navigation bar: a slim column of icons, chats and email at the top.
        JComponent logo=new JComponent() {
            {
                setPreferredSize(new Dimension(68,58));
                setMaximumSize(new Dimension(68,58));
                setAlignmentX(.5f);
                setToolTipText("Campus Connect");
            }
            @Override protected void paintComponent(Graphics raw) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                Theme.paintLogo(g,(getWidth()-36)/2.0,8,36);
                g.setColor(Color.WHITE);
                g.fillOval(getWidth()/2+11,37,11,11);
                g.setColor(linkColor);
                g.fillOval(getWidth()/2+13,39,7,7);
                g.dispose();
            }
            @Override public String getToolTipText(MouseEvent e) {
                return "Campus Connect  ·  "+linkText;
            }
        };
        rail.add(logo);
        rail.add(Box.createVerticalStrut(8));
        chats=rail.button("chatDots","Chats",()->showPage("chat"));
        emails=rail.button("mail","Email",()->showPage("mail"));
        if(admin!=null)manage=rail.button("monitor","Network computers: approve or block",()->showPage("admin"));
        else manage=null;
        rail.bottom();
        bell=rail.button("bell","Notifications",null);
        bell.action=()->notifications(bell);
        bell.selectable=false;
        RailButton tones=rail.button("music","Ringtones & sounds",()->calls.ringtoneSettings());
        tones.selectable=false;
        rail.add(Box.createVerticalStrut(6));
        JComponent me=new JComponent() {
            boolean over;
            {
                setPreferredSize(new Dimension(68,56));
                setMaximumSize(new Dimension(68,56));
                setAlignmentX(.5f);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setToolTipText(user.name()+"  ·  "+user.role());
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { over=true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { over=false; repaint(); }
                    @Override public void mousePressed(MouseEvent e) { accountMenu((JComponent)e.getComponent()); }
                });
            }
            @Override protected void paintComponent(Graphics raw) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                int x=(getWidth()-38)/2,y=8;
                if(over) {
                    g.setColor(Theme.RED_LINE);
                    g.fillOval(x-3,y-3,44,44);
                }
                g.dispose();
                Theme.paintAvatar((Graphics2D)raw,user.name(),x,y,38);
            }
        };
        rail.add(me);
        root.add(rail,BorderLayout.WEST);

        chat=new ChatPanel(this);
        mail=new EmailPanel(this);
        content.add(chat,"chat");
        content.add(mail,"mail");
        if(admin!=null)content.add(admin,"admin");
        root.add(content,BorderLayout.CENTER);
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
        showPage("chat");
    }

    private void accountMenu(JComponent anchor) {
        JPopupMenu m=new JPopupMenu();
        JMenuItem who=new JMenuItem(user.name()+"  (@"+user.username()+")  ·  "+user.role(),Icons.of("user",16,Theme.MUTED));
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
        m.show(anchor,anchor.getWidth()-6,anchor.getHeight()-m.getPreferredSize().height);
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
        m.show(anchor,anchor.getWidth()-6,Math.max(0,anchor.getHeight()-m.getPreferredSize().height));
    }
    private void setStatus(String text,Color c) {
        linkText=text;
        if(!c.equals(linkColor)) {
            linkColor=c;
            rail.repaint();
        }
    }

    void showPage(String p) {
        boolean changed=!p.equals(page);
        page=p;
        cards.show(content,p);
        if(changed)content.reveal();
        if(admin!=null)admin.setActive(p.equals("admin"));
        rail.select(p.equals("chat")?chats:p.equals("mail")?emails:manage);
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
        boolean needSent=page.equals("mail");
        boolean needDevices=admin!=null&&!page.equals("admin")&&ticks++%4==0;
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
                    setStatus("Connected to the campus network",Theme.GREEN);
                    chat.updateLists(s.people,s.groups);
                    mail.update(s.people,s.inbox,s.sent);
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
                    else setStatus("A request failed: retrying",Theme.RED);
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
        else refresh();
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
        if(denied!=null)Dialogs.warning(this,"DELETED".equals(client.deniedStatus())?"Account deleted":"Access ended",denied);
        else Dialogs.message(this,"Connection lost","Connection to the campus server was lost.\nYour saved messages remain on the server. Sign in again when the server returns.",Dialogs.Kind.INFO);
        leave();
    }

    /** The narrow navigation bar on the left. A soft red pill glides to the selected icon. */
    private final class Rail extends JPanel {
        private final Motion.Tween y=new Motion.Tween(this,320,-1);
        private RailButton selected;
        private int bottomFrom=Integer.MAX_VALUE;
        Rail() {
            setLayout(null);
            setBackground(new Color(240,242,245));
            setBorder(new CompoundBorder(new MatteBorder(0,0,0,1,Theme.LINE),new EmptyBorder(6,0,8,0)));
            setPreferredSize(new Dimension(69,600));
        }
        /** Everything added after this sits at the bottom of the bar. */
        void bottom() {
            bottomFrom=getComponentCount();
        }
        @Override public void doLayout() {
            Insets in=getInsets();
            int w=getWidth()-in.left-in.right,y=in.top;
            Component[] all=getComponents();
            for(int i=0;i<Math.min(bottomFrom,all.length);i++) {
                int h=all[i].getPreferredSize().height;
                all[i].setBounds(in.left,y,w,h);
                y+=h;
            }
            y=getHeight()-in.bottom;
            for(int i=all.length-1;i>=bottomFrom;i--) {
                int h=all[i].getPreferredSize().height;
                y-=h;
                all[i].setBounds(in.left,y,w,h);
            }
        }
        RailButton button(String icon,String tip,Runnable action) {
            RailButton b=new RailButton(icon,tip,action);
            add(b);
            add(Box.createVerticalStrut(4));
            return b;
        }
        void select(RailButton b) {
            if(b==null)return;
            boolean first=selected==null;
            selected=b;
            for(Component c:getComponents())if(c instanceof RailButton r)r.repaint();
            SwingUtilities.invokeLater(()-> {
                if(selected!=b)return;
                if(first||y.target()<0)y.set(b.getY());
                else y.to(b.getY());
                repaint();
            });
        }
        @Override protected void paintComponent(Graphics raw) {
            super.paintComponent(raw);
            if(selected==null)return;
            if(Math.abs(y.target()-selected.getY())>0.5)y.to(selected.getY());
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            float top=y.value();
            int x=(getWidth()-48)/2;
            g.setColor(new Color(254,226,226));
            g.fillRoundRect(x,Math.round(top)+2,48,44,16,16);
            g.setColor(Theme.RED);
            g.fillRoundRect(0,Math.round(top)+12,4,24,4,4);
            g.dispose();
        }
    }

    /** One icon of the navigation bar, with a badge that pops when its number changes. */
    private final class RailButton extends JComponent {
        final String icon;
        Runnable action;
        boolean selectable=true;
        private int badge;
        private final Motion.Tween hover=new Motion.Tween(this,180,0),pop=new Motion.Tween(this,420,1).back();
        RailButton(String icon,String tip,Runnable action) {
            this.icon=icon;
            this.action=action;
            setToolTipText(tip);
            setAlignmentX(.5f);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover.to(1); }
                @Override public void mouseExited(MouseEvent e) { hover.to(0); }
                @Override public void mouseReleased(MouseEvent e) {
                    if(contains(e.getPoint())&&SwingUtilities.isLeftMouseButton(e)&&RailButton.this.action!=null)RailButton.this.action.run();
                }
            });
        }
        void setBadge(int n) {
            if(n==badge)return;
            boolean grew=n>badge;
            badge=n;
            if(grew) {
                pop.set(0.3f);
                pop.to(1);
            }
            repaint();
        }
        @Override public Dimension getPreferredSize() { return new Dimension(68,48); }
        @Override public Dimension getMaximumSize() { return new Dimension(68,48); }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on=selectable&&rail.selected==this;
            float h=hover.value();
            int x=(getWidth()-48)/2;
            if(!on&&h>0.01) {
                g.setColor(new Color(0,0,0,Math.round(14*h)));
                g.fillRoundRect(x,2,48,44,16,16);
            }
            double cy=getHeight()/2.0-h*1.5;
            Icons.paint(g,icon,on?Theme.RED:Motion.mix(new Color(84,101,111),Theme.INK,h),getWidth()/2.0,cy,23+h);
            if(badge>0) {
                float p=Math.max(0.01f,pop.value());
                Graphics2D b=(Graphics2D)g.create();
                b.translate(getWidth()/2.0+13,13);
                b.scale(p,p);
                Theme.paintBadge(b,badge,0,0,Theme.RED);
                b.dispose();
            }
            g.dispose();
        }
    }

    /** The page area: a page glides in when it is chosen. */
    private static final class PageHolder extends JPanel {
        private long shown;
        PageHolder(CardLayout layout) {
            super(layout);
            setBackground(Theme.WHITE);
        }
        void reveal() {
            shown=Motion.now();
            Motion.play(this,300);
        }
        @Override protected void paintChildren(Graphics g) {
            float p=Motion.outCubic(Motion.progress(shown,Motion.now(),0,260));
            if(shown==0||p>=1) {
                super.paintChildren(g);
                return;
            }
            Graphics2D c=(Graphics2D)g.create();
            c.translate(0,Math.round((1-p)*14));
            Motion.fade(c,0.25f+0.75f*p);
            super.paintChildren(c);
            c.dispose();
        }
    }
}
