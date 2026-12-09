package campus.ui;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
public class ChatPanel extends JPanel {
    private static final int BUBBLE_RADIUS = 24;
    private static final int CONTACT_RADIUS = 20;
    private static final int INPUT_RADIUS = 22;
    record Target(boolean group,String id,String name) {
        String kind() {
            return group?"G":"P";
        }
    }
    private record Contact(Target target,String detail,int unread,boolean online) {
    }
    private final MainFrame app;
    private final DefaultListModel<Contact> model=new DefaultListModel<>();
    private final JList<Contact> list=new JList<>(model);
    private final JTextField search=new Theme.HintField("Search chats or contacts");
    private final JPanel messages=new ChatWallpaper();
    private final JScrollPane scroll=Theme.scroll(messages);
    private final JLabel heading=Theme.label("Select a conversation",19,Theme.INK,true),sub=Theme.label("Private messages and group conversations",12,Theme.MUTED,false),attach=Theme.label("",12,Theme.MUTED,false);
    private final JTextArea input=new Theme.HintArea("Type a message",2,20);
    private final JButton send=Theme.button("Send","send",Theme.Style.PRIMARY),attachment=Theme.iconButton("image","Attach a photo"),manage=Theme.button("Members","users",Theme.Style.SECONDARY),older=Theme.button("Load earlier messages","clock",Theme.Style.GHOST);
    private final JButton call=Theme.button("Call","phone",Theme.Style.SECONDARY);
    private final Theme.Segmented filters=new Theme.Segmented("All","Unread","Groups");
    private String headName="";
    private boolean headGroup;
    private final JComponent headAvatar=new JComponent() {
        {
            setPreferredSize(new Dimension(44,44));
        }
        @Override protected void paintComponent(Graphics raw) {
            if(selected==null) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.RED_SOFT);
                g.fillRoundRect(0,0,44,44,22,22);
                g.dispose();
                Icons.paint((Graphics2D)raw,"chatDots",Theme.RED,22,22,22);
            }
            else if(headGroup) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.RED_SOFT);
                g.fillRoundRect(0,0,44,44,22,22);
                g.dispose();
                Icons.paint((Graphics2D)raw,"group",Theme.RED,22,22,22);
            }
            else Theme.paintAvatar((Graphics2D)raw,headName,0,0,44);
        }
    };
    private List<String[]> people=List.of(),groups=List.of(),latest=List.of();
    private final TreeMap<Long,String[]> history=new TreeMap<>();
    private final Set<String> readRequested=new HashSet<>();
    private final Set<Long> animatedMessages = new HashSet<>();
    private final Map<Long,JPanel> visibleBubbles = new HashMap<>();
    private final javax.swing.Timer readTimer = new javax.swing.Timer(140, e -> ackVisible());
    private boolean animateNext = false;
    private Target selected;
    private String filter="All",imageName="",imageData="",lastSignature="";
    private boolean rebuilding,more=true,loadingEarlier,sending;
    private Long firstUnread;
    public ChatPanel(MainFrame app) {
        super(new BorderLayout(18,0));
        this.app=app;
        setBackground(Theme.BG);
        Theme.RoundPanel left=Theme.card(new BorderLayout());
        left.setPreferredSize(new Dimension(340,500));
        left.setBorder(new EmptyBorder(4,4,10,4));
        JPanel controls=Theme.transparent(null);
        controls.setLayout(new BoxLayout(controls,BoxLayout.Y_AXIS));
        controls.setBorder(new EmptyBorder(16,14,8,14));
        JPanel h=Theme.transparent(new BorderLayout(8,0));
        h.add(Theme.cardTitle("Chats",null,"People and group conversations"),BorderLayout.CENTER);
        JButton create=Theme.button("Group","plus",Theme.Style.SOFT);
        create.setToolTipText("Create a group conversation");
        create.addActionListener(e->createGroup());
        JPanel c=Theme.transparent(new GridBagLayout());
        c.add(create);
        h.add(c,BorderLayout.EAST);
        h.setAlignmentX(0);
        h.setMaximumSize(new Dimension(Integer.MAX_VALUE,50));
        controls.add(h);
        controls.add(Box.createVerticalStrut(14));
        Theme.field(search);
        search.setToolTipText("Search contacts and groups");
        search.setAlignmentX(0);
        search.setMaximumSize(new Dimension(Integer.MAX_VALUE,44));
        controls.add(search);
        controls.add(Box.createVerticalStrut(12));
        filters.onChange(i-> {
            filter=new String[] {"All","Unread","Groups"}[i];
            rebuild();
        });
        filters.setAlignmentX(0);
        controls.add(filters);
        left.add(controls,BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(70);
        list.setOpaque(false);
        list.setCellRenderer(new ContactRenderer());
        list.addListSelectionListener(e-> {
            if(!e.getValueIsAdjusting()&&!rebuilding&&list.getSelectedValue()!=null)select(list.getSelectedValue().target);
        }
        );
        JScrollPane listScroll=Theme.scroll(list);
        listScroll.setBorder(null);
        listScroll.setOpaque(false);
        listScroll.getViewport().setOpaque(false);
        left.add(listScroll,BorderLayout.CENTER);
        add(left,BorderLayout.WEST);
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                rebuild();
            }
            public void removeUpdate(DocumentEvent e) {
                rebuild();
            }
            public void changedUpdate(DocumentEvent e) {
                rebuild();
            }
        }
        );
        Theme.RoundPanel right=Theme.card(new BorderLayout());
        right.setBorder(new EmptyBorder(2,2,6,2));
        setBorder(new EmptyBorder(20,24,24,24));
        JPanel head=Theme.transparent(new BorderLayout(12,0));
        head.setBorder(new CompoundBorder(new MatteBorder(0,0,1,0,Theme.LINE),new EmptyBorder(14,18,14,18)));
        head.add(headAvatar,BorderLayout.WEST);
        JPanel names=Theme.transparent(new GridLayout(2,1,0,2));
        names.add(heading);
        names.add(sub);
        head.add(names,BorderLayout.CENTER);
        manage.setVisible(false);
        manage.addActionListener(e->manageGroup());
        JPanel tools=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,8,2));tools.add(manage);tools.add(call);head.add(tools,BorderLayout.EAST);
        call.setEnabled(false);call.addActionListener(e->{JPopupMenu menu=new JPopupMenu();JMenuItem voice=new JMenuItem("Voice call",Icons.of("phone",16,Theme.GREEN)),video=new JMenuItem("Video call",Icons.of("video",16,Theme.BLUE));voice.addActionListener(x->app.calls.start(selected,"VOICE"));video.addActionListener(x->app.calls.start(selected,"VIDEO"));menu.add(voice);menu.add(video);menu.show(call,0,call.getHeight());});
        right.add(head,BorderLayout.NORTH);
        messages.setBorder(new EmptyBorder(18,18,18,18));
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        readTimer.setRepeats(false);
        scroll.getViewport().addChangeListener(e -> { if (app.readingChats()) readTimer.restart(); });
        right.add(scroll,BorderLayout.CENTER);
        older.addActionListener(e->loadEarlier());
        JPanel composer=Theme.transparent(new BorderLayout(10,0));
        composer.setBorder(new CompoundBorder(new MatteBorder(1,0,0,0,Theme.LINE),new EmptyBorder(12,14,8,14)));
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setBorder(new EmptyBorder(9,10,9,10));
        input.setOpaque(false);
        JPanel entry=new Theme.RoundPanel(new BorderLayout(),Theme.SURFACE,INPUT_RADIUS,Theme.LINE);
        entry.setBorder(new EmptyBorder(3,8,3,8));
        JScrollPane inputScroll=Theme.scroll(input);
        inputScroll.setOpaque(false);
        inputScroll.getViewport().setOpaque(false);
        entry.add(inputScroll,BorderLayout.CENTER);
        entry.add(attach,BorderLayout.SOUTH);
        attach.setForeground(Theme.RED);
        attach.setBorder(new EmptyBorder(0,10,4,0));
        JPanel attachBox=Theme.transparent(new GridBagLayout());
        attachBox.add(attachment);
        composer.add(attachBox,BorderLayout.WEST);
        composer.add(entry,BorderLayout.CENTER);
        JPanel sendBox=Theme.transparent(new GridBagLayout());
        send.setPreferredSize(new Dimension(104,42));
        sendBox.add(send);
        composer.add(sendBox,BorderLayout.EAST);
        right.add(composer,BorderLayout.SOUTH);
        add(right,BorderLayout.CENTER);
        send.addActionListener(e->send());
        attachment.addActionListener(e->attach());
        input.getInputMap().put(KeyStroke.getKeyStroke("ENTER"),"send");
        input.getActionMap().put("send",new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                send();
            }
        }
        );
        input.getInputMap().put(KeyStroke.getKeyStroke("shift ENTER"),"insert-break");
        setComposer(false);
        render(true);
    }
    Target target() {
        return selected;
    }
    void open(Target t) {
        if(!filter.equals("All")||!search.getText().isEmpty()){filter="All";filters.select(0);search.setText("");}
        select(t);
        rebuild();
    }
    long knownThrough() {
        return history.isEmpty()?0:history.lastKey();
    }
    private void setComposer(boolean enabled) {
        call.setEnabled(enabled);
        input.setEnabled(enabled);
        send.setEnabled(enabled&&!sending);
        attachment.setEnabled(enabled&&!sending);
    }
    void updateLists(List<String[]> p,List<String[]> g) {
        people=p;
        groups=g;
        if(selected!=null) {
            List<String[]> source=selected.group?g:p;
            var item=source.stream().filter(r->r[0].equals(selected.id)).findFirst();
            if(item.isEmpty()) {
                selected=null;
                history.clear();
                latest=List.of();
                heading.setText("Select a conversation");
                sub.setText("Private messages and group conversations");
                headAvatar.repaint();
                manage.setVisible(false);
                setComposer(false);
                render(true);
            }
            else {
                String[] r=item.get();
                sub.setText(selected.group?r[3]+" members":(r[6].equals("1")?"● Online":r[5].isEmpty()?"Offline":"Last seen "+r[5])+"  ·  "+r[2]);
                sub.setForeground(!selected.group&&r[6].equals("1")?Theme.GREEN:Theme.MUTED);
            }
        }
        rebuild();
    }
    private void rebuild() {
        rebuilding=true;
        model.clear();
        String q=search.getText().trim().toLowerCase(Locale.ROOT);
        if(!filter.equals("Groups"))for(String[] r:people) {
            int n=Integer.parseInt(r[4]);
            if((!filter.equals("Unread")||n>0)&&(r[1]+" "+r[3]).toLowerCase(Locale.ROOT).contains(q))model.addElement(new Contact(new Target(false,r[0],r[1]),r[6].equals("1")?"Online · "+r[2]:"Offline · "+r[2],n,r[6].equals("1")));
        }
        for(String[] r:groups) {
            int n=Integer.parseInt(r[4]);
            if((!filter.equals("Unread")||n>0)&&r[1].toLowerCase(Locale.ROOT).contains(q))model.addElement(new Contact(new Target(true,r[0],r[1]),r[3]+" members",n,false));
        }
        for(int i=0;i<model.size();i++)if(Objects.equals(model.get(i).target,selected)) {
            list.setSelectedIndex(i);
            break;
        }
        rebuilding=false;
    }
    private void select(Target t) {
        if(Objects.equals(selected,t))return;
        selected=t;
        history.clear();
        latest=List.of();
        readRequested.clear();
        animatedMessages.clear();
        animateNext = true;
        firstUnread=null;
        more=true;
        lastSignature="";
        imageData="";
        imageName="";
        attach.setText("");
        input.setText("");
        heading.setText(t.name);
        headName=t.name;
        headGroup=t.group;
        headAvatar.repaint();
        sub.setText("Loading conversation...");
        manage.setVisible(t.group);
        setComposer(true);
        render(true);
        app.refresh();
    }
    void updateHistory(List<String[]> rows) {
        StringBuilder sig=new StringBuilder();
        for(String[] r:rows)sig.append(r[0]).append(':').append(r[7]).append(';');
        if(firstUnread==null)for(String[] r:rows)if(r.length>8&&r[8].equals("0")&&!r[1].equals(""+app.user.id())) {
            firstUnread=Long.parseLong(r[0]);
            break;
        }
        boolean newMessage=!rows.isEmpty()&&(latest.isEmpty()||!latest.get(latest.size()-1)[0].equals(rows.get(rows.size()-1)[0]));
        JScrollBar bar=scroll.getVerticalScrollBar();
        boolean nearBottom=bar.getMaximum()-bar.getVisibleAmount()-bar.getValue()<90;
        boolean initial=latest.isEmpty();
        if(!latest.isEmpty()&&rows.size()==30&&rows.stream().noneMatch(r->r[0].equals(latest.get(latest.size()-1)[0])))history.clear();
        latest=rows;
        if(sig.toString().equals(lastSignature))return;
        lastSignature=sig.toString();
        for(String[] r:rows) {
            long id=Long.parseLong(r[0]);
            String[] old=history.get(id);
            if(old!=null&&r[5].isEmpty())r[5]=old[5];
            history.put(id,r);
        }
        if(history.size()<=30)more=rows.size()==30;
        animateNext = newMessage;
        render(initial || (newMessage && nearBottom));
    }
    void ackVisible() {
        if(selected==null || !app.readingChats())return;
        Rectangle viewport=scroll.getViewport().getViewRect();
        List<String[]> ids=new ArrayList<>();
        for(String[] r:history.values()) {
            JPanel bubble=visibleBubbles.get(Long.parseLong(r[0]));
            if (bubble!=null && viewport.intersects(bubble.getBounds()) && !r[1].equals(""+app.user.id()) && (r.length<9||r[8].equals("0")) && readRequested.add(r[0])) ids.add(new String[]{r[0]});
        }
        if(!ids.isEmpty())app.job(()-> {
            try {
                app.client.requestRows("READ",ids);return true;
            }
            catch(Exception e) {
                return false;
            }
        }
        ,ok-> {
            if(!ok)for(String[] id:ids)readRequested.remove(id[0]);
        }
        );
    }
    private void loadEarlier() {
        if(selected==null||history.isEmpty()||loadingEarlier)return;
        loadingEarlier=true;
        Target t=selected;
        long first=history.firstKey();
        app.job(()->app.client.request("HISTORY",t.kind(),t.id,Long.toString(first)),rows-> {
            loadingEarlier=false;if(!Objects.equals(t,selected))return;more=rows.size()==30;for(String[] r:rows)history.put(Long.parseLong(r[0]),r);render(false);if(app.readingChats())ackVisible();
        }
        );
    }
    private void render(boolean bottom) {
        int pos=scroll.getVerticalScrollBar().getValue();
        messages.removeAll();
        visibleBubbles.clear();
        if(selected==null||history.isEmpty()) {
            JLabel empty=Theme.heading(selected==null?"Welcome to Campus Connect":"Start the conversation",20);
            empty.setAlignmentX(.5f);
            messages.add(Box.createVerticalGlue());
            JComponent tile=Theme.iconTile(selected==null?"chatDots":"send",Theme.RED,Theme.RED_SOFT,68);
            tile.setAlignmentX(.5f);
            messages.add(tile);
            messages.add(Box.createVerticalStrut(16));
            messages.add(empty);
            messages.add(Box.createVerticalStrut(10));
            JLabel note=Theme.label(selected==null?"Choose a contact or create a group":"Messages are stored on your campus server",13,Theme.MUTED,false);
            note.setAlignmentX(.5f);
            messages.add(note);
            messages.add(Box.createVerticalGlue());
        }
        else {
            if(more) {
                older.setAlignmentX(.5f);
                messages.add(older);
                messages.add(Box.createVerticalStrut(12));
            }
            for(String[] r:history.values()) {
                if(Objects.equals(firstUnread,Long.parseLong(r[0]))) {
                    JLabel unread=Theme.pill("Unread messages",Theme.RED,Theme.RED_SOFT);
                    unread.setAlignmentX(.5f);
                    messages.add(Box.createVerticalStrut(7));
                    messages.add(unread);
                    messages.add(Box.createVerticalStrut(7));
                }
                JPanel row=bubble(r);
                visibleBubbles.put(Long.parseLong(r[0]),row);
                messages.add(row);
            }
            messages.add(Box.createVerticalGlue());
        }
        animateNext = false;
        messages.revalidate();
        messages.repaint();
        SwingUtilities.invokeLater(()-> {
            if(bottom)scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());else scroll.getVerticalScrollBar().setValue(pos);
            if(app.readingChats())readTimer.restart();
        }
        );
    }
    private JPanel bubble(String[] r) {
        boolean mine=r[1].equals(""+app.user.id());
        Color color=mine?Theme.BUBBLE:Theme.WHITE;
        JPanel line=Theme.transparent(new BorderLayout());
        Theme.RoundPanel b=new Theme.RoundPanel(null,color,BUBBLE_RADIUS,mine?Theme.RED_LINE:Theme.LINE);
        b.setLayout(new BoxLayout(b,BoxLayout.Y_AXIS));
        b.setBorder(new EmptyBorder(10,14,9,14));
        long messageId=Long.parseLong(r[0]);
        if(animatedMessages.add(messageId) && animateNext) b.animateIn();
        int width=Math.max(160,Math.min(390,scroll.getViewport().getWidth()-75));
        if(!mine&&selected.group) {
            JLabel sender=Theme.label(r[2],12,Theme.RED,true);
            sender.setAlignmentX(0);
            b.add(sender);
            b.add(Box.createVerticalStrut(3));
        }
        if(!r[5].isEmpty()) {
            try {
                byte[] data=Base64.getMimeDecoder().decode(r[5]);
                BufferedImage im=ImageIO.read(new ByteArrayInputStream(data));
                if(im!=null) {
                    double ratio=Math.min(1,Math.min((double)width/im.getWidth(),230.0/im.getHeight()));
                    Image scaled=im.getScaledInstance(Math.max(1,(int)(im.getWidth()*ratio)),Math.max(1,(int)(im.getHeight()*ratio)),Image.SCALE_SMOOTH);
                    JLabel photo=new JLabel(new ImageIcon(scaled));
                    photo.setAlignmentX(0);
                    photo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    photo.setToolTipText("Click to save image");
                    photo.addMouseListener(new MouseAdapter() {
                        public void mouseClicked(MouseEvent e) {
                            JFileChooser fc=new JFileChooser();fc.setSelectedFile(new File(r[4]));if(fc.showSaveDialog(ChatPanel.this)==JFileChooser.APPROVE_OPTION)try {
                                Files.write(fc.getSelectedFile().toPath(),data);
                            }
                            catch(IOException ex) {
                                Theme.error(ChatPanel.this,ex);
                            }
                        }
                    }
                    );
                    b.add(photo);
                }
            }
            catch(Exception e) {
                b.add(new JLabel("Image could not be displayed"));
            }
        }
        if(!r[3].isBlank()) {
            JTextArea text=new JTextArea(r[3]);
            text.setFont(Theme.font(14,false));
            text.setForeground(Theme.INK);
            text.setOpaque(false);
            text.setEditable(false);
            text.setLineWrap(true);
            text.setWrapStyleWord(true);
            int natural=Math.min(width,Math.max(100,text.getFontMetrics(text.getFont()).stringWidth(r[3])+5));
            text.setSize(new Dimension(natural,Short.MAX_VALUE));
            Dimension pref=text.getPreferredSize();
            text.setPreferredSize(new Dimension(natural,pref.height));
            text.setMaximumSize(new Dimension(natural,pref.height));
            text.setAlignmentX(0);
            b.add(text);
        }
        JPanel stamp=Theme.panel(new FlowLayout(FlowLayout.RIGHT,4,0),color);
        stamp.setOpaque(false);
        stamp.add(Theme.label(r[6],10,Theme.MUTED,false));
        if(mine) {
            JLabel tick=new JLabel(Icons.of(r[7].equals("sent")?"check":"checks",15,r[7].equals("read")?Theme.BLUE:Theme.FAINT));
            tick.setToolTipText(r[7].substring(0,1).toUpperCase()+r[7].substring(1));
            stamp.add(tick);
        }
        stamp.setAlignmentX(0);
        b.add(stamp);
        line.add(b,mine?BorderLayout.EAST:BorderLayout.WEST);
        line.setBorder(new EmptyBorder(4,0,4,0));
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE,line.getPreferredSize().height));
        return line;
    }
    private void attach() {
        if(selected==null)return;
        if(!imageData.isEmpty()&&Dialogs.confirm(this,"Remove photo","Remove the attached photo \""+imageName+"\"?","Remove",true)) {
            imageData="";
            imageName="";
            attach.setText("");
            return;
        }
        JFileChooser fc=new JFileChooser();
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Images (JPG, PNG, GIF)","jpg","jpeg","png","gif"));
        if(fc.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        try {
            File f=fc.getSelectedFile();
            if(f.length()>15000000)throw new IOException("Choose an image smaller than 15 MB");
            BufferedImage im=ImageIO.read(f);
            if(im==null)throw new IOException("Unsupported image");
            double scale=Math.min(1,1200.0/Math.max(im.getWidth(),im.getHeight()));
            BufferedImage compressed=new BufferedImage(Math.max(1,(int)(im.getWidth()*scale)),Math.max(1,(int)(im.getHeight()*scale)),BufferedImage.TYPE_INT_RGB);
            Graphics2D g=compressed.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0,0,compressed.getWidth(),compressed.getHeight());
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(im,0,0,compressed.getWidth(),compressed.getHeight(),null);
            g.dispose();
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            ImageIO.write(compressed,"jpg",out);
            if(out.size()>750000)throw new IOException("Image too large after compression");
            imageData=Base64.getEncoder().encodeToString(out.toByteArray());
            imageName=f.getName().replaceFirst("\\.[^.]+$","")+".jpg";
            if(imageName.length()>150)imageName=imageName.substring(0,145)+".jpg";
            attach.setText("Photo attached: "+imageName);
        }
        catch(Exception e) {
            Theme.error(this,e);
        }
    }
    private void send() {
        if(selected==null||sending)return;
        String body=input.getText().trim();
        if(body.isEmpty()&&imageData.isEmpty())return;
        if(body.length()>4000) {
            Theme.error(this,new IllegalArgumentException("Maximum 4000 characters"));
            return;
        }
        Target t=selected;
        String name=imageName,data=imageData;
        sending=true;
        setComposer(true);
        app.job(()-> {
            try {
                app.client.request("SEND",t.kind(),t.id,body,name,data);return "";
            }
            catch(Exception e) {
                return e.getMessage();
            }
        }
        ,error-> {
            sending=false;if(Objects.equals(t,selected)) {
                setComposer(true);if(error.isEmpty()) {
                    if(input.getText().trim().equals(body))input.setText("");imageName="";imageData="";attach.setText("");
                }
            }
            if(!error.isEmpty())Theme.error(this,new IOException(error));app.refresh();
        }
        );
    }
    private void createGroup() {
        if(people.isEmpty()) {
            Dialogs.info(this,"New group","There is nobody else on Campus Connect yet to add to a group.");
            return;
        }
        JTextField name=new Theme.HintField("e.g. Software Engineering Year 2");
        JPanel choices=Theme.vertical(Theme.WHITE);
        choices.setBorder(new EmptyBorder(4,4,4,4));
        Map<JCheckBox,String> checked=new LinkedHashMap<>();
        for(String[] r:people) {
            JCheckBox box=Theme.check(new JCheckBox(r[1]+"   ·   "+r[2]));
            box.setBorder(new EmptyBorder(7,8,7,8));
            box.setAlignmentX(0);
            choices.add(box);
            checked.put(box,r[0]);
        }
        JScrollPane sp=Theme.scroll(choices);
        sp.setBorder(new Theme.RoundBorder(10));
        sp.setPreferredSize(new Dimension(420,210));
        Form f=new Form(1)
                .field("Group name",true,name,null)
                .field("Members",true,sp,"Tick everyone who should be in the group. You can change members later.");
        SwingUtilities.invokeLater(name::requestFocusInWindow);
        boolean ok=Dialogs.form(this,"group","New group","Create a group conversation",f,"Create group",()-> {
            if(name.getText().isBlank())return "Enter a group name.";
            if(name.getText().trim().length()>100)return "The group name can have up to 100 characters.";
            return checked.keySet().stream().anyMatch(AbstractButton::isSelected)?null:"Choose at least one member.";
        });
        if(!ok)return;
        List<String> fields=new ArrayList<>();
        fields.add(name.getText().trim());
        for(var entry:checked.entrySet())if(entry.getKey().isSelected())fields.add(entry.getValue());
        app.job(()->app.client.request("CREATE_GROUP",fields.toArray(String[]::new)),v->app.refresh());
    }
    private void manageGroup() {
        Target t=selected;
        if(t==null||!t.group)return;
        app.job(()->app.client.request("MEMBERS",t.id),rows-> {
            boolean owner=groups.stream().anyMatch(r->r[0].equals(t.id)&&r[2].equals(""+app.user.id()));
            JPanel list=Theme.vertical(Theme.WHITE);
            for(String[] r:rows) {
                JPanel line=Theme.transparent(new BorderLayout(10,0));
                line.setBorder(new EmptyBorder(6,6,6,6));
                line.add(Theme.avatar(r[1],32),BorderLayout.WEST);
                line.add(Theme.label(r[1],13,Theme.INK,true),BorderLayout.CENTER);
                line.add(Theme.pill(r[2],Theme.MUTED,Theme.HOVER),BorderLayout.EAST);
                line.setAlignmentX(0);
                line.setMaximumSize(new Dimension(Integer.MAX_VALUE,line.getPreferredSize().height));
                list.add(line);
            }
            JScrollPane sp=Theme.scroll(list);
            sp.setBorder(new Theme.RoundBorder(10));
            sp.setPreferredSize(new Dimension(400,Math.min(260,rows.size()*46+12)));
            String subtitle=rows.size()+" member"+(rows.size()==1?"":"s")+" in "+t.name;
            if(!owner) {
                Dialogs.view(this,"group","Group members",subtitle,sp);
                return;
            }
            int a=Dialogs.panel(this,"group","Group members",subtitle,sp,"Close","Remove member","Add member");
            if(a<1)return;
            boolean adding=a==2;
            Set<String> current=new HashSet<>();
            for(String[] r:rows)current.add(r[0]);
            List<String[]> candidates=new ArrayList<>();
            for(String[] r:people)if(adding?!current.contains(r[0]):current.contains(r[0]))candidates.add(r);
            if(candidates.isEmpty()) {
                Dialogs.info(this,adding?"Add member":"Remove member",adding?"Everybody is already in this group.":"There is nobody to remove.");
                return;
            }
            String[] names=candidates.stream().map(r->r[1]+"  (@"+r[3]+")").toArray(String[]::new);
            String chosen=Dialogs.choose(this,adding?"userPlus":"users",adding?"Add member":"Remove member",adding?"Person to add":"Person to remove",names);
            if(chosen==null)return;
            String id=candidates.get(Arrays.asList(names).indexOf(chosen))[0];
            app.job(()->app.client.request(adding?"ADD_MEMBER":"REMOVE_MEMBER",t.id,id),v->app.refresh());
        });
    }
    private static class ChatWallpaper extends JPanel {
        ChatWallpaper(){setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));setBackground(Theme.SURFACE);}
        protected void paintComponent(Graphics raw){super.paintComponent(raw);Graphics2D g=(Graphics2D)raw.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(new Color(238,240,243));for(int y=15;y<getHeight();y+=78)for(int x=14+(y/78%2)*35;x<getWidth();x+=88){g.drawRoundRect(x,y,22,15,6,6);g.drawLine(x+6,y+15,x+4,y+20);g.drawOval(x+40,y+32,10,10);g.drawLine(x+43,y+37,x+47,y+37);}g.dispose();}
    }
    private static class ContactRenderer implements ListCellRenderer<Contact> {
        public Component getListCellRendererComponent(JList<? extends Contact> l,Contact c,int i,boolean selected,boolean focused) {
            JPanel outer=Theme.transparent(new BorderLayout());
            outer.setBorder(new EmptyBorder(2,8,2,8));
            JPanel row=new Theme.RoundPanel(new BorderLayout(12,0),selected?Theme.RED_SOFT:Theme.WHITE,CONTACT_RADIUS,selected?Theme.RED_LINE:null);
            row.setBorder(new EmptyBorder(8,10,8,12));
            outer.add(row);
            JComponent avatar=c.target.group?Theme.iconTile("group",Theme.RED,Theme.RED_SOFT,44):new JComponent() {
                {
                    setPreferredSize(new Dimension(44,44));
                }
                @Override protected void paintComponent(Graphics g) {
                    Theme.paintAvatar((Graphics2D)g,c.target.name,0,0,44);
                    if(c.online) {
                        Graphics2D d=(Graphics2D)g.create();
                        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                        d.setColor(Theme.WHITE);
                        d.fillOval(31,31,13,13);
                        d.setColor(new Color(34,197,94));
                        d.fillOval(33,33,9,9);
                        d.dispose();
                    }
                }
            };
            row.add(avatar,BorderLayout.WEST);
            JPanel info=Theme.transparent(new GridLayout(2,1,0,2));
            info.add(Theme.label(c.target.name,14,selected?Theme.RED_DARK:Theme.INK,true));
            info.add(Theme.label(c.detail,12,c.online?Theme.GREEN:Theme.MUTED,false));
            row.add(info,BorderLayout.CENTER);
            if(c.unread>0) {
                JComponent badge=new JComponent() {
                    {
                        setPreferredSize(new Dimension(30,24));
                    }
                    @Override protected void paintComponent(Graphics g) {
                        Theme.paintBadge((Graphics2D)g,c.unread,15,12,Theme.RED);
                    }
                };
                JPanel end=Theme.transparent(new GridBagLayout());
                end.add(badge);
                row.add(end,BorderLayout.EAST);
            }
            return outer;
        }
    }
}
