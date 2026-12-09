package campus.ui;
import campus.app.ClientAgent;
import campus.config.Settings;
import campus.controller.ChatClient;
import campus.controller.ServerLocator;
import campus.net.Discovery;
import campus.net.NetworkInfo;
import campus.media.Notifier;
import campus.model.User;
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.util.Properties;

public class LoginFrame extends JFrame {
    private final JTextField username=new Theme.HintField("Enter your username");
    private final JPasswordField password=new Theme.HintPassword("Enter your password");
    private final JLabel status=Theme.label("Checking local server...",13,Theme.MUTED,true);
    private final JButton sign=Theme.button("Sign in",null,Theme.Style.PRIMARY);
    private final JButton create=Theme.button("Create an account",null,Theme.Style.SECONDARY);
    private final JTextField firstName=new Theme.HintField("e.g. Eugene"),lastName=new Theme.HintField("e.g. Ndayishimiye"),newUser=new Theme.HintField("e.g. eugene.n");
    private final JComboBox<String> role=new JComboBox<>(new String[] {"Student","Lecturer"});
    private final JPasswordField newPassword=new Theme.HintPassword("At least 8 characters"),again=new Theme.HintPassword("Repeat the password");
    private final JButton register=Theme.button("Create account",null,Theme.Style.PRIMARY);
    private final JLabel registerProblem=Theme.label(" ",13,Theme.RED,true);
    private final CardLayout pages=new CardLayout();
    private final JPanel pageHolder=Theme.transparent(pages);
    private ServerLocator.State shown;
    private boolean justApproved;
    private String host="127.0.0.1";
    private int port=5050,discoveryPort=Discovery.DEFAULT_PORT;
    private final boolean embedded=Boolean.getBoolean("campus.embeddedServer");
    private final boolean serverComputer=embedded||System.getProperty("campus.serverPort")!=null;
    private boolean checking,signing;
    private final Timer timer;
    public LoginFrame() {
        super("Campus Connect | Sign in");
        ClientAgent agent=ClientAgent.current();
        boolean toTray=!embedded&&agent!=null&&agent.keepsRunning();
        setDefaultCloseOperation(embedded?DO_NOTHING_ON_CLOSE:toTray?DISPOSE_ON_CLOSE:EXIT_ON_CLOSE);
        if(toTray)addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                agent.closedToTray();
            }
        });
        if(embedded)addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if(Dialogs.confirm(LoginFrame.this,"Stop the server?","This computer is the Campus Connect server.\nClosing it disconnects every computer on the network.\n\nStop the server and exit?","Stop server and exit",true))System.exit(0);
            }
        });
        setIconImage(Theme.appIcon());
        setMinimumSize(new Dimension(1000,640));
        Rectangle screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1220,screen.width-24),Math.min(760,screen.height-24));
        setLocationRelativeTo(null);
        Properties settings=Settings.client();
        host=settings.getProperty("server.host",host).trim();
        port=Settings.number(settings,"server.port",5050);
        discoveryPort=Settings.number(settings,"discovery.port",Discovery.DEFAULT_PORT);
        if(serverComputer) {
            host="127.0.0.1";
            port=Integer.getInteger("campus.serverPort",port);
        }
        JPanel root=new JPanel(new GridLayout(1,2));
        root.add(new Hero());
        JPanel right=new FitWidth(new GridBagLayout());
        right.setBackground(Theme.BG);
        Theme.RoundPanel card=Theme.card(new BorderLayout());
        card.setBorder(new EmptyBorder(28,38,24,38));
        pageHolder.add(signInPage(),"signin");
        pageHolder.add(createPage(),"create");
        card.add(pageHolder);
        GridBagConstraints g=new GridBagConstraints();
        g.weightx=1;
        g.weighty=1;
        g.fill=GridBagConstraints.HORIZONTAL;
        g.insets=new Insets(18,44,18,44);
        right.add(card,g);
        JScrollPane scroller=Theme.scroll(right);
        scroller.setBorder(null);
        scroller.getViewport().setBackground(Theme.BG);
        root.add(scroller);
        setContentPane(root);
        getRootPane().setDefaultButton(sign);
        sign.addActionListener(e->login());
        timer=new Timer(2500,e->probe());
        timer.start();
        probe();
    }

    private JPanel signInPage() {
        JPanel form=Theme.transparent(null);
        form.setLayout(new BoxLayout(form,BoxLayout.Y_AXIS));
        form.add(left(brandLine()));
        form.add(Box.createVerticalStrut(18));
        form.add(left(Theme.heading("Welcome back",28)));
        form.add(Box.createVerticalStrut(4));
        form.add(left(Theme.label("Sign in to chat, call and send email on campus.",14,Theme.MUTED,false)));
        form.add(Box.createVerticalStrut(20));
        JCheckBox show=Theme.check(new JCheckBox("Show password"));
        char echo=password.getEchoChar();
        show.addActionListener(e->password.setEchoChar(show.isSelected()?(char)0:echo));
        Form fields=new Form(1)
                .field("Username",true,username,null)
                .field("Password",true,password,null)
                .full(show);
        form.add(left(fields));
        sign.setIcon(Icons.of("arrowRight",16,Theme.WHITE));
        sign.setHorizontalTextPosition(SwingConstants.LEFT);
        sign.setFont(Theme.font(14,true));
        form.add(left(full(sign,46)));
        form.add(Box.createVerticalStrut(14));
        status.setIcon(dot(Theme.FAINT));
        status.setIconTextGap(8);
        form.add(left(status));
        form.add(Box.createVerticalStrut(16));
        form.add(left(divider("New to Campus Connect?")));
        form.add(Box.createVerticalStrut(12));
        create.setIcon(Icons.of("userPlus",16,Theme.INK));
        create.setEnabled(false);
        create.setToolTipText("New to Campus Connect? Create your account on this approved computer.");
        create.addActionListener(e->showCreate());
        form.add(left(full(create,44)));
        if(serverComputer) {
            JButton net=Theme.button("Network settings","sliders",Theme.Style.GHOST);
            net.setToolTipText("Server IP address and port number");
            net.addActionListener(e->serverSettings());
            form.add(Box.createVerticalStrut(8));
            form.add(left(full(net,40)));
        }
        form.add(Box.createVerticalStrut(14));
        JLabel lan=Theme.label("Private campus network  ·  No internet required",12,Theme.MUTED,false);
        lan.setIcon(Icons.of("shieldCheck",15,Theme.GREEN));
        lan.setIconTextGap(7);
        form.add(left(lan));
        return form;
    }
    private JPanel createPage() {
        JPanel form=Theme.transparent(null);
        form.setLayout(new BoxLayout(form,BoxLayout.Y_AXIS));
        JButton back=Theme.button("Back to sign in","arrowLeft",Theme.Style.GHOST);
        back.setBorder(new EmptyBorder(6,8,6,10));
        back.addActionListener(e->showSignIn());
        back.setAlignmentX(0);
        back.setMaximumSize(back.getPreferredSize());
        form.add(back);
        form.add(Box.createVerticalStrut(12));
        JPanel title=Theme.transparent(new BorderLayout(14,0));
        title.add(Theme.iconTile("userPlus",Theme.RED,Theme.RED_SOFT,48),BorderLayout.WEST);
        JPanel words=Theme.transparent(new GridLayout(2,1,0,2));
        words.add(Theme.heading("Create your account",24));
        words.add(Theme.label("Students and lecturers join here.",13,Theme.MUTED,false));
        title.add(words,BorderLayout.CENTER);
        form.add(left(title));
        form.add(Box.createVerticalStrut(22));
        Form fields=new Form(2)
                .field("First Name",true,firstName,null)
                .field("Last Name",true,lastName,null)
                .field("Username",true,newUser,"Letters, digits, . _ - only.")
                .field("I am a",true,role,"Your role on campus.")
                .field("Password",true,newPassword,"At least 8 characters.")
                .field("Confirm Password",true,again,"Repeat it to be sure.");
        form.add(left(fields));
        registerProblem.setIcon(Icons.of("alert",15,Theme.RED));
        registerProblem.setIconTextGap(8);
        registerProblem.setVisible(false);
        form.add(left(registerProblem));
        form.add(Box.createVerticalStrut(8));
        register.setIcon(Icons.of("userPlus",16,Theme.WHITE));
        register.setFont(Theme.font(14,true));
        register.addActionListener(e->createAccount());
        form.add(left(full(register,46)));
        form.add(Box.createVerticalStrut(14));
        JLabel note=Theme.label("Administrator accounts cannot be created here.",12,Theme.MUTED,false);
        note.setIcon(Icons.of("info",15,Theme.MUTED));
        note.setIconTextGap(7);
        form.add(left(note));
        return form;
    }
    private void showCreate() {
        registerProblem.setVisible(false);
        if(newUser.getText().isBlank())newUser.setText(username.getText().trim());
        pages.show(pageHolder,"create");
        getRootPane().setDefaultButton(register);
        SwingUtilities.invokeLater(firstName::requestFocusInWindow);
    }
    private void showSignIn() {
        pages.show(pageHolder,"signin");
        getRootPane().setDefaultButton(sign);
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }
    private JComponent brandLine() {
        JPanel p=Theme.transparent(new FlowLayout(FlowLayout.LEFT,10,0));
        p.add(Theme.logo(34));
        JPanel words=Theme.transparent(new GridLayout(2,1));
        words.add(Theme.label("Campus Connect",15,Theme.INK,true));
        words.add(Theme.label("CAMPUS COMMUNICATION PORTAL",10,Theme.RED,true));
        p.add(words);
        return p;
    }
    private static JComponent divider(String text) {
        JPanel p=Theme.transparent(new GridBagLayout());
        GridBagConstraints g=new GridBagConstraints();
        g.fill=GridBagConstraints.HORIZONTAL;
        g.weightx=1;
        p.add(line(),g);
        g.weightx=0;
        g.insets=new Insets(0,12,0,12);
        p.add(Theme.label(text,12,Theme.MUTED,false),g);
        g.weightx=1;
        g.insets=new Insets(0,0,0,0);
        p.add(line(),g);
        return p;
    }
    private static JComponent line() {
        JPanel l=Theme.panel(null,Theme.LINE);
        l.setPreferredSize(new Dimension(10,1));
        return l;
    }
    private static JComponent left(JComponent c) {
        c.setAlignmentX(0);
        if(!(c instanceof JLabel))c.setMaximumSize(new Dimension(Integer.MAX_VALUE,c.getPreferredSize().height));
        return c;
    }
    private static class FitWidth extends JPanel implements Scrollable {
        FitWidth(LayoutManager l) {
            super(l);
        }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r,int o,int d) { return 16; }
        public int getScrollableBlockIncrement(Rectangle r,int o,int d) { return r.height-32; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport v&&v.getHeight()>getPreferredSize().height;
        }
    }
    private static JComponent full(JButton b,int height) {
        b.setAlignmentX(0);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        b.setPreferredSize(new Dimension(200,height));
        return b;
    }
    private static Icon dot(Color c) {
        return new Icon() {
            public int getIconWidth() { return 10; }
            public int getIconHeight() { return 10; }
            public void paintIcon(Component comp,Graphics raw,int x,int y) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.mix(c,Theme.WHITE,0.25f));
                g.fillOval(x-2,y-2,14,14);
                g.setColor(c);
                g.fillOval(x+1,y+1,8,8);
                g.dispose();
            }
        };
    }

    private void probe() {
        if(checking||signing)return;
        checking=true;
        String h=host;
        int p=port;
        new SwingWorker<ServerLocator.Result,Void>() {
            protected ServerLocator.Result doInBackground() {
                return serverComputer?ServerLocator.check(h,p):ServerLocator.locate(h,p,discoveryPort);
            }
            protected void done() {
                checking=false;
                if(!h.equals(host)||p!=port||signing)return;
                try {
                    ServerLocator.Result r=get();
                    if(r.state()!=ServerLocator.State.OFFLINE&&(!r.host().equals(host)||r.port()!=port)) {
                        host=r.host();
                        port=r.port();
                        try {
                            Settings.saveClient(host,port);
                        }
                        catch(Exception ignored) {
                        }
                    }
                    showStatus(r);
                }
                catch(Exception ignored) {
                }
            }
        }
        .execute();
    }
    public void expectApproval() {
        shown=ServerLocator.State.PENDING;
    }
    private void setStatus(String text,Color color,String tip) {
        status.setText(text);
        status.setForeground(color);
        status.setIcon(dot(color));
        status.setToolTipText(tip);
    }
    private void showStatus(ServerLocator.Result r) {
        ServerLocator.State before=shown;
        shown=r.state();
        ClientAgent.report(r.state());
        switch(r.state()) {
            case ONLINE -> {
                boolean approvedNow=before==ServerLocator.State.PENDING||before==ServerLocator.State.BLOCKED;
                if(approvedNow)justApproved=true;
                if(serverComputer)setStatus("This computer is the server  ·  "+String.join(", ",NetworkInfo.addresses())+"  ·  port "+port,Theme.GREEN,null);
                else setStatus(justApproved?"Approved! Sign in or create an account.":"Connected to the Campus Connect server",Theme.GREEN,null);
                if(approvedNow&&!serverComputer) {
                    try {
                        Notifier.chime();
                    }
                    catch(Exception ignored) {
                    }
                    ClientAgent.front(this);
                    username.requestFocusInWindow();
                }
            }
            case PENDING -> {
                justApproved=false;
                setStatus("Waiting for administrator approval",Theme.AMBER,"<html>This computer: <b>"+NetworkInfo.hostName()+"</b><br>The administrator approves it on the Admin page.<br>This window updates by itself once it is approved.</html>");
            }
            case BLOCKED -> {
                justApproved=false;
                setStatus("This computer is blocked by the administrator",Theme.RED,r.message());
            }
            default -> setStatus("Looking for the Campus Connect server…",Theme.FAINT,"Make sure this computer is connected to the same Wi-Fi or LAN as the server computer.");
        }
        sign.setEnabled(!signing&&r.state()!=ServerLocator.State.BLOCKED);
        create.setEnabled(!signing&&r.state()==ServerLocator.State.ONLINE);
        register.setEnabled(!signing&&r.state()==ServerLocator.State.ONLINE);
    }
    private void serverSettings() {
        java.util.List<String> mine=NetworkInfo.addresses();
        String saved=Settings.client().getProperty("server.host","").trim();
        JComboBox<String> h=new JComboBox<>(mine.toArray(String[]::new));
        h.setEditable(true);
        h.setSelectedItem(mine.contains(saved)?saved:mine.isEmpty()?"127.0.0.1":mine.get(0));
        JTextField p=new JTextField(""+port);
        Form f=new Form(2)
                .field("Server IP address",true,h,"An address of this computer.")
                .field("Server TCP port",true,p,"Default 5050.")
                .full(Form.note("Client computers find this server automatically: they never need to enter these values."));
        int[] chosen={0};
        String[] ip={""};
        boolean ok=Dialogs.form(this,"sliders","Network settings","Server IP address and port number",f,"Save",()-> {
            ip[0]=String.valueOf(h.getEditor().getItem()).trim();
            try {
                chosen[0]=Integer.parseInt(p.getText().trim());
            }
            catch(NumberFormatException e) {
                chosen[0]=0;
            }
            if(chosen[0]<1||chosen[0]>65535)return "Enter a port number from 1 to 65535.";
            boolean local=ip[0].equals("127.0.0.1")||ip[0].equalsIgnoreCase("localhost")||NetworkInfo.addresses().contains(ip[0]);
            if(!local)return ip[0]+" is not an address of this computer ("+(mine.isEmpty()?"no network":String.join(", ",mine))+").";
            return null;
        });
        if(!ok)return;
        try {
            int v=chosen[0];
            Settings.saveClient(ip[0],v);
            if(v!=port) {
                Settings.saveServerPort(v);
                Dialogs.success(this,"Network settings saved","The server will use port "+v+" from its next start.\n\n"
                        +"Restart Campus Connect on this computer to apply it, and run setup-server-firewall.ps1 again.\n"
                        +"Client computers find the new port automatically.");
            }
            probe();
        }
        catch(Exception e) {
            Theme.error(this,e);
        }
    }

    private void login() {
        String u=username.getText().trim(),pw=new String(password.getPassword());
        if(u.isEmpty()||pw.isEmpty()) {
            setStatus("Enter your username and password.",Theme.RED,null);
            (u.isEmpty()?username:password).requestFocusInWindow();
            return;
        }
        connect(u,pw,null);
    }
    private void createAccount() {
        String n=(firstName.getText().trim()+" "+lastName.getText().trim()).trim().replaceAll("\\s+"," "),u=newUser.getText().trim(),secret=new String(newPassword.getPassword());
        String problem=firstName.getText().isBlank()||lastName.getText().isBlank()?"Enter your first name and last name.":
                n.length()>100?"Your name can have up to 100 characters.":
                !u.matches("[A-Za-z0-9._-]{3,60}")?"The username must have 3 to 60 letters, digits, dots, dashes or underscores, with no spaces.":
                secret.length()<8||secret.length()>200?"The password must have at least 8 characters.":
                !secret.equals(new String(again.getPassword()))?"The two passwords are different.":null;
        if(problem!=null) {
            registerProblem.setText(problem);
            registerProblem.setVisible(true);
            return;
        }
        registerProblem.setVisible(false);
        username.setText(u);
        password.setText("");
        connect(u,secret,new String[] {u,n,(String)role.getSelectedItem(),secret});
    }
    private void connect(String u,String pw,String[] registration) {
        signing=true;
        sign.setEnabled(false);
        create.setEnabled(false);
        register.setEnabled(false);
        setStatus(registration!=null?"Creating your account…":"Connecting…",Theme.BLUE,null);
        String h=host;
        int p=port;
        new SwingWorker<Void,Void>() {
            ChatClient c;
            User user;
            ServerLocator.Result found;
            boolean created;
            protected Void doInBackground()throws Exception {
                try {
                    found=serverComputer?ServerLocator.check(h,p):ServerLocator.locate(h,p,discoveryPort);
                    switch(found.state()) {
                        case OFFLINE -> throw new java.io.IOException("The Campus Connect server was not found on this network.\n\n"
                                +"• Make sure this computer is connected to the same Wi-Fi or LAN as the server computer.\n"
                                +"• Make sure Campus Connect is running on the server computer.\n"
                                +"• If the network was just changed, wait a few seconds and try again.");
                        case PENDING, BLOCKED -> throw new java.io.IOException(found.message());
                        default -> {
                        }
                    }
                    c=new ChatClient(found.host(),found.port());
                    if(registration!=null) {
                        c.request("REGISTER",registration);
                        created=true;
                    }
                    String[] a=c.request("LOGIN",u,pw).get(0);
                    user=new User(Integer.parseInt(a[0]),a[3],a[1],a[2]);
                    return null;
                }
                catch(Exception e) {
                    if(c!=null)c.close();
                    throw e;
                }
            }
            protected void done() {
                signing=false;
                if(found!=null&&found.state()!=ServerLocator.State.OFFLINE&&(!found.host().equals(host)||found.port()!=port)) {
                    host=found.host();
                    port=found.port();
                    try {
                        Settings.saveClient(host,port);
                    }
                    catch(Exception ignored) {
                    }
                }
                if(found!=null)showStatus(found);
                else {
                    sign.setEnabled(true);
                    create.setEnabled(shown==ServerLocator.State.ONLINE);
                    register.setEnabled(shown==ServerLocator.State.ONLINE);
                }
                try {
                    get();
                    timer.stop();
                    password.setText("");
                    new MainFrame(c,user).setVisible(true);
                    dispose();
                }
                catch(Exception e) {
                    Throwable cause=e.getCause()==null?e:e.getCause();
                    String message=cause.getMessage()==null?cause.toString():cause.getMessage();
                    if(found!=null&&found.state()==ServerLocator.State.ONLINE) {
                        setStatus(registration==null?"Sign in failed. Check your username and password."
                                :created?"Account created. Sign in with your new username and password.":"The account was not created.",Theme.RED,null);
                        if(created)showSignIn();
                    }
                    Dialogs.message(LoginFrame.this,registration==null?"Sign in failed":created?"Account created":"Account not created",message,created?Dialogs.Kind.WARNING:Dialogs.Kind.ERROR);
                }
            }
        }
        .execute();
    }
    @Override public void dispose() {
        if(timer!=null)timer.stop();
        super.dispose();
    }

    private static class Hero extends JPanel {
        private final Image photo=Theme.customImage("login-people");
        private final JPanel text;
        Hero() {
            super(new BorderLayout());
            setOpaque(true);
            text=Theme.transparent(null);
            text.setLayout(new BoxLayout(text,BoxLayout.Y_AXIS));
            text.setBorder(new EmptyBorder(34,44,0,44));
            JPanel brand=Theme.transparent(new FlowLayout(FlowLayout.LEFT,10,0));
            brand.add(Theme.logo(38));
            JPanel words=Theme.transparent(new GridLayout(2,1));
            words.add(Theme.label("Campus Connect",17,Theme.INK,true));
            words.add(Theme.label("OFFLINE CAMPUS COMMUNICATION",10,Theme.RED,true));
            brand.add(words);
            brand.setAlignmentX(0);
            text.add(brand);
            text.add(Box.createVerticalStrut(30));
            JLabel a=Theme.heading("Stay connected.",34);
            JLabel b=Theme.heading("Learn together.",34);
            b.setForeground(Theme.RED);
            a.setAlignmentX(0);
            b.setAlignmentX(0);
            text.add(a);
            text.add(b);
            text.add(Box.createVerticalStrut(10));
            JLabel sub=Theme.label("<html>Messages, calls, groups and internal email for students and lecturers, on your university's private network.</html>",15,Theme.MUTED,false);
            sub.setAlignmentX(0);
            sub.setPreferredSize(new Dimension(440,44));
            sub.setMaximumSize(new Dimension(460,48));
            text.add(sub);
            add(text,BorderLayout.NORTH);
            JPanel chips=Theme.transparent(new FlowLayout(FlowLayout.CENTER,6,0));
            chips.setBorder(new EmptyBorder(0,12,22,12));
            chips.add(chip("chatDots","Messages"));
            chips.add(chip("video","Voice & video"));
            chips.add(chip("mail","Email"));
            chips.add(chip("group","Groups"));
            add(chips,BorderLayout.SOUTH);
        }
        private static JComponent chip(String icon,String text) {
            JLabel l=new Theme.Label(text) {
                @Override protected void paintComponent(Graphics raw) {
                    Graphics2D g=(Graphics2D)raw.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(new Color(255,255,255,235));
                    g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());
                    g.setColor(Theme.RED_LINE);
                    g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());
                    g.dispose();
                    super.paintComponent(raw);
                }
            };
            l.setFont(Theme.font(12,true));
            l.setForeground(Theme.INK);
            l.setIcon(Icons.of(icon,15,Theme.RED));
            l.setIconTextGap(7);
            l.setBorder(new EmptyBorder(6,10,6,12));
            return l;
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight();
            g.setPaint(new GradientPaint(0,0,new Color(255,247,245),0,h,new Color(253,232,230)));
            g.fillRect(0,0,w,h);
            int top=text.getHeight()+8;
            if(photo!=null) {
                double s=Math.max((double)w/photo.getWidth(null),(double)(h-top)/photo.getHeight(null));
                int iw=(int)(photo.getWidth(null)*s),ih=(int)(photo.getHeight(null)*s);
                Shape clip=g.getClip();
                g.clipRect(0,top,w,h-top);
                g.drawImage(photo,(w-iw)/2,top+(h-top-ih)/2,iw,ih,null);
                g.setClip(clip);
            }
            else PeopleArt.paint(g,0,top,w,h-top);
            g.setColor(Theme.LINE);
            g.fillRect(w-1,0,1,h);
            g.dispose();
        }
    }
}
