package campus.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.time.*;
import java.time.format.TextStyle;
import java.util.*;
import java.util.List;

public class DashboardPanel extends JPanel {
    private final MainFrame app;
    private final Theme.Segmented period=new Theme.Segmented("Last 7 days","Last 30 days");
    private final Kpi unread=new Kpi(),online=new Kpi(),email=new Kpi(),fourth=new Kpi();
    private final AreaChart mailChart=new AreaChart(),peopleChart=new AreaChart();
    private final BarChart roleChart=new BarChart();
    private final Theme.Segmented mailTabs=new Theme.Segmented("Both","Received","Sent"),peopleTabs=new Theme.Segmented("Activity","Roles");
    private final JLabel mailPill=Theme.pill("7 days",Theme.RED,Theme.RED_SOFT),peoplePill=Theme.pill("7 days",Theme.GREEN,Theme.GREEN_SOFT);
    private final JLabel mailTotals=Theme.label(" ",12,Theme.MUTED,false),peopleTotals=Theme.label(" ",12,Theme.MUTED,false);
    private final JPanel conversations=Theme.transparent(null),emails=Theme.transparent(null);
    private final CardLayout peopleCards=new CardLayout();
    private final JPanel peopleHolder=Theme.transparent(peopleCards);
    private final JLabel greeting=Theme.label(" ",13,Theme.MUTED,false);
    private List<String[]> people=List.of(),groups=List.of(),inbox=List.of(),sent=List.of(),devices=null;
    private String signature="";

    public DashboardPanel(MainFrame app) {
        super(new BorderLayout());
        this.app=app;
        setBackground(Theme.BG);
        Theme.Page page=new Theme.Page(null);
        page.setLayout(new BoxLayout(page,BoxLayout.Y_AXIS));
        page.setBorder(new EmptyBorder(24,28,28,28));

        JPanel head=Theme.transparent(new BorderLayout(16,0));
        JPanel title=Theme.transparent(new BorderLayout(14,0));
        title.add(Theme.iconTile("grid",Theme.RED,Theme.RED_SOFT,46),BorderLayout.WEST);
        JPanel words=Theme.transparent(new GridLayout(2,1,0,1));
        words.add(Theme.heading("Campus Dashboard",22));
        words.add(greeting);
        title.add(words,BorderLayout.CENTER);
        head.add(title,BorderLayout.CENTER);
        JPanel tools=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,10,4));
        tools.add(period);
        JButton refresh=Theme.button("Refresh","refresh",Theme.Style.PRIMARY);
        refresh.addActionListener(e->app.refresh());
        tools.add(refresh);
        head.add(tools,BorderLayout.EAST);
        page.add(row(head,22));

        JPanel kpis=Theme.transparent(new GridLayout(1,4,16,0));
        kpis.add(unread.card("chatDots",Theme.RED,Theme.RED_SOFT,"Unread messages",()->app.showPage("chat")));
        kpis.add(online.card("users",Theme.GREEN,Theme.GREEN_SOFT,"People online",()->app.showPage("chat")));
        kpis.add(email.card("mail",Theme.BLUE,Theme.BLUE_SOFT,"Email inbox",()->app.showPage("mail")));
        if(app.admin!=null)kpis.add(fourth.card("monitor",Theme.AMBER,Theme.AMBER_SOFT,"Network computers",()->app.showPage("admin")));
        else kpis.add(fourth.card("group",Theme.VIOLET,Theme.VIOLET_SOFT,"My groups",()->app.showPage("chat")));
        page.add(row(kpis,22));

        JPanel charts=Theme.transparent(new GridLayout(1,2,18,0));
        mailChart.setPreferredSize(new Dimension(300,230));
        charts.add(chartCard("Email activity",mailPill,"Emails received and sent per day",mailTabs,mailChart,mailTotals));
        peopleChart.setPreferredSize(new Dimension(300,230));
        peopleHolder.add(peopleChart,"activity");
        peopleHolder.add(roleChart,"roles");
        charts.add(chartCard("People activity",peoplePill,"People by the day they were last active",peopleTabs,peopleHolder,peopleTotals));
        page.add(row(charts,22));

        JPanel recent=Theme.transparent(new GridLayout(1,2,18,0));
        recent.add(listCard("Recent conversations","People and groups, unread first",conversations,"Open chats",()->app.showPage("chat")));
        recent.add(listCard("Latest emails","Your internal inbox",emails,"Open email",()->app.showPage("mail")));
        page.add(row(recent,0));
        page.add(Box.createVerticalGlue());
        add(page.scroller());

        period.onChange(i->redraw(true));
        mailTabs.onChange(i->redraw(true));
        peopleTabs.onChange(i->peopleCards.show(peopleHolder,i==0?"activity":"roles"));
        greet();
    }

    private static JComponent row(JComponent c,int gap) {
        JPanel r=new JPanel(new BorderLayout()) {
            @Override public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);
            }
        };
        r.setOpaque(false);
        r.setBorder(new EmptyBorder(0,0,gap,0));
        r.add(c);
        r.setAlignmentX(0);
        return r;
    }

    private void greet() {
        int h=LocalTime.now().getHour();
        String first=app.user.name().trim().split("\\s+")[0];
        greeting.setText((h<12?"Good morning":h<18?"Good afternoon":"Good evening")+", "+first+". Here is what is happening on your campus network.");
    }

    void update(List<String[]> p,List<String[]> gr,List<String[]> in,List<String[]> s,List<String[]> dev) {
        people=p;
        groups=gr;
        inbox=in;
        if(s!=null)sent=s;
        if(dev!=null)devices=dev;
        redraw(false);
    }

    private void redraw(boolean force) {
        StringBuilder sig=new StringBuilder();
        for(List<String[]> rows:Arrays.asList(people,groups,inbox,sent,devices==null?List.<String[]>of():devices))
            for(String[] r:rows)sig.append(String.join("|",r)).append(';');
        sig.append(LocalDate.now());
        if(!force&&sig.toString().equals(signature))return;
        signature=sig.toString();
        greet();
        int days=period.selected()==0?7:30;
        String span=days+" days";
        mailPill.setText(span);
        peoplePill.setText(span);

        int unreadChats=0,unreadConversations=0;
        for(String[] r:people) {
            int n=num(r[4]);
            unreadChats+=n;
            if(n>0)unreadConversations++;
        }
        int unreadGroups=0;
        for(String[] r:groups) {
            int n=num(r[4]);
            unreadChats+=n;
            unreadGroups+=n;
            if(n>0)unreadConversations++;
        }
        unread.set(Integer.toString(unreadChats),unreadChats==0?"All caught up":"in "+unreadConversations+" conversation"+(unreadConversations==1?"":"s"),
                people.size()+" contacts · "+groups.size()+" groups",unreadChats==0?Theme.GREEN:Theme.RED);
        long on=people.stream().filter(r->r.length>6&&r[6].equals("1")).count();
        long students=people.stream().filter(r->r[2].equalsIgnoreCase("Student")).count();
        long lecturers=people.stream().filter(r->r[2].equalsIgnoreCase("Lecturer")).count();
        online.set(Long.toString(on),"of "+people.size()+" people",students+" students · "+lecturers+" lecturers",Theme.GREEN);
        long unreadMail=inbox.stream().filter(r->r[4].equals("0")).count();
        email.set(Integer.toString(inbox.size()),unreadMail==0?"No unread email":unreadMail+" unread",sent.size()+" sent by you",unreadMail==0?Theme.GREEN:Theme.BLUE);
        if(app.admin!=null) {
            if(devices==null)fourth.set("…","Loading computers",(" "),Theme.MUTED);
            else {
                long approved=devices.stream().filter(r->r[3].equals("APPROVED")).count();
                long waiting=devices.stream().filter(r->r[3].equals("PENDING")).count();
                long running=devices.stream().filter(r->r[6].equals("1")&&!r[3].equals("SERVER")).count();
                fourth.set(Long.toString(approved),waiting==0?"approved computers":waiting+" waiting for approval",running+" online now",waiting==0?Theme.GREEN:Theme.AMBER);
            }
        }
        else fourth.set(Integer.toString(groups.size()),unreadGroups==0?"Nothing unread":unreadGroups+" unread in groups","Group conversations",unreadGroups==0?Theme.GREEN:Theme.VIOLET);

        LocalDate today=LocalDate.now(),first=today.minusDays(days-1);
        String[] labels=new String[days];
        for(int i=0;i<days;i++) {
            LocalDate d=first.plusDays(i);
            labels[i]=days<=7?d.getDayOfWeek().getDisplayName(TextStyle.SHORT,Locale.ENGLISH):d.getDayOfMonth()+" "+d.getMonth().getDisplayName(TextStyle.SHORT,Locale.ENGLISH);
        }
        double[] received=perDay(inbox,3,first,days),sentDays=perDay(sent,3,first,days);
        List<AreaChart.Series> mail=new ArrayList<>();
        int tab=mailTabs.selected();
        if(tab!=1)mail.add(new AreaChart.Series("Sent",sentDays,Theme.FAINT,true,false));
        if(tab!=2)mail.add(new AreaChart.Series("Received",received,Theme.RED,false,true));
        if(tab==2) {
            mail.clear();
            mail.add(new AreaChart.Series("Sent",sentDays,Theme.RED,false,true));
        }
        mailChart.set(labels,mail);
        mailTotals.setText(legend(new String[] {"Received","Sent"},new Color[] {Theme.RED,Theme.FAINT},new int[] {(int)sum(received),(int)sum(sentDays)}));

        double[] active=new double[days];
        for(String[] r:people) {
            LocalDate d=r.length>6&&r[6].equals("1")?today:parseDay(r[5]);
            if(d==null)continue;
            int i=(int)(d.toEpochDay()-first.toEpochDay());
            if(i>=0&&i<days)active[i]++;
        }
        peopleChart.set(labels,List.of(new AreaChart.Series("Active",active,Theme.GREEN,false,true)));
        long admins=people.stream().filter(r->r[2].equalsIgnoreCase("Admin")).count();
        roleChart.set(new String[] {"Students","Lecturers","Administrators","Online now"},new double[] {students,lecturers,admins,on},
                new Color[] {Theme.RED,Theme.BLUE,Theme.VIOLET,Theme.GREEN});
        peopleTotals.setText(legend(new String[] {"Active in period","Online now"},new Color[] {Theme.GREEN,Theme.BLUE},new int[] {(int)sum(active),(int)on}));

        fillConversations();
        fillEmails();
        revalidate();
        repaint();
    }

    private static String legend(String[] names,Color[] colors,int[] values) {
        StringBuilder s=new StringBuilder("<html>");
        for(int i=0;i<names.length;i++) {
            String hex=String.format("#%02x%02x%02x",colors[i].getRed(),colors[i].getGreen(),colors[i].getBlue());
            s.append("<font color='").append(hex).append("'>&#9679;</font>&nbsp;").append(names[i]).append(" <b><font color='#111827'>").append(values[i]).append("</font></b>");
            if(i<names.length-1)s.append("&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;");
        }
        return s.append("</html>").toString();
    }

    private void fillConversations() {
        conversations.removeAll();
        record Item(String name,String detail,int unread,boolean group,boolean online,String id,LocalDate seen) {}
        List<Item> items=new ArrayList<>();
        for(String[] r:people)items.add(new Item(r[1],(r.length>6&&r[6].equals("1")?"Online":r[5].isEmpty()?"Not seen yet":"Last seen "+r[5])+" · "+r[2],num(r[4]),false,r.length>6&&r[6].equals("1"),r[0],parseDay(r[5])));
        for(String[] r:groups)items.add(new Item(r[1],r[3]+" members · Group",num(r[4]),true,false,r[0],null));
        items.sort(Comparator.comparingInt((Item i)->-i.unread).thenComparing(i->!i.online).thenComparing(i->i.seen==null?LocalDate.MIN:i.seen,Comparator.reverseOrder()).thenComparing(Item::name));
        if(items.isEmpty())conversations.add(empty("No people or groups yet"));
        for(Item i:items.subList(0,Math.min(5,items.size()))) {
            JComponent avatar=i.group?Theme.iconTile("group",Theme.RED,Theme.RED_SOFT,40):Theme.avatar(i.name,40);
            JComponent end=i.unread>0?Theme.pill(i.unread+" new",Theme.WHITE,Theme.RED):i.online?Theme.pill("Online",Theme.GREEN,Theme.GREEN_SOFT):null;
            conversations.add(row(avatar,i.name,i.detail,end,()->app.openChat(new ChatPanel.Target(i.group,i.id,i.name))));
        }
    }

    private void fillEmails() {
        emails.removeAll();
        if(inbox.isEmpty())emails.add(empty("Your inbox is empty"));
        for(String[] r:inbox.subList(0,Math.min(5,inbox.size()))) {
            boolean unreadMail=r[4].equals("0");
            JComponent end=unreadMail?Theme.pill("Unread",Theme.BLUE,Theme.BLUE_SOFT):Theme.label(r[3],12,Theme.MUTED,false);
            String subject=r[2].isBlank()?"(no subject)":r[2];
            emails.add(row(Theme.avatar(r[1],40),subject,r[1]+" · "+r[3],end,()->app.openEmail(r[0])));
        }
    }

    private static JComponent empty(String text) {
        JLabel l=Theme.label(text,13,Theme.MUTED,false);
        l.setIcon(Icons.of("inbox",18,Theme.FAINT));
        l.setIconTextGap(10);
        l.setBorder(new EmptyBorder(22,4,22,4));
        l.setAlignmentX(0);
        return l;
    }

    private static JComponent row(JComponent avatar,String title,String detail,JComponent end,Runnable open) {
        Theme.RoundPanel r=new Theme.RoundPanel(new BorderLayout(12,0),Theme.WHITE,14,null);
        r.setBorder(new EmptyBorder(8,8,8,10));
        r.add(avatar,BorderLayout.WEST);
        JPanel words=Theme.transparent(new GridLayout(2,1,0,1));
        words.add(Theme.label(title,14,Theme.INK,true));
        words.add(Theme.label(detail,12,Theme.MUTED,false));
        r.add(words,BorderLayout.CENTER);
        if(end!=null) {
            JPanel e=Theme.transparent(new GridBagLayout());
            e.add(end);
            r.add(e,BorderLayout.EAST);
        }
        r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        r.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) {
                r.setBackground(Theme.SURFACE);
                r.repaint();
            }
            @Override public void mouseExited(MouseEvent e) {
                if(!r.contains(e.getPoint())) {
                    r.setBackground(Theme.WHITE);
                    r.repaint();
                }
            }
            @Override public void mouseClicked(MouseEvent e) {
                open.run();
            }
        });
        r.setAlignmentX(0);
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE,r.getPreferredSize().height));
        return r;
    }

    private JComponent chartCard(String title,JLabel pill,String subtitle,Theme.Segmented tabs,JComponent chart,JLabel totals) {
        Theme.RoundPanel card=Theme.card(new BorderLayout(0,14));
        card.setBorder(new EmptyBorder(20,22,18,22));
        JPanel head=Theme.transparent(new BorderLayout(12,0));
        head.add(Theme.cardTitle(title,pill,subtitle),BorderLayout.CENTER);
        JPanel t=Theme.transparent(new GridBagLayout());
        t.add(tabs);
        head.add(t,BorderLayout.EAST);
        card.add(head,BorderLayout.NORTH);
        card.add(chart,BorderLayout.CENTER);
        card.add(totals,BorderLayout.SOUTH);
        JPanel holder=Theme.transparent(new BorderLayout());
        holder.add(card);
        return holder;
    }

    private static JComponent listCard(String title,String subtitle,JPanel list,String action,Runnable open) {
        Theme.RoundPanel card=Theme.card(new BorderLayout(0,10));
        card.setBorder(new EmptyBorder(20,22,14,22));
        JPanel head=Theme.transparent(new BorderLayout(12,0));
        head.add(Theme.cardTitle(title,null,subtitle),BorderLayout.CENTER);
        JButton all=Theme.button(action,"arrowRight",Theme.Style.GHOST);
        all.setHorizontalTextPosition(SwingConstants.LEFT);
        all.setForeground(Theme.RED);
        all.addActionListener(e->open.run());
        JPanel a=Theme.transparent(new GridBagLayout());
        a.add(all);
        head.add(a,BorderLayout.EAST);
        card.add(head,BorderLayout.NORTH);
        list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));
        card.add(list,BorderLayout.CENTER);
        return card;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.trim());
        }
        catch(Exception e) {
            return 0;
        }
    }
    private static double sum(double[] v) {
        double s=0;
        for(double x:v)s+=x;
        return s;
    }
    private static final String MONTHS="janfebmaraprmayjunjulaugsepoctnovdec";
    static LocalDate parseDay(String s) {
        if(s==null||s.isBlank())return null;
        try {
            String[] p=s.trim().split("\\s+");
            int day=Integer.parseInt(p[0]),m=MONTHS.indexOf(p[1].toLowerCase(Locale.ROOT).substring(0,3));
            if(m<0||m%3!=0)return null;
            LocalDate now=LocalDate.now();
            YearMonth ym=YearMonth.of(now.getYear(),m/3+1);
            LocalDate d=ym.atDay(Math.min(day,ym.lengthOfMonth()));
            return d.isAfter(now)?d.minusYears(1):d;
        }
        catch(Exception e) {
            return null;
        }
    }
    private static double[] perDay(List<String[]> rows,int column,LocalDate first,int days) {
        double[] v=new double[days];
        for(String[] r:rows) {
            LocalDate d=parseDay(r[column]);
            if(d==null)continue;
            int i=(int)(d.toEpochDay()-first.toEpochDay());
            if(i>=0&&i<days)v[i]++;
        }
        return v;
    }

    private static class Kpi {
        final JLabel value=Theme.heading("0",28),sub=Theme.label(" ",12,Theme.GREEN,true),note=Theme.label(" ",12,Theme.MUTED,false);
        JComponent card(String icon,Color fg,Color bg,String caption,Runnable open) {
            Theme.RoundPanel c=Theme.card(new BorderLayout(14,0));
            c.setBorder(new EmptyBorder(20,18,20,12));
            JPanel tile=Theme.transparent(new BorderLayout());
            tile.add(Theme.iconTile(icon,fg,bg,48),BorderLayout.NORTH);
            c.add(tile,BorderLayout.WEST);
            JPanel words=Theme.transparent(null);
            words.setLayout(new BoxLayout(words,BoxLayout.Y_AXIS));
            JLabel cap=Theme.label(caption.toUpperCase(Locale.ROOT),11,Theme.MUTED,true);
            for(JComponent x:new JComponent[] {cap,value,sub,note})x.setAlignmentX(0);
            words.add(cap);
            words.add(Box.createVerticalStrut(4));
            words.add(value);
            words.add(Box.createVerticalStrut(4));
            words.add(sub);
            words.add(Box.createVerticalStrut(2));
            words.add(note);
            c.add(words,BorderLayout.CENTER);
            c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            c.setToolTipText("Open");
            c.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    open.run();
                }
            });
            return c;
        }
        void set(String v,String s,String n,Color color) {
            value.setText(v);
            sub.setText(s);
            sub.setForeground(color);
            note.setText(n);
            sub.setToolTipText(s);
            note.setToolTipText(n);
        }
    }

    static class AreaChart extends JComponent {
        record Series(String name,double[] values,Color color,boolean dashed,boolean fill) {}
        private String[] labels=new String[0];
        private List<Series> series=List.of();
        private int hover=-1;
        AreaChart() {
            MouseAdapter m=new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    int h=index(e.getX());
                    if(h!=hover) {
                        hover=h;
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
        void set(String[] labels,List<Series> series) {
            this.labels=labels;
            this.series=series;
            repaint();
        }
        private static final int LEFT=34,RIGHT=12,TOP=12,BOTTOM=28;
        private double x(int i) {
            int n=labels.length;
            double w=getWidth()-LEFT-RIGHT;
            return n<=1?LEFT+w/2:LEFT+w*i/(n-1);
        }
        private int index(int px) {
            if(labels.length==0)return -1;
            int best=-1;
            double dist=Double.MAX_VALUE;
            for(int i=0;i<labels.length;i++) {
                double d=Math.abs(x(i)-px);
                if(d<dist) {
                    dist=d;
                    best=i;
                }
            }
            return best;
        }
        private double top() {
            double max=0;
            for(Series s:series)for(double v:s.values)max=Math.max(max,v);
            if(max<=4)return 4;
            double step=Math.pow(10,Math.floor(Math.log10(max/4)));
            for(double f:new double[] {1,2,2.5,5,10})if(f*step*4>=max)return f*step*4;
            return Math.ceil(max);
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
            int w=getWidth(),h=getHeight();
            double plotBottom=h-BOTTOM,plotH=plotBottom-TOP,max=top();
            g.setFont(Theme.font(11,false));
            FontMetrics fm=g.getFontMetrics();
            for(int i=0;i<=4;i++) {
                double y=plotBottom-plotH*i/4;
                g.setColor(i==0?Theme.LINE_STRONG:Theme.LINE);
                g.setStroke(i==0?new BasicStroke(1f):new BasicStroke(1f,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER,10,new float[] {4,4},0));
                g.draw(new Line2D.Double(LEFT,y,w-RIGHT,y));
                String t=fmt(max*i/4);
                g.setColor(Theme.FAINT);
                g.drawString(t,LEFT-8-fm.stringWidth(t),(float)(y+fm.getAscent()/2.0-1));
            }
            int n=labels.length;
            if(n==0) {
                g.dispose();
                return;
            }
            int every=Math.max(1,(int)Math.ceil(n/8.0));
            for(int i=0;i<n;i++) {
                if(i%every!=0&&i!=n-1)continue;
                if(i!=n-1&&n-1-i<every&&i%every==0&&i!=0)continue;
                String t=labels[i];
                g.setColor(i==hover?Theme.INK:Theme.FAINT);
                double cx=x(i)-fm.stringWidth(t)/2.0;
                cx=Math.max(LEFT-6,Math.min(w-RIGHT-fm.stringWidth(t),cx));
                g.drawString(t,(float)cx,(float)(h-8));
            }
            boolean empty=true;
            for(Series s:series)for(double v:s.values)if(v>0)empty=false;
            for(Series s:series) {
                Path2D line=new Path2D.Double();
                double px=0,py=0;
                for(int i=0;i<n;i++) {
                    double cx=x(i),cy=plotBottom-plotH*s.values[i]/max;
                    if(i==0)line.moveTo(cx,cy);
                    else {
                        double mid=(px+cx)/2;
                        line.curveTo(mid,py,mid,cy,cx,cy);
                    }
                    px=cx;
                    py=cy;
                }
                if(s.fill&&n>1) {
                    Path2D area=new Path2D.Double(line);
                    area.lineTo(x(n-1),plotBottom);
                    area.lineTo(x(0),plotBottom);
                    area.closePath();
                    g.setPaint(new GradientPaint(0,TOP,new Color(s.color.getRed(),s.color.getGreen(),s.color.getBlue(),70),0,(float)plotBottom,new Color(s.color.getRed(),s.color.getGreen(),s.color.getBlue(),4)));
                    g.fill(area);
                }
                g.setColor(s.color);
                g.setStroke(s.dashed?new BasicStroke(2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND,10,new float[] {6,6},0):new BasicStroke(2.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                g.draw(line);
            }
            if(empty) {
                String t="No activity in this period";
                g.setFont(Theme.font(12,true));
                FontMetrics m=g.getFontMetrics();
                int tw=m.stringWidth(t)+24,tx=(LEFT+w-RIGHT-tw)/2,ty=(int)(TOP+plotH/2-15);
                g.setColor(new Color(255,255,255,230));
                g.fillRoundRect(tx,ty,tw,30,30,30);
                g.setColor(Theme.LINE);
                g.drawRoundRect(tx,ty,tw,30,30,30);
                g.setColor(Theme.MUTED);
                g.drawString(t,tx+12,ty+20);
            }
            if(hover>=0&&hover<n) {
                double hx=x(hover);
                g.setColor(Theme.LINE_STRONG);
                g.setStroke(new BasicStroke(1f));
                g.draw(new Line2D.Double(hx,TOP,hx,plotBottom));
                for(Series s:series) {
                    double hy=plotBottom-plotH*s.values[hover]/max;
                    g.setColor(Theme.WHITE);
                    g.fill(new Ellipse2D.Double(hx-6,hy-6,12,12));
                    g.setColor(s.color);
                    g.fill(new Ellipse2D.Double(hx-4,hy-4,8,8));
                }
                g.setFont(Theme.font(12,true));
                FontMetrics m=g.getFontMetrics();
                List<String> lines=new ArrayList<>();
                lines.add(labels[hover]);
                for(Series s:series)lines.add(s.name+": "+fmt(s.values[hover]));
                int tw=0;
                for(String l:lines)tw=Math.max(tw,m.stringWidth(l));
                tw+=22;
                int th=lines.size()*18+12;
                double tx=hx+12+tw>w?hx-12-tw:hx+12;
                double ty=TOP+4;
                g.setColor(Theme.INK);
                g.fill(new RoundRectangle2D.Double(tx,ty,tw,th,12,12));
                for(int i=0;i<lines.size();i++) {
                    g.setColor(i==0?new Color(209,213,219):Theme.WHITE);
                    g.drawString(lines.get(i),(float)tx+11,(float)ty+20+i*18);
                }
            }
            g.dispose();
        }
        private static String fmt(double v) {
            return v==Math.rint(v)?Long.toString((long)v):String.format(Locale.ROOT,"%.1f",v);
        }
    }

    static class BarChart extends JComponent {
        private String[] labels=new String[0];
        private double[] values=new double[0];
        private Color[] colors=new Color[0];
        void set(String[] labels,double[] values,Color[] colors) {
            this.labels=labels;
            this.values=values;
            this.colors=colors;
            repaint();
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight(),n=labels.length;
            if(n==0) {
                g.dispose();
                return;
            }
            double max=1;
            for(double v:values)max=Math.max(max,v);
            int top=26,bottom=h-28;
            g.setColor(Theme.LINE_STRONG);
            g.drawLine(10,bottom,w-10,bottom);
            double slot=(w-20.0)/n,bar=Math.min(64,slot*0.5);
            for(int i=0;i<n;i++) {
                double cx=10+slot*i+slot/2,bh=(bottom-top)*values[i]/max;
                Color c=colors[i];
                g.setColor(new Color(c.getRed(),c.getGreen(),c.getBlue(),28));
                g.fill(new RoundRectangle2D.Double(cx-bar/2,top,bar,bottom-top,12,12));
                if(bh>0) {
                    g.setPaint(new GradientPaint(0,(float)(bottom-bh),c,0,bottom,Theme.mix(c,Theme.WHITE,0.7f)));
                    g.fill(new RoundRectangle2D.Double(cx-bar/2,bottom-bh,bar,bh,12,12));
                }
                g.setFont(Theme.font(14,true));
                String v=Long.toString((long)values[i]);
                g.setColor(Theme.INK);
                g.drawString(v,(float)(cx-g.getFontMetrics().stringWidth(v)/2.0),(float)Math.max(16,bottom-bh-8));
                g.setFont(Theme.font(11,false));
                g.setColor(Theme.MUTED);
                g.drawString(labels[i],(float)(cx-g.getFontMetrics().stringWidth(labels[i])/2.0),h-8);
            }
            g.dispose();
        }
    }
}
