package campus.ui;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
public class AdminPanel extends JPanel {
    private static final String[] COLUMNS={"Status","Computer name","IPv4 address","Access","Hostname","MAC address","Campus app","Signed in","Last seen"};
    private static final int ACTION=3;
    private static final String[] FILTERS={"All","Requests","Approved","Blocked","Detected"};
    private static final int CARD_HEIGHT=720;
    private final MainFrame app;
    private JScrollPane scroller;
    private final DefaultTableModel model=new DefaultTableModel(COLUMNS,0){public boolean isCellEditable(int r,int c){return false;}};
    private final JTable table=new JTable(model);
    private final JLabel server=Theme.label("Server address: …",13,Theme.INK,true);
    private final JLabel install=Theme.label(" ",12,Theme.MUTED,false);
    private final JLabel scanStatus=Theme.label(" ",12,Theme.MUTED,false);
    private final Theme.Segmented filter=new Theme.Segmented(FILTERS);
    private final JButton scan=Theme.button("Scan network","radar",Theme.Style.PRIMARY);
    private final JTextField search=new Theme.HintField("Search by IP address, e.g. 192.168.1.25");
    private final JButton find=Theme.button("Find on network","search",Theme.Style.SECONDARY);
    private final JLabel searchNote=Theme.label(" ",12,Theme.MUTED,false);
    private String probed="";
    private final StatCard requestsCard=new StatCard("Access requests","clock",Theme.AMBER,Theme.AMBER_SOFT,1),
            approvedCard=new StatCard("Approved","shieldCheck",Theme.GREEN,Theme.GREEN_SOFT,2),
            blockedCard=new StatCard("Blocked","ban",Theme.RED,Theme.RED_SOFT,3),
            detectedCard=new StatCard("Detected on network","wifi",Theme.BLUE,Theme.BLUE_SOFT,4);
    private final javax.swing.Timer poll=new javax.swing.Timer(4000,e->{load();if(System.currentTimeMillis()-this.lastAutoScan>60_000)scan(false);});
    private long lastAutoScan;
    private String serverAddresses,downloadPort="",webAddress="",loginAddress="",downloadAddress="",httpPort="";
    private List<String[]> rows=List.of();
    private boolean loading;
    private record Data(List<String[]> state,List<String[]> devices,String error){}
    public AdminPanel(MainFrame app){
        super(new BorderLayout());
        this.app=app;
        setBackground(Theme.BG);
        Theme.Page page=new Theme.Page(null);
        page.setLayout(new BoxLayout(page,BoxLayout.Y_AXIS));
        page.setBorder(new EmptyBorder(24,28,28,28));
        JPanel top=new JPanel() {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        };
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top,BoxLayout.Y_AXIS));
        JPanel title=Theme.transparent(new BorderLayout(16,0));
        title.add(Theme.pageTitle("monitor","Network computers","Approve the computers that may use Campus Connect. Approval stays valid when the network changes."),BorderLayout.CENTER);
        JPanel scanBox=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,10,4));
        JButton refresh=Theme.button("Refresh","refresh",Theme.Style.SECONDARY);
        JButton accounts=Theme.button("User accounts","users",Theme.Style.SECONDARY);
        accounts.setToolTipText("See all user accounts and delete an account permanently");
        accounts.addActionListener(e->accounts());
        scanBox.add(accounts);
        scanBox.add(refresh);
        scanBox.add(scan);
        title.add(scanBox,BorderLayout.EAST);
        title.setAlignmentX(0);
        top.add(title);
        top.add(Box.createVerticalStrut(18));
        JPanel stats=Theme.transparent(new GridLayout(1,4,16,0));
        for(StatCard c:new StatCard[]{requestsCard,approvedCard,blockedCard,detectedCard})stats.add(c);
        stats.setAlignmentX(0);
        top.add(stats);
        top.add(Box.createVerticalStrut(16));
        Theme.RoundPanel info=new Theme.RoundPanel(new BorderLayout(14,0),new Color(240,249,255),16,new Color(186,230,253));
        info.setBorder(new EmptyBorder(12,14,12,14));
        JPanel tile=Theme.transparent(new BorderLayout());
        tile.add(Theme.iconTile("server",Theme.BLUE,Theme.WHITE,40),BorderLayout.NORTH);
        info.add(tile,BorderLayout.WEST);
        JPanel infoText=Theme.transparent(null);
        infoText.setLayout(new BoxLayout(infoText,BoxLayout.Y_AXIS));
        for(JLabel l:new JLabel[]{server,install,scanStatus}){l.setAlignmentX(0);infoText.add(l);infoText.add(Box.createVerticalStrut(3));}
        info.add(infoText,BorderLayout.CENTER);
        info.setAlignmentX(0);
        top.add(info);
        top.add(Box.createVerticalStrut(18));
        top.setAlignmentX(0);
        page.add(top);

        Theme.RoundPanel card=Theme.card(new BorderLayout(0,14));
        card.setBorder(new EmptyBorder(18,20,14,20));
        JPanel bar=Theme.transparent(new BorderLayout(12,0));
        JPanel left=Theme.transparent(new FlowLayout(FlowLayout.LEFT,0,0));
        left.add(filter);
        bar.add(left,BorderLayout.WEST);
        JPanel buttons=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,8,0));
        JButton approve=Theme.button("Approve","check",Theme.Style.SUCCESS),block=Theme.button("Block","ban",Theme.Style.DANGER),remove=Theme.button("Remove","trash",Theme.Style.SECONDARY),
                rename=Theme.button("Rename","edit",Theme.Style.SECONDARY),add=Theme.button("Add by IP","plus",Theme.Style.SECONDARY);
        approve.setToolTipText("Give the selected computers access");
        add.setToolTipText("Approve a computer by its IPv4 address");
        for(JButton b:new JButton[]{approve,block,remove,rename,add})buttons.add(b);
        bar.add(buttons,BorderLayout.EAST);
        JPanel head=Theme.transparent(null);
        head.setLayout(new BoxLayout(head,BoxLayout.Y_AXIS));
        bar.setAlignmentX(0);
        head.add(bar);
        head.add(Box.createVerticalStrut(12));
        JPanel searchRow=Theme.transparent(new BorderLayout(10,0));
        Theme.field(search);
        search.setToolTipText("Type an IP address, or part of one (for example 192.168.1.), to show only matching computers");
        search.setPreferredSize(new Dimension(360,40));
        find.setToolTipText("Look for a computer at this IP address, also one the network scan missed");
        find.setEnabled(false);
        JPanel searchBox=Theme.transparent(new FlowLayout(FlowLayout.LEFT,0,0));
        searchBox.add(search);
        searchBox.add(Box.createHorizontalStrut(10));
        searchBox.add(find);
        searchRow.add(searchBox,BorderLayout.WEST);
        JPanel noteBox=Theme.transparent(new GridBagLayout());
        GridBagConstraints ng=new GridBagConstraints();
        ng.anchor=GridBagConstraints.WEST;
        ng.weightx=1;
        ng.fill=GridBagConstraints.HORIZONTAL;
        noteBox.add(searchNote,ng);
        searchRow.add(noteBox,BorderLayout.CENTER);
        searchRow.setAlignmentX(0);
        head.add(searchRow);
        card.add(head,BorderLayout.NORTH);
        Theme.table(table);
        table.setRowHeight(50);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setDefaultRenderer(Object.class,new StatusRenderer());
        int[] widths={150,180,140,100,150,140,100,120,120};
        for(int i=0;i<widths.length;i++)table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        JPanel tableBox=Theme.panel(new BorderLayout(),Theme.WHITE);
        tableBox.setBorder(BorderFactory.createMatteBorder(1,0,0,0,Theme.LINE));
        tableBox.add(table.getTableHeader(),BorderLayout.NORTH);
        tableBox.add(table,BorderLayout.CENTER);
        card.add(tableBox,BorderLayout.CENTER);
        JPanel cardHolder=new JPanel(new BorderLayout()) {
            @Override public Dimension getPreferredSize() {
                Dimension d=super.getPreferredSize();
                JViewport v=(JViewport)SwingUtilities.getAncestorOfClass(JViewport.class,this);
                int rest=v==null?0:v.getHeight()-top.getPreferredSize().height-page.getInsets().top-page.getInsets().bottom;
                return new Dimension(d.width,Math.max(d.height,Math.max(CARD_HEIGHT,rest)));
            }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        };
        cardHolder.setOpaque(false);
        cardHolder.add(card);
        cardHolder.setAlignmentX(0);
        page.add(cardHolder);
        page.add(Box.createVerticalGlue());
        scroller=page.scroller();
        scroller.getViewport().addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { page.revalidate(); }
        });
        add(scroller,BorderLayout.CENTER);
        table.addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent e){
            int row=table.rowAtPoint(e.getPoint());
            if(row<0||row>=keys.size()||table.columnAtPoint(e.getPoint())!=ACTION)return;
            String[] r=row(keys.get(row));if(r!=null)act(r);}});
        table.addMouseMotionListener(new MouseMotionAdapter(){@Override public void mouseMoved(MouseEvent e){
            int row=table.rowAtPoint(e.getPoint());
            boolean button=row>=0&&table.columnAtPoint(e.getPoint())==ACTION&&!String.valueOf(model.getValueAt(row,ACTION)).isEmpty();
            table.setCursor(Cursor.getPredefinedCursor(button?Cursor.HAND_CURSOR:Cursor.DEFAULT_CURSOR));}});
        refresh.addActionListener(e->load());
        scan.addActionListener(e->scan(true));
        filter.onChange(i->draw());
        approve.addActionListener(e->approve());
        block.addActionListener(e->change("DEVICE_BLOCK","Block","Blocked computers are disconnected and can no longer use Campus Connect."));
        remove.addActionListener(e->change("DEVICE_REMOVE","Remove","Removed computers are disconnected. If they run Campus Connect again they will ask for access again."));
        rename.addActionListener(e->rename());
        add.addActionListener(e->addAddress());
        search.getDocument().addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e){searched();}
            public void removeUpdate(DocumentEvent e){searched();}
            public void changedUpdate(DocumentEvent e){searched();}
        });
        search.addActionListener(e->{if(find.isEnabled())find();});
        search.addKeyListener(new KeyAdapter(){@Override public void keyPressed(KeyEvent e){if(e.getKeyCode()==KeyEvent.VK_ESCAPE)search.setText("");}});
        find.addActionListener(e->find());
    }
    private String query(){return search.getText().trim();}
    private static boolean ipv4(String a){return a.matches("(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}");}
    private void searched(){
        if(!query().equals(probed))probed="";
        draw();
    }
    /** Asks the server to look for a computer at the typed IP address; one that answers is added to the list. */
    private void find(){
        String ip=query();
        if(!ipv4(ip)){note("Type a complete IPv4 address, for example 192.168.1.25, then click Find on network.",Theme.AMBER);return;}
        find.setEnabled(false);
        find.setText("Searching…");
        note("Looking for a computer at "+ip+"…",Theme.MUTED);
        app.job(()->app.client.request("DEVICE_PROBE",ip),v->{
            find.setText("Find on network");
            String[] r=v.isEmpty()?new String[0]:v.get(0);
            probed=ip;
            if(r.length>=5&&r[0].equals("1")){
                if(filter.selected()!=0)filter.select(0);
                note(r[4]+(r[2].isEmpty()?"":"  Name: "+r[2]+".")+(r[3].isEmpty()?"":"  MAC: "+r[3]+".")+"  Click Add to give it access.",Theme.GREEN);
            }
            else note((r.length>=5?r[4]:"No computer answered at "+ip+".")+"  You can still approve this address with Add by IP.",Theme.RED);
            load();
        });
    }
    private void note(String text,Color color){searchNote.setText(text);searchNote.setForeground(color);searchNote.setToolTipText(text);}
    private boolean matches(String[] r,String q){
        if(q.isEmpty())return true;
        String l=q.toLowerCase(Locale.ROOT);
        if(r[1].contains(q))return true;
        return !l.matches("[0-9.]+")&&(name(r).toLowerCase(Locale.ROOT).contains(l)||r[4].toLowerCase(Locale.ROOT).contains(l)||r[5].toLowerCase(Locale.ROOT).contains(l));
    }
    void setActive(boolean on){if(on){if(!poll.isRunning())poll.start();load();scan(false);}else poll.stop();}
    void scan(boolean force){lastAutoScan=System.currentTimeMillis();scan.setEnabled(false);app.job(()->app.client.request("SCAN",force?"force":"auto"),v->{scan.setEnabled(true);if(v.isEmpty()||v.get(0).length==0)return;if(v.get(0)[0].equals("STARTED"))scanStatus.setText("Scanning the local network… results appear automatically.");load();});}
    void load(){if(loading)return;loading=true;
        app.job(()->{try{return new Data(app.client.request("NET_STATE"),app.client.request("DEVICES"),null);}
            catch(Exception e){if(!app.client.connected())throw e;return new Data(List.of(),List.of(),e.getMessage());}},
            d->{loading=false;if(d.error!=null)scanStatus.setText("Could not load the computer list: "+d.error);else show(d);});}
    private void show(Data d){
        if(!d.state.isEmpty()&&d.state.get(0).length>=5){String[] s=d.state.get(0);
            webAddress=s.length>6?s[6]:"";
            loginAddress=s.length>7?s[7]:"";
            downloadAddress=s.length>8?s[8]:"";
            httpPort=s.length>9?s[9]:"";
            downloadPort=s.length>5?s[5]:"";
            serverAddresses=serverAddresses==null?s[2]:serverAddresses;
            String installAt=installAddress();
            server.setText("This computer is the server  ·  "+(s[2].isEmpty()?"no network connection":s[2])+"  ·  port "+s[3]);
            String ipWeb=ipWebAddress();
            if(!loginAddress.isEmpty()||!downloadAddress.isEmpty())
                install.setText("Client computers:  sign in at  "+(loginAddress.isEmpty()?ipWeb:loginAddress)+"   ·   desktop app at  "+(downloadAddress.isEmpty()?installAt:downloadAddress)
                    +(ipWeb.isEmpty()?"":"   ·   without the names:  "+ipWeb+"  and  "+ipWeb+"/download"));
            else install.setText(installAt.isEmpty()&&webAddress.isEmpty()?"Client computers find this server automatically.":
                "Client computers install Campus Connect once from  "+(installAt.isEmpty()?"—":installAt)+(webAddress.isEmpty()?"":"   ·   browser version:  "+webAddress));
            install.setToolTipText(install.getText());
            scanStatus.setText((s[0].equals("1")&&!s[1].startsWith("Scanning")?"Scanning…  ":"")+s[1]+(s[4].isEmpty()?"":"  (last scan "+s[4]+")"));
            scan.setEnabled(!s[0].equals("1"));
            scan.setText(s[0].equals("1")?"Scanning…":"Scan network");
            if(serverAddresses!=null&&!serverAddresses.equals(s[2])&&!s[2].isEmpty())scan(true);
            serverAddresses=s[2];}
        rows=d.devices;draw();}
    private final List<String> keys=new ArrayList<>();
    private void draw(){
        Set<String> selected=selectedKeys();
        int f=filter.selected();
        model.setRowCount(0);
        keys.clear();
        String q=query();
        for(String[] r:rows){
            String st=r[3];
            if(f==1&&!st.equals("PENDING")||f==2&&!(st.equals("APPROVED")||st.equals("SERVER"))||f==3&&!st.equals("BLOCKED")||f==4&&!st.equals("DETECTED"))continue;
            if(!matches(r,q))continue;
            keys.add(r[0]);
            model.addRow(new Object[]{label(st),name(r),r[1].isEmpty()?"—":r[1],action(st),r[4].isEmpty()?"—":r[4],r[5].isEmpty()?"—":r[5],r[6].equals("1")?"Running":"—",r[7].isEmpty()?"—":r[7],r[8].isEmpty()?"—":r[8]});
        }
        for(int i=0;i<keys.size();i++)if(selected.contains(keys.get(i)))table.addRowSelectionInterval(i,i);
        find.setEnabled(ipv4(q)&&!find.getText().startsWith("Searching"));
        if(!q.equals(probed)||probed.isEmpty()){
            if(q.isEmpty())note(" ",Theme.MUTED);
            else if(keys.isEmpty())note(ipv4(q)?"No computer with this IP address in the list. Click Find on network to look for it.":"No computer matches \""+q+"\""+(f==0?".":" in this filter."),Theme.AMBER);
            else note(keys.size()+" computer"+(keys.size()==1?"":"s")+" match"+(keys.size()==1?"es":"")+" \""+q+"\""+(ipv4(q)?".":". Type the full address to look for a computer the scan missed."),Theme.MUTED);
        }
        long requests=count("PENDING");
        requestsCard.set(requests,requests==0?"Nobody is waiting":"Waiting for your approval");
        approvedCard.set(count("APPROVED"),"Can use Campus Connect");
        blockedCard.set(count("BLOCKED"),"Refused access");
        detectedCard.set(count("DETECTED"),"Found by the network scan");
        filter.setText(1,requests==0?"Requests":"Requests ("+requests+")");
        app.adminRequests((int)requests);
    }
    private long count(String status){return rows.stream().filter(r->r[3].equals(status)).count();}
    private static String action(String status){return switch(status){case "PENDING","DETECTED"->"Add";case "BLOCKED"->"Unblock";case "APPROVED"->"Block";default->"";};}
    private void act(String[] r){
        switch(r[3]){
            case "PENDING","DETECTED","BLOCKED"->approveAll(List.<String[]>of(r));
            case "APPROVED"->{if(Dialogs.confirm(this,"Block computer","Block "+names(List.<String[]>of(r))+"?\nBlocked computers are disconnected and can no longer use Campus Connect.","Block",true))
                app.job(()->app.client.request("DEVICE_BLOCK",r[0]),v->load());}
            default->{}
        }
    }
    private void approveAll(List<String[]> chosen){
        app.job(()->{for(String[] r:chosen)app.client.request("DEVICE_APPROVE",r[0],"");return chosen.size();},n->{
            List<String[]> notRunning=new ArrayList<>();for(String[] r:chosen)if(!r[6].equals("1"))notRunning.add(r);
            scanStatus.setText(names(chosen)+" approved."+(notRunning.size()<chosen.size()?" The sign-in window opens on the approved computer automatically within a few seconds.":""));
            load();
            if(!notRunning.isEmpty()){
                String one=notRunning.size()==1?"that computer":"those computers",installAt=installAddress();
                Dialogs.success(this,"Computer approved",names(notRunning)+" "+(notRunning.size()==1?"is":"are")+" approved.\n\n"
                    +"Campus Connect is not installed or not running on "+one+" yet, so no window can open there now.\n\n"
                    +(installAt.isEmpty()?"Copy Campus Connect to it once (for example on a USB stick) and start it.\n"
                        :"Do this once on "+one+": open  "+installAt+"  in a web browser and click Download Campus Connect "
                            +"(one file; Java and everything else is included, no internet needed).\n")
                    +"From then on Campus Connect starts with Windows, finds this server by itself (even after a network change), "
                    +"and opens its sign-in window automatically as soon as a computer is approved."
                    +(webAddress.isEmpty()?"":"\n\nWithout installing anything: open  "+webAddress+"  in a web browser."));
            }
        });
    }
    /** The browser version at the server's IP address, which works without the names (no DNS needed). */
    private String ipWebAddress(){
        String first=serverAddresses==null||serverAddresses.isEmpty()?"":serverAddresses.split(",")[0].trim();
        if(first.isEmpty()||httpPort.isEmpty())return "";
        return "http://"+first+(httpPort.equals("80")?"":":"+httpPort);
    }
    private String installAddress(){
        if(!downloadAddress.isEmpty())return downloadAddress;
        String ipWeb=ipWebAddress();
        if(!ipWeb.isEmpty())return ipWeb+"/download";
        if(downloadPort.isEmpty())return "";
        if(webAddress.startsWith("http://"))return webAddress+"/install";
        String first=serverAddresses==null||serverAddresses.isEmpty()?"":serverAddresses.split(",")[0].trim();
        return first.isEmpty()?"":"http://"+first+":"+downloadPort;
    }
    private static String name(String[] r){return !r[2].isEmpty()?r[2]:!r[4].isEmpty()?r[4]:"—";}
    private static String label(String status){return switch(status){case "PENDING"->"Access request";case "APPROVED"->"Approved";case "BLOCKED"->"Blocked";case "SERVER"->"This server";default->"Detected";};}
    private Set<String> selectedKeys(){Set<String> s=new LinkedHashSet<>();for(int r:table.getSelectedRows())if(r<keys.size())s.add(keys.get(r));return s;}
    private String[] row(String key){for(String[] r:rows)if(r[0].equals(key))return r;return null;}
    private List<String[]> choose(){
        List<String[]> chosen=new ArrayList<>();
        for(String key:selectedKeys()){String[] r=row(key);if(r!=null&&!r[3].equals("SERVER"))chosen.add(r);}
        if(chosen.isEmpty())Dialogs.info(this,"Network computers","Select one or more computers in the table first (not the server itself).\nHold Ctrl to select several.");
        return chosen;
    }
    private static String names(List<String[]> chosen){List<String> n=new ArrayList<>();for(String[] r:chosen)n.add(name(r)+(r[1].isEmpty()?"":" ("+r[1]+")"));return String.join(", ",n);}
    private void approve(){List<String[]> chosen=choose();if(!chosen.isEmpty())approveAll(chosen);}
    private void change(String command,String verb,String explanation){List<String[]> chosen=choose();if(chosen.isEmpty())return;
        if(!Dialogs.confirm(this,verb+" computer",verb+" "+names(chosen)+"?\n"+explanation,verb,true))return;
        app.job(()->{for(String[] r:chosen)app.client.request(command,r[0]);return chosen.size();},n->load());}
    private void rename(){List<String[]> chosen=choose();if(chosen.size()!=1){if(chosen.size()>1)Dialogs.info(this,"Rename computer","Select only one computer to rename.");return;}
        String[] r=chosen.get(0);if(!r[0].startsWith("#")){Dialogs.info(this,"Rename computer","Approve or block this computer first, then rename it.");return;}
        JTextField field=new JTextField(r[2]);
        Form f=new Form(1).field("Computer name",true,field,r[1].isEmpty()?"Shown in this list and on the dashboard.":"Computer at "+r[1]+".");
        SwingUtilities.invokeLater(field::requestFocusInWindow);
        if(!Dialogs.form(this,"edit","Rename computer",name(r),f,"Save",()->field.getText().isBlank()?"Enter a name.":field.getText().trim().length()>100?"Use up to 100 characters.":null))return;
        String name=field.getText().trim();
        app.job(()->app.client.request("DEVICE_RENAME",r[0],name),v->load());}
    /** Lists every user account; the administrator can delete one permanently. */
    private void accounts(){app.job(()->app.client.request("USERS"),this::accounts);}
    private void accounts(List<String[]> users){
        DefaultTableModel m=new DefaultTableModel(new String[]{"Name","Username","Role","Status","Last seen"},0){public boolean isCellEditable(int r,int c){return false;}};
        for(String[] u:users)m.addRow(new Object[]{u[2],"@"+u[1],u[3],u[5].equals("1")?"Online":"Offline",u[4].isEmpty()?"\u2014":u[4]});
        JTable list=new JTable(m);
        Theme.table(list);
        list.setRowHeight(40);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane scroll=Theme.scroll(list);
        scroll.setPreferredSize(new Dimension(680,380));
        String count=users.size()+" account"+(users.size()==1?"":"s")+". Select one and click Delete account to remove it permanently.";
        if(Dialogs.panel(this,"users","User accounts",count,scroll,"Close","Delete account")!=1)return;
        int row=list.getSelectedRow();
        if(row<0){Dialogs.info(this,"Delete account","Select an account in the list first.");accounts(users);return;}
        String[] u=users.get(row);
        if(u[0].equals(String.valueOf(app.user.id()))){Dialogs.info(this,"Delete account","You cannot delete the account you are signed in with.");accounts(users);return;}
        String who=u[2]+" (@"+u[1]+", "+u[3]+")";
        if(!Dialogs.confirm(this,"Delete account","Delete the account of "+who+" permanently?\n\n"
                +"The account is removed from Campus Connect immediately, with all its messages, emails and group memberships.\n"
                +(u[5].equals("1")?"This user is signed in now and is signed out at once.\n":"")
                +"This cannot be undone.","Delete permanently",true)){accounts(users);return;}
        app.job(()->app.client.request("USER_DELETE",u[0]),v->{
            Dialogs.success(this,"Account deleted","The account of "+who+" has been deleted permanently.");
            accounts();
        });
    }
    private void addAddress(){
        JTextField ip=new Theme.HintField("e.g. 192.168.1.25"),name=new Theme.HintField("e.g. Library PC 3");
        Form f=new Form(2)
            .field("IPv4 address",true,ip,"The client computer's address on this network.")
            .field("Computer name",false,name,"Optional; shown in the list.");
        SwingUtilities.invokeLater(ip::requestFocusInWindow);
        if(!Dialogs.form(this,"plus","Approve a computer by IP address","Useful for a computer the network scan does not find",f,"Approve",()->{
            String a=ip.getText().trim();
            if(!a.matches("(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}"))return "Enter a valid IPv4 address, for example 192.168.1.25.";
            return name.getText().trim().length()>100?"The name can have up to 100 characters.":null;}))return;
        String address=ip.getText().trim(),label=name.getText().trim();
        app.job(()->app.client.request("DEVICE_APPROVE",address,label),v->load());}

    private final class StatCard extends Theme.RoundPanel {
        private final JLabel value=Theme.heading("0",24),note=Theme.label(" ",12,Theme.MUTED,false);
        StatCard(String caption,String icon,Color fg,Color bg,int filterIndex){
            super(new BorderLayout(14,0),Theme.WHITE,16,Theme.LINE);
            shadow=true;
            setBorder(new EmptyBorder(14,16,16,14));
            add(Theme.iconTile(icon,fg,bg,44),BorderLayout.WEST);
            JPanel words=Theme.transparent(null);
            words.setLayout(new BoxLayout(words,BoxLayout.Y_AXIS));
            JLabel cap=Theme.label(caption.toUpperCase(Locale.ROOT),11,Theme.MUTED,true);
            for(JComponent c:new JComponent[]{cap,value,note}){c.setAlignmentX(0);words.add(c);}
            add(words,BorderLayout.CENTER);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("Show only these computers");
            addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent e){filter.select(filter.selected()==filterIndex?0:filterIndex);draw();}});
        }
        void set(long n,String text){value.setText(Long.toString(n));note.setText(text);}
    }

    private static class StatusRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t,Object v,boolean sel,boolean focus,int row,int col){
            String s=String.valueOf(v);
            Color bg=sel?Theme.RED_SOFT:Theme.WHITE;
            if(col==0||col==ACTION||col==6&&s.equals("Running")){
                JPanel cell=new JPanel(new GridBagLayout());
                cell.setBackground(bg);
                if(s.isEmpty())return cell;
                GridBagConstraints g=new GridBagConstraints();
                g.anchor=col==ACTION?GridBagConstraints.CENTER:GridBagConstraints.WEST;
                g.weightx=1;
                g.insets=new Insets(0,col==ACTION?0:12,0,0);
                JLabel pill;
                if(col==ACTION){
                    boolean danger=s.equals("Block");
                    pill=Theme.pill(s,danger?Theme.RED:Theme.WHITE,danger?Theme.WHITE:Theme.GREEN);
                    pill.setFont(Theme.font(12,true));
                    pill.setIcon(Icons.of(danger?"ban":s.equals("Unblock")?"refresh":"check",13,danger?Theme.RED:Theme.WHITE));
                    pill.setIconTextGap(5);
                    pill.setBorder(new EmptyBorder(5,11,5,12));
                    cell.setToolTipText(s.equals("Add")?"Give this computer access to Campus Connect":s.equals("Unblock")?"Give this computer access again":"Disconnect this computer and refuse it");
                }
                else if(col==6)pill=Theme.pill("Running",Theme.GREEN,Theme.GREEN_SOFT);
                else{
                    Color fg=s.contains("request")?Theme.AMBER:s.equals("Approved")?Theme.GREEN:s.equals("Blocked")?Theme.RED:s.contains("server")?Theme.BLUE:Theme.MUTED;
                    Color soft=s.contains("request")?Theme.AMBER_SOFT:s.equals("Approved")?Theme.GREEN_SOFT:s.equals("Blocked")?Theme.RED_SOFT:s.contains("server")?Theme.BLUE_SOFT:Theme.HOVER;
                    pill=Theme.pill("● "+s,fg,soft);
                }
                cell.add(pill,g);
                return cell;
            }
            super.getTableCellRendererComponent(t,v,sel,false,row,col);
            setBackground(bg);
            setBorder(new EmptyBorder(0,14,0,14));
            setHorizontalAlignment(LEFT);
            setFont(Theme.fit(Theme.font(13,col==1||col==2),s));
            setForeground(s.equals("—")?Theme.FAINT:col==8?Theme.MUTED:Theme.INK);
            return this;
        }
    }
}
