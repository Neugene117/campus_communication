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
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Properties;

public class LoginFrame extends JFrame {
    private static final Color NAVY=new Color(13,27,76), BODY=new Color(52,58,72), LABEL=new Color(17,24,39);
    private static final Color FIELD_BG=new Color(242,244,247), FIELD_LINE=new Color(200,205,213), HINT=new Color(100,106,118), ICON=new Color(72,78,90);
    private static final Color PANEL_TOP=new Color(252,252,253), PANEL_BOTTOM=new Color(245,246,249);
    private static final String HEAVY=pickFont("Segoe UI Black","Montserrat ExtraBold","Poppins ExtraBold","Arial Black");
    private static final double SPLIT=0.475;

    private final JTextField username=new HintText("Enter your username");
    private final JPasswordField password=new HintSecret("Enter your password");
    private final JLabel status=Theme.label("Checking local server...",13,Theme.MUTED,true);
    private final JLabel network=Theme.label("Private campus network",14,BODY,false);
    private final JButton sign=new RedButton("Sign In","arrowRight",true);
    private final JButton create=new OutlineButton("Create an account","userPlus");
    private final JButton settings=new OutlineButton("Network settings","settings");
    private final JTextField firstName=new Theme.HintField("e.g. Eugene"),lastName=new Theme.HintField("e.g. Ndayishimiye"),newUser=new Theme.HintField("e.g. eugene.n");
    private final JComboBox<String> role=new JComboBox<>(new String[] {"Student","Lecturer"});
    private final JPasswordField newPassword=new Theme.HintPassword("At least 8 characters"),again=new Theme.HintPassword("Repeat the password");
    private final JButton register=new RedButton("Create account","userPlus",false);
    private final JLabel registerProblem=Theme.label(" ",13,Theme.RED,true);
    private final CardLayout pages=new CardLayout();
    private final JPanel pageHolder=new JPanel(pages) {
        @Override public Dimension getPreferredSize() {
            for(Component c:getComponents())if(c.isVisible())return c.getPreferredSize();
            return super.getPreferredSize();
        }
        @Override public Dimension getMinimumSize() {
            return getPreferredSize();
        }
    };
    private ServerLocator.State shown;
    private boolean justApproved;
    private String host="127.0.0.1";
    private int port=5050,discoveryPort=Discovery.DEFAULT_PORT;
    private final boolean embedded=Boolean.getBoolean("campus.embeddedServer");
    private final boolean serverComputer=embedded||System.getProperty("campus.serverPort")!=null;
    private boolean checking,signing;
    private final Timer timer;
    private JPanel holder,signIn;
    private double gapScale=1;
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
        Properties config=Settings.client();
        host=config.getProperty("server.host",host).trim();
        port=Settings.number(config,"server.port",5050);
        discoveryPort=Settings.number(config,"discovery.port",Discovery.DEFAULT_PORT);
        if(serverComputer) {
            host="127.0.0.1";
            port=Integer.getInteger("campus.serverPort",port);
        }
        pageHolder.setOpaque(false);
        pageHolder.add(signInPage(),"signin");
        pageHolder.add(createPage(),"create");
        holder=new FitWidth(new GridBagLayout());
        holder.setOpaque(false);
        GridBagConstraints g=new GridBagConstraints();
        g.weightx=1;
        g.weighty=1;
        g.insets=new Insets(28,40,74,40);
        holder.add(pageHolder,g);
        JScrollPane scroller=Theme.scroll(holder);
        scroller.setBorder(null);
        scroller.setOpaque(false);
        scroller.getViewport().setOpaque(false);
        setContentPane(new Backdrop(scroller,this::fit));
        fit(getHeight()-40);
        getRootPane().setDefaultButton(sign);
        sign.addActionListener(e->login());
        timer=new Timer(2500,e->probe());
        timer.start();
        probe();
    }

    private JPanel signInPage() {
        JPanel form=signIn=new Column(440);
        JLabel title=new JLabel("Welcome Back");
        title.setFont(new Font(HEAVY,Font.BOLD,44));
        title.setForeground(NAVY);
        form.add(left(title));
        form.add(new Gap(8));
        form.add(left(new Underline()));
        form.add(new Gap(14));
        JLabel lead=new JLabel("<html>Sign in to your NE Campus account to continue<br>using the campus communication platform.</html>");
        lead.setFont(Theme.font(17,false));
        lead.setForeground(BODY);
        form.add(left(lead));
        form.add(new Gap(22));
        form.add(left(fieldLabel("Username")));
        form.add(new Gap(8));
        form.add(left(new InputBox("user",username,null)));
        form.add(new Gap(18));
        form.add(left(fieldLabel("Password")));
        form.add(new Gap(8));
        JCheckBox show=new JCheckBox("Show password");
        JButton eye=new JButton();
        char echo=password.getEchoChar();
        Runnable reveal=()-> {
            boolean on=show.isSelected();
            password.setEchoChar(on?(char)0:echo);
            eye.setIcon(Icons.of(on?"eye":"eyeOff",21,ICON));
            eye.setToolTipText(on?"Hide password":"Show password");
        };
        eye.setContentAreaFilled(false);
        eye.setBorderPainted(false);
        eye.setFocusPainted(false);
        eye.setFocusable(false);
        eye.setOpaque(false);
        eye.setBorder(new EmptyBorder(0,8,0,8));
        eye.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        eye.addActionListener(e-> {
            show.setSelected(!show.isSelected());
            reveal.run();
        });
        form.add(left(new InputBox("lock",password,eye)));
        form.add(new Gap(16));
        show.setOpaque(false);
        show.setFocusPainted(false);
        show.setFont(Theme.font(15,false));
        show.setForeground(LABEL);
        show.setIconTextGap(12);
        show.setBorder(new EmptyBorder(0,0,0,0));
        show.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        show.setIcon(new BoxIcon(false));
        show.setRolloverIcon(new BoxIcon(false));
        show.setSelectedIcon(new BoxIcon(true));
        show.setRolloverSelectedIcon(new BoxIcon(true));
        show.addActionListener(e->reveal.run());
        reveal.run();
        form.add(left(show));
        form.add(new Gap(20));
        form.add(left(full(sign,50)));
        status.setIcon(dot(Theme.FAINT));
        status.setIconTextGap(8);
        status.setBorder(new EmptyBorder(12,2,0,0));
        form.add(left(status));
        form.add(new Gap(18));
        create.setEnabled(false);
        create.setToolTipText("New to Campus Connect? Create your account on this approved computer.");
        create.addActionListener(e->showCreate());
        settings.setToolTipText(serverComputer?"Server IP address and port number":"How this computer reaches the Campus Connect server");
        settings.addActionListener(e-> {
            if(serverComputer)serverSettings();
            else networkInfo();
        });
        JPanel actions=Theme.transparent(new GridLayout(1,2,16,0));
        actions.add(create);
        actions.add(settings);
        actions.setPreferredSize(new Dimension(200,46));
        form.add(left(actions));
        form.add(new Gap(24));
        JPanel foot=Theme.transparent(new FlowLayout(FlowLayout.CENTER,0,0));
        network.setIcon(dot(Theme.GREEN));
        network.setIconTextGap(12);
        foot.add(network);
        JComponent bar=new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(new Color(120,126,138));
                g.fillRect(18,1,1,getHeight()-2);
            }
        };
        bar.setPreferredSize(new Dimension(37,20));
        foot.add(bar);
        JLabel offline=Theme.label("No internet required",14,BODY,false);
        offline.setIcon(Icons.of("wifiOff",20,ICON));
        offline.setIconTextGap(12);
        foot.add(offline);
        form.add(left(foot));
        return form;
    }
    private Column createPage;
    private JPanel createPage() {
        Column form=createPage=new Column(460);
        JButton back=Theme.button("Back to sign in","arrowLeft",Theme.Style.GHOST);
        back.setBorder(new EmptyBorder(6,8,6,10));
        back.addActionListener(e->showSignIn());
        back.setAlignmentX(0);
        back.setMaximumSize(back.getPreferredSize());
        form.add(back);
        form.add(Box.createVerticalStrut(14));
        JLabel title=new JLabel("Create your account");
        title.setFont(new Font(HEAVY,Font.BOLD,32));
        title.setForeground(NAVY);
        form.add(left(title));
        form.add(Box.createVerticalStrut(8));
        form.add(left(new Underline()));
        form.add(Box.createVerticalStrut(12));
        JLabel lead=Theme.label("Students and lecturers join here.",16,BODY,false);
        form.add(left(lead));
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
        register.addActionListener(e->createAccount());
        form.add(left(full(register,50)));
        form.add(Box.createVerticalStrut(14));
        JLabel note=Theme.label("Administrator accounts cannot be created here.",13,Theme.MUTED,false);
        note.setIcon(Icons.of("info",15,Theme.MUTED));
        note.setIconTextGap(7);
        form.add(left(note));
        return form;
    }
    private void showCreate() {
        registerProblem.setVisible(false);
        if(newUser.getText().isBlank())newUser.setText(username.getText().trim());
        pages.show(pageHolder,"create");
        if(createPage!=null)createPage.replay();
        pageHolder.revalidate();
        getRootPane().setDefaultButton(register);
        SwingUtilities.invokeLater(firstName::requestFocusInWindow);
    }
    private void showSignIn() {
        pages.show(pageHolder,"signin");
        if(signIn instanceof Column c)c.replay();
        pageHolder.revalidate();
        getRootPane().setDefaultButton(sign);
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }
    private static JLabel fieldLabel(String text) {
        JLabel l=new JLabel("<html>"+text+" <font color='#dc2626'>*</font></html>");
        l.setFont(Theme.heavy(16));
        l.setForeground(LABEL);
        return l;
    }
    private static JComponent left(JComponent c) {
        c.setAlignmentX(0);
        if(!(c instanceof JLabel||c instanceof JCheckBox))c.setMaximumSize(new Dimension(Integer.MAX_VALUE,c.getPreferredSize().height));
        return c;
    }
    private static JComponent full(JButton b,int height) {
        b.setAlignmentX(0);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        b.setPreferredSize(new Dimension(200,height));
        return b;
    }
    private static String pickFont(String... names) {
        java.util.List<String> have=Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for(String n:names)if(have.contains(n))return n;
        return Theme.heavy(12).getFamily();
    }
    private static Icon dot(Color c) {
        return new Icon() {
            public int getIconWidth() { return 12; }
            public int getIconHeight() { return 12; }
            public void paintIcon(Component comp,Graphics raw,int x,int y) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(c);
                g.fillOval(x+1,y+1,10,10);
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
        status.setVisible(true);
        network.setIcon(dot(color));
        network.setToolTipText(tip==null?text:tip);
    }
    private void connected(String tip) {
        status.setVisible(false);
        network.setIcon(dot(Theme.GREEN));
        network.setToolTipText(tip);
    }
    private void showStatus(ServerLocator.Result r) {
        ServerLocator.State before=shown;
        shown=r.state();
        ClientAgent.report(r.state());
        if(r.state()==ServerLocator.State.ONLINE||r.state()==ServerLocator.State.PENDING)NameSetup.offer(this,host,serverComputer,discoveryPort);
        switch(r.state()) {
            case ONLINE -> {
                boolean approvedNow=before==ServerLocator.State.PENDING||before==ServerLocator.State.BLOCKED;
                if(approvedNow)justApproved=true;
                if(serverComputer)connected("This computer is the server  ·  "+String.join(", ",NetworkInfo.addresses())+"  ·  port "+port);
                else if(justApproved)setStatus("Approved! Sign in or create an account.",Theme.GREEN,null);
                else connected("Connected to the Campus Connect server");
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
    private void networkInfo() {
        java.util.List<String> mine=NetworkInfo.addresses();
        boolean found=!(shown==ServerLocator.State.OFFLINE||shown==null);
        String server=found?host+"  ·  port "+port:"Not found yet: searching the campus network…";
        String h=host;
        settings.setEnabled(false);
        new SwingWorker<NameSetup.State,Void>() {
            protected NameSetup.State doInBackground() {
                return found?NameSetup.state(h,false,discoveryPort):new NameSetup.State("",java.util.List.of(),true);
            }
            protected void done() {
                settings.setEnabled(true);
                NameSetup.State names;
                try {
                    names=get();
                }
                catch(Exception e) {
                    names=new NameSetup.State("",java.util.List.of(),true);
                }
                String text="This computer finds the Campus Connect server automatically on the private campus network. No internet connection is needed.\n\n"
                        +"Server: "+server+"\n"
                        +"This computer: "+NetworkInfo.hostName()+(mine.isEmpty()?"":"  ("+String.join(", ",mine)+")")
                        +(names.names().isEmpty()?"":"\n\n"+NameSetup.describe(names));
                if(names.ready()||names.names().isEmpty())Dialogs.info(LoginFrame.this,"Network settings",text);
                else if(Dialogs.options(LoginFrame.this,"Network settings",text,Dialogs.Kind.INFO,"Close","Set up web names")==1)NameSetup.ask(LoginFrame.this,names,true);
            }
        }.execute();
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

    /** Form side width: about half the window, but never too narrow for the form or the picture. */
    private static int split(int w) {
        return (int)Math.round(Math.max(Math.min(Math.max(w*SPLIT,540),w-400),w*0.4));
    }
    /** Tightens the vertical spacing on short windows so the whole form stays above the wave. */
    private void fit(int height) {
        if(holder==null||signIn==null||height<=0)return;
        double s=height>=720?1:Math.max(0.5,1-(720-height)/300.0);
        if(Math.abs(s-gapScale)<0.01)return;
        gapScale=s;
        GridBagLayout layout=(GridBagLayout)holder.getLayout();
        GridBagConstraints g=layout.getConstraints(pageHolder);
        g.insets=new Insets((int)Math.round(10+18*s),40,(int)Math.round(52+22*s),40);
        layout.setConstraints(pageHolder,g);
        SwingUtilities.invokeLater(()-> {
            signIn.invalidate();
            holder.revalidate();
            holder.repaint();
        });
    }
    /** Vertical space that shrinks with {@link #gapScale}. */
    private final class Gap extends JComponent {
        private final int base;
        Gap(int base) {
            this.base=base;
            setAlignmentX(0);
        }
        private int gap() {
            return (int)Math.round(base*gapScale);
        }
        @Override public Dimension getPreferredSize() { return new Dimension(0,gap()); }
        @Override public Dimension getMinimumSize() { return new Dimension(0,gap()); }
        @Override public Dimension getMaximumSize() { return new Dimension(Short.MAX_VALUE,gap()); }
    }
    /** A vertical column of fixed preferred width, centred by its GridBag parent. Its rows glide in one after another. */
    private static final class Column extends JPanel {
        private static final int STEP=45,LENGTH=650;
        private final int width;
        private long shownAt;
        Column(int width) {
            this.width=width;
            setOpaque(false);
            setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));
        }
        /** Plays the entrance again, e.g. when this page is shown. */
        void replay() {
            shownAt=0;
            repaint();
        }
        @Override protected void paintChildren(Graphics g) {
            long now=Motion.now();
            int rows=0;
            for(Component c:getComponents())if(c.isVisible()&&!(c instanceof Gap)&&!(c instanceof Box.Filler))rows++;
            if(shownAt==0) {
                shownAt=now;
                Motion.play(this,STEP*rows+LENGTH+60);
            }
            if(now-shownAt>STEP*rows+LENGTH) {
                super.paintChildren(g);
                return;
            }
            int i=0;
            for(Component c:getComponents()) {
                if(!c.isVisible())continue;
                if(c instanceof Gap||c instanceof Box.Filler)continue;
                float p=Motion.outCubic(Motion.progress(shownAt,now,i++*STEP,LENGTH));
                if(p<=0)continue;
                Graphics2D cg=(Graphics2D)g.create(c.getX()+Math.round((1-p)*-14),c.getY()+Math.round((1-p)*26),c.getWidth(),c.getHeight());
                Motion.fade(cg,p);
                c.paint(cg);
                cg.dispose();
            }
        }
        @Override public Dimension getPreferredSize() {
            return new Dimension(width,super.getPreferredSize().height);
        }
        @Override public Dimension getMinimumSize() {
            return getPreferredSize();
        }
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
    /** The short red bar under the heading. */
    private static final class Underline extends JComponent {
        private long start;
        Underline() {
            setPreferredSize(new Dimension(72,5));
            setMaximumSize(new Dimension(72,5));
        }
        @Override protected void paintComponent(Graphics raw) {
            long now=Motion.now();
            if(start==0) {
                start=now;
                Motion.play(this,1500);
            }
            float p=Motion.outQuint(Motion.progress(start,now,350,1000));
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(226,18,24));
            g.fillRoundRect(0,0,Math.max(5,Math.round(72*p)),5,5,5);
            g.dispose();
        }
    }
    private static void paintHint(Graphics raw,JTextComponent c,String hint) {
        Graphics2D g=(Graphics2D)raw.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(c.getFont());
        g.setColor(HINT);
        FontMetrics m=g.getFontMetrics();
        g.drawString(hint,c.getInsets().left+1,(c.getHeight()+m.getAscent()-m.getDescent())/2);
        g.dispose();
    }
    private static final class HintText extends JTextField {
        private final String hint;
        HintText(String hint) {
            this.hint=hint;
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if(getText().isEmpty())paintHint(g,this,hint);
        }
    }
    private static final class HintSecret extends JPasswordField {
        private final String hint;
        HintSecret(String hint) {
            this.hint=hint;
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if(getPassword().length==0)paintHint(g,this,hint);
        }
    }
    /** Rounded grey input with a leading icon and an optional trailing button. */
    private static final class InputBox extends JPanel {
        private final JTextField field;
        private final Motion.Tween focus=new Motion.Tween(this,260,0);
        InputBox(String icon,JTextField field,JComponent trailing) {
            super(new BorderLayout(12,0));
            this.field=field;
            setOpaque(false);
            setBorder(new EmptyBorder(0,16,0,trailing==null?16:6));
            JLabel ic=new JLabel(Icons.of(icon,21,ICON));
            add(ic,BorderLayout.WEST);
            field.setOpaque(false);
            field.setBorder(new EmptyBorder(0,0,0,0));
            field.setFont(Theme.font(16,false));
            field.setForeground(Theme.INK);
            field.setCaretColor(Theme.INK);
            field.setSelectionColor(Theme.RED_LINE);
            add(field,BorderLayout.CENTER);
            if(trailing!=null)add(trailing,BorderLayout.EAST);
            setPreferredSize(new Dimension(300,48));
            field.addFocusListener(new FocusAdapter() {
                public void focusGained(FocusEvent e) { focus.to(1); }
                public void focusLost(FocusEvent e) { focus.to(0); }
            });
            addMouseListener(new MouseAdapter() {
                public void mousePressed(MouseEvent e) { field.requestFocusInWindow(); }
            });
            setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight();
            float f=focus.value();
            g.setColor(Motion.mix(FIELD_BG,Theme.WHITE,f));
            g.fill(new RoundRectangle2D.Float(.5f,.5f,w-1f,h-1f,14,14));
            if(f>0.01) {
                g.setColor(new Color(239,68,68,Math.round(40*f)));
                g.setStroke(new BasicStroke(4f));
                g.draw(new RoundRectangle2D.Float(2.5f,2.5f,w-5f,h-5f,11,11));
            }
            g.setColor(Motion.mix(FIELD_LINE,new Color(239,68,68),f));
            g.setStroke(new BasicStroke(1.1f+0.5f*f));
            g.draw(new RoundRectangle2D.Float(.8f,.8f,w-1.6f,h-1.6f,14,14));
            g.dispose();
        }
    }
    /** Square check box matching the reference: thin grey outline, red when ticked. */
    private record BoxIcon(boolean on) implements Icon {
        public int getIconWidth() { return 22; }
        public int getIconHeight() { return 22; }
        public void paintIcon(Component c,Graphics raw,int x,int y) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D box=new RoundRectangle2D.Float(x+1,y+1,20,20,6,6);
            g.setColor(on?new Color(220,16,22):Theme.WHITE);
            g.fill(box);
            g.setColor(on?new Color(220,16,22):new Color(120,126,138));
            g.setStroke(new BasicStroke(1.3f));
            g.draw(box);
            if(on)Icons.paint(g,"check",Theme.WHITE,x+11,y+11,15);
            g.dispose();
        }
    }
    /** Full-width red "Sign In" button with a soft shadow. */
    private static final class RedButton extends JButton {
        RedButton(String text,String icon,boolean iconAfter) {
            super(text);
            setIcon(Icons.of(icon,iconAfter?24:19,Theme.WHITE));
            setHorizontalTextPosition(iconAfter?SwingConstants.LEFT:SwingConstants.RIGHT);
            setIconTextGap(iconAfter?18:10);
            setFont(Theme.heavy(iconAfter?20:16));
            setForeground(Theme.WHITE);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(0,16,3,16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight()-3;
            if(!isEnabled())g.setComposite(AlphaComposite.SrcOver.derive(0.55f));
            g.setColor(new Color(200,0,0,45));
            g.fillRoundRect(1,3,w-2,h,14,14);
            float shade=getModel().isPressed()?0.82f:getModel().isRollover()?0.9f:1f;
            g.setPaint(new GradientPaint(0,0,scale(new Color(234,20,22),shade),0,h,scale(new Color(206,6,10),shade)));
            g.fillRoundRect(0,0,w,h,14,14);
            g.setColor(new Color(255,255,255,40));
            g.drawRoundRect(0,0,w-1,h-1,14,14);
            float sweep=(float)(((System.nanoTime()-born)/1e6%SHINE_EVERY)/SHINE_LENGTH);
            if(isEnabled()&&sweep<1) {
                Graphics2D shine=(Graphics2D)g.create();
                shine.clip(new java.awt.geom.RoundRectangle2D.Float(0,0,w,h,14,14));
                float x=-w*0.35f+sweep*w*1.7f;
                shine.setPaint(new LinearGradientPaint(x,0,x+w*0.3f,h*0.6f,new float[] {0f,.5f,1f},
                        new Color[] {new Color(255,255,255,0),new Color(255,255,255,70),new Color(255,255,255,0)}));
                shine.fillRect(0,0,w,h);
                shine.dispose();
            }
            g.dispose();
            super.paintComponent(raw);
        }
        private static final double SHINE_EVERY=4200,SHINE_LENGTH=1100;
        private final long born=System.nanoTime()-(long)(1600*1e6);
        private final Timer shineTimer=new Timer(30,e-> {
            if(isShowing()&&((System.nanoTime()-born)/1e6%SHINE_EVERY)<SHINE_LENGTH+60)repaint();
        });
        @Override public void addNotify() {
            super.addNotify();
            shineTimer.start();
        }
        @Override public void removeNotify() {
            shineTimer.stop();
            super.removeNotify();
        }
        private static Color scale(Color c,float f) {
            return new Color((int)(c.getRed()*f),(int)(c.getGreen()*f),(int)(c.getBlue()*f));
        }
    }
    /** White outlined button with a dark icon, as under the Sign In button. */
    private static final class OutlineButton extends JButton {
        OutlineButton(String text,String icon) {
            super(text);
            setIcon(Icons.of(icon,24,LABEL));
            setIconTextGap(14);
            setFont(Theme.heavy(16));
            setForeground(LABEL);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(0,10,2,10));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight()-2;
            if(!isEnabled())g.setComposite(AlphaComposite.SrcOver.derive(0.6f));
            g.setColor(new Color(15,23,42,16));
            g.fillRoundRect(1,2,w-2,h,14,14);
            g.setColor(getModel().isPressed()?new Color(238,240,243):getModel().isRollover()?new Color(247,248,250):Theme.WHITE);
            g.fillRoundRect(0,0,w-1,h-1,14,14);
            g.setColor(new Color(196,201,209));
            g.drawRoundRect(0,0,w-1,h-1,14,14);
            g.dispose();
            super.paintComponent(raw);
        }
    }

    /**
     * Paints the whole window: light form side, red hero side and the red wave along the bottom. The still parts are
     * kept in an image; the moving parts (network, sun, birds, wave) are painted over it about 30 times a second.
     */
    private static final class Backdrop extends JPanel {
        private final JComponent form;
        private final java.util.function.IntConsumer onResize;
        private final long born=System.nanoTime();
        private final Timer frames;
        private BufferedImage cache;
        private Color bubble;
        Backdrop(JComponent form,java.util.function.IntConsumer onResize) {
            super(null);
            this.form=form;
            this.onResize=onResize;
            setOpaque(true);
            add(form);
            frames=new Timer(33,e->tick());
            frames.setCoalesce(true);
        }
        @Override public void addNotify() {
            super.addNotify();
            frames.start();
        }
        @Override public void removeNotify() {
            frames.stop();
            super.removeNotify();
        }
        private void tick() {
            Window w=SwingUtilities.getWindowAncestor(this);
            if(!isShowing()||w instanceof Frame f&&(f.getExtendedState()&Frame.ICONIFIED)!=0)return;
            int split=split(getWidth()),wave=LoginArt.waveHeight(getHeight());
            repaint(split,0,getWidth()-split,getHeight());
            repaint(0,getHeight()-wave,split,wave);
        }
        private double seconds() {
            return (System.nanoTime()-born)/1e9;
        }
        @Override public void doLayout() {
            onResize.accept(getHeight());
            form.setBounds(0,0,split(getWidth()),getHeight());
        }
        @Override protected void paintComponent(Graphics raw) {
            int w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            Graphics2D g=(Graphics2D)raw.create();
            double sc=g.getTransform().getScaleX();
            int iw=(int)Math.ceil(w*sc),ih=(int)Math.ceil(h*sc);
            if(cache==null||cache.getWidth()!=iw||cache.getHeight()!=ih) {
                cache=new BufferedImage(iw,ih,BufferedImage.TYPE_INT_RGB);
                Graphics2D c=cache.createGraphics();
                c.scale(sc,sc);
                paintStill(c,w,h);
                c.dispose();
            }
            Graphics2D still=(Graphics2D)g.create();
            still.scale(1/sc,1/sc);
            still.drawImage(cache,0,0,null);
            still.dispose();
            double t=seconds();
            int split=split(w);
            Graphics2D hero=(Graphics2D)g.create();
            hero.translate(split,0);
            hero.clipRect(0,0,w-split,h);
            BufferedImage s=Hero.scene();
            if(s!=null) {
                if(bubble==null)bubble=LoginArt.bubbleColor(s);
                LoginArt.network(hero,LoginArt.photoBounds(w-split,h,s.getWidth(),s.getHeight()),bubble,t);
            }
            LoginArt.sunAndBirds(hero,w-split,h,t);
            hero.dispose();
            LoginArt.wave(g,w,h,split,t);
            g.dispose();
        }
        private static void paintStill(Graphics2D g,int w,int h) {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int split=split(w);
            g.setPaint(new GradientPaint(0,0,PANEL_TOP,0,h,PANEL_BOTTOM));
            g.fillRect(0,0,split,h);
            Graphics2D hero=(Graphics2D)g.create();
            hero.translate(split,0);
            hero.clipRect(0,0,w-split,h);
            Hero.paint(hero,w-split,h);
            hero.dispose();
        }
    }

    /** The still part of the red illustration on the right: photo scene and Rwandan flag ribbon. */
    private static final class Hero {
        private static BufferedImage scene,half;
        private static boolean loaded;

        static void paint(Graphics2D g,int pw,int ph) {
            float r=Math.max(pw,ph)*0.95f;
            g.setPaint(new RadialGradientPaint(new Point2D.Float(pw*0.5f,ph*0.70f),r,new float[] {0f,.28f,.6f,1f},
                    new Color[] {new Color(210,16,24),new Color(160,4,12),new Color(106,2,4),new Color(70,1,1)}));
            g.fillRect(0,0,pw,ph);
            BufferedImage s=scene();
            if(s!=null) {
                Rectangle2D b=LoginArt.photoBounds(pw,ph,s.getWidth(),s.getHeight());
                BufferedImage use=b.getWidth()/s.getWidth()<0.55&&half!=null?half:s;
                g.drawImage(use,(int)Math.round(b.getX()),(int)Math.round(b.getY()),(int)Math.round(b.getWidth()),(int)Math.round(b.getHeight()),null);
            }
            paintFlag(g,pw,ph);
        }
        static BufferedImage scene() {
            if(!loaded) {
                loaded=true;
                Image raw=Theme.customImage("login-hero");
                if(raw==null) {
                    try(java.io.InputStream in=LoginFrame.class.getResourceAsStream("/assets/login-hero.jpg")) {
                        if(in!=null)raw=javax.imageio.ImageIO.read(in);
                    }
                    catch(Exception ignored) {
                    }
                }
                if(raw instanceof BufferedImage b) {
                    scene=feather(b);
                    half=new BufferedImage(scene.getWidth()/2,scene.getHeight()/2,BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g=half.createGraphics();
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g.drawImage(scene,0,0,half.getWidth(),half.getHeight(),null);
                    g.dispose();
                }
            }
            return scene;
        }
        private static boolean flagPixel(int p) {
            int r=(p>>16)&255,g=(p>>8)&255,b=p&255;
            return g>r+20||b>r+20||(r>180&&g>140&&b<90);
        }
        private static double smooth(double e0,double e1,double x) {
            double t=Math.max(0,Math.min(1,(x-e0)/(e1-e0)));
            return t*t*(3-2*t);
        }
        /** Fades the photo's edges and removes its flag, so it blends into the painted background. */
        private static BufferedImage feather(BufferedImage src) {
            int w=src.getWidth(),h=src.getHeight();
            double f=w/1330.0;
            int[] px=src.getRGB(0,0,w,h,null,0,w);
            int[] low=new int[w];
            int search=(int)(h*0.49);
            for(int x=0;x<w;x++) {
                low[x]=-1;
                for(int y=0;y<search;y++)if(flagPixel(px[y*w+x]))low[x]=y;
            }
            int reach=(int)(40*f);
            int[] edge=new int[w];
            for(int x=0;x<w;x++) {
                int m=-1;
                for(int d=-reach;d<=reach;d++)if(x+d>=0&&x+d<w)m=Math.max(m,low[x+d]);
                edge[x]=m;
            }
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                double a=smooth(0,170*f,x)*smooth(0,170*f,w-x)*smooth(0,120*f,y)*smooth(0,150*f,h-y);
                if(edge[x]>=0)a*=smooth(edge[x]+30*f,edge[x]+110*f,y);
                px[y*w+x]=((int)Math.round(a*255)<<24)|(px[y*w+x]&0xFFFFFF);
            }
            BufferedImage out=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            out.setRGB(0,0,w,h,px,0,w);
            return out;
        }
        private static Shape band(double pw,double x0,double end) {
            double span=pw-x0;
            Path2D p=new Path2D.Double();
            p.moveTo(x0-4,-2);
            p.lineTo(x0,0);
            p.curveTo(x0+span*0.30,end*0.55,x0+span*0.62,end*0.95,pw+2,end);
            p.lineTo(pw+2,-2);
            p.closePath();
            return p;
        }
        private static void paintFlag(Graphics2D g0,int pw,int ph) {
            Graphics2D g=(Graphics2D)g0.create();
            double fh=Math.min(ph*0.30,pw*0.40);
            Shape green=band(pw,pw*0.255,fh),yellow=band(pw,pw*0.29,fh*0.76),blue=band(pw,pw*0.33,fh*0.50);
            for(int i=4;i>=1;i--) {
                g.setColor(new Color(40,0,0,22));
                g.fill(AffineTransform.getTranslateInstance(0,i*2.5).createTransformedShape(green));
            }
            g.setPaint(new GradientPaint((float)(pw*0.3),0,new Color(14,132,64),pw,(float)fh,new Color(0,98,46)));
            g.fill(green);
            g.setPaint(new LinearGradientPaint((float)(pw*0.3),0,pw,(float)(fh*0.6),new float[] {0f,.55f,1f},
                    new Color[] {new Color(244,196,0),new Color(255,226,18),new Color(250,208,0)}));
            g.fill(yellow);
            g.setPaint(new LinearGradientPaint((float)(pw*0.33),0,pw,(float)(fh*0.4),new float[] {0f,.5f,1f},
                    new Color[] {new Color(0,96,186),new Color(8,146,232),new Color(0,104,196)}));
            g.fill(blue);
            Graphics2D gloss=(Graphics2D)g.create();
            gloss.clip(yellow);
            gloss.setStroke(new BasicStroke((float)(fh*0.05)));
            gloss.setColor(new Color(255,255,210,42));
            gloss.draw(AffineTransform.getTranslateInstance(0,fh*0.06).createTransformedShape(band(pw,pw*0.29,fh*0.50)));
            gloss.dispose();
            // The sun and the birds circling it move: LoginArt paints them every frame.
            g.dispose();
        }
    }
}
