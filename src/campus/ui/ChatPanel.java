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
    static final Color PANE=new Color(240,242,245),WALL=new Color(239,234,226),MINE=new Color(255,226,224),SELECT=new Color(240,242,245),READ=new Color(83,189,235),INK2=new Color(84,101,111);
    private final JLabel heading=Theme.label("Campus Connect",16,Theme.INK,true),sub=Theme.label("Private messages and group conversations",12,INK2,false),attach=Theme.label("",12,Theme.MUTED,false);
    private final JTextArea input=new Theme.HintArea("Type a message",1,20);
    private final JButton send=new Round("send","Send (Enter)",true),attachment=new Round("image","Attach a photo",false),manage=new Round("users","Group members",false),older=Theme.button("Load earlier messages","clock",Theme.Style.GHOST);
    private final JButton call=new Round("phone","Voice call",false),videoCall=new Round("video","Video call",false);
    private final JComponent composerBar,headBar;
    private final Chips filters=new Chips("All","Unread","Groups");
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
                g.dispose();
                Theme.paintLogo((Graphics2D)raw,2,2,40);
            }
            else if(headGroup) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(223,229,231));
                g.fillOval(0,0,44,44);
                g.dispose();
                Icons.paint((Graphics2D)raw,"group",Color.WHITE,22,22,24);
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
    private int hovered=-1;
    private long listShown;
    public ChatPanel(MainFrame app) {
        super(new BorderLayout());
        this.app=app;
        setBackground(Theme.WHITE);
        // Left: the chat list, edge to edge as in WhatsApp.
        JPanel left=Theme.panel(new BorderLayout(),Theme.WHITE);
        left.setPreferredSize(new Dimension(380,500));
        left.setBorder(new MatteBorder(0,0,0,1,Theme.LINE));
        JPanel controls=Theme.transparent(null);
        controls.setLayout(new BoxLayout(controls,BoxLayout.Y_AXIS));
        controls.setBorder(new EmptyBorder(16,18,8,16));
        JPanel h=Theme.transparent(new BorderLayout(8,0));
        JLabel title=Theme.label("Chats",22,Theme.INK,true);
        h.add(title,BorderLayout.CENTER);
        JButton create=new Round("plus","New group",false);
        create.addActionListener(e->createGroup());
        h.add(create,BorderLayout.EAST);
        h.setAlignmentX(0);
        h.setMaximumSize(new Dimension(Integer.MAX_VALUE,44));
        controls.add(h);
        controls.add(Box.createVerticalStrut(12));
        JPanel searchBox=new Theme.RoundPanel(new BorderLayout(10,0),PANE,18,null);
        searchBox.setBorder(new EmptyBorder(0,14,0,12));
        searchBox.add(new JLabel(Icons.of("search",17,INK2)),BorderLayout.WEST);
        search.setOpaque(false);
        search.setBorder(new EmptyBorder(9,0,9,0));
        search.setFont(Theme.font(14,false));
        search.setToolTipText("Search contacts and groups");
        searchBox.add(search,BorderLayout.CENTER);
        searchBox.setAlignmentX(0);
        searchBox.setMaximumSize(new Dimension(Integer.MAX_VALUE,38));
        searchBox.setPreferredSize(new Dimension(200,38));
        controls.add(searchBox);
        controls.add(Box.createVerticalStrut(12));
        filters.onChange(i-> {
            filter=new String[] {"All","Unread","Groups"}[i];
            rebuild();
        });
        filters.setAlignmentX(0);
        controls.add(filters);
        left.add(controls,BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(72);
        list.setOpaque(false);
        list.setCellRenderer(new ContactRenderer());
        list.addListSelectionListener(e-> {
            if(!e.getValueIsAdjusting()&&!rebuilding&&list.getSelectedValue()!=null)select(list.getSelectedValue().target);
        }
        );
        MouseAdapter hover=new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                int i=list.locationToIndex(e.getPoint());
                if(i>=0&&!list.getCellBounds(i,i).contains(e.getPoint()))i=-1;
                if(i!=hovered) {
                    hovered=i;
                    list.repaint();
                }
            }
            @Override public void mouseExited(MouseEvent e) {
                hovered=-1;
                list.repaint();
            }
        };
        list.addMouseMotionListener(hover);
        list.addMouseListener(hover);
        list.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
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
        // Right: the conversation.
        JPanel right=Theme.panel(new BorderLayout(),WALL);
        JPanel head=Theme.panel(new BorderLayout(12,0),PANE);
        headBar=head;
        head.setBorder(new CompoundBorder(new MatteBorder(0,0,1,0,Theme.LINE),new EmptyBorder(9,16,9,14)));
        head.add(headAvatar,BorderLayout.WEST);
        JPanel names=Theme.transparent(new GridLayout(2,1,0,1));
        names.add(heading);
        names.add(sub);
        head.add(names,BorderLayout.CENTER);
        manage.setVisible(false);
        manage.addActionListener(e->manageGroup());
        JPanel tools=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,4,2));
        tools.add(videoCall);
        tools.add(call);
        tools.add(manage);
        head.add(tools,BorderLayout.EAST);
        call.addActionListener(e->app.calls.start(selected,"VOICE"));
        videoCall.addActionListener(e->app.calls.start(selected,"VIDEO"));
        right.add(head,BorderLayout.NORTH);
        messages.setBorder(new EmptyBorder(16,7,16,7));
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        readTimer.setRepeats(false);
        scroll.getViewport().addChangeListener(e -> { if (app.readingChats()) readTimer.restart(); });
        right.add(scroll,BorderLayout.CENTER);
        older.addActionListener(e->loadEarlier());
        JPanel composer=Theme.panel(new BorderLayout(8,0),PANE);
        composerBar=composer;
        composer.setBorder(new EmptyBorder(9,12,9,14));
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setBorder(new EmptyBorder(8,4,8,4));
        input.setFont(Theme.font(14,false));
        input.setOpaque(false);
        JPanel entry=new Theme.RoundPanel(new BorderLayout(),Theme.WHITE,22,null);
        entry.setBorder(new EmptyBorder(2,14,2,10));
        JScrollPane inputScroll=Theme.scroll(input);
        inputScroll.setOpaque(false);
        inputScroll.setBorder(null);
        inputScroll.getViewport().setOpaque(false);
        inputScroll.setPreferredSize(new Dimension(200,38));
        entry.add(inputScroll,BorderLayout.CENTER);
        entry.add(attach,BorderLayout.SOUTH);
        attach.setForeground(Theme.RED);
        attach.setBorder(new EmptyBorder(0,4,4,0));
        input.getDocument().addDocumentListener(new DocumentListener() {
            private void grow() {
                int lines=Math.max(1,Math.min(5,input.getLineCount()));
                int height=lines==1?38:Math.min(122,input.getPreferredSize().height+4);
                if(inputScroll.getPreferredSize().height!=height) {
                    inputScroll.setPreferredSize(new Dimension(200,height));
                    composer.revalidate();
                }
                send.repaint();
            }
            public void insertUpdate(DocumentEvent e) { SwingUtilities.invokeLater(this::grow); }
            public void removeUpdate(DocumentEvent e) { SwingUtilities.invokeLater(this::grow); }
            public void changedUpdate(DocumentEvent e) { }
        });
        JPanel attachBox=Theme.transparent(new GridBagLayout());
        attachBox.add(attachment);
        composer.add(attachBox,BorderLayout.WEST);
        composer.add(entry,BorderLayout.CENTER);
        JPanel sendBox=Theme.transparent(new GridBagLayout());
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
        composerBar.setVisible(selected!=null);
        headBar.setVisible(selected!=null);
        call.setVisible(selected!=null);
        videoCall.setVisible(selected!=null);
        videoCall.setEnabled(enabled);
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
                heading.setText("Campus Connect");
                sub.setText("Private messages and group conversations");
                headAvatar.repaint();
                manage.setVisible(false);
                setComposer(false);
                render(true);
            }
            else {
                String[] r=item.get();
                sub.setText(selected.group?r[3]+" members  ·  click the people icon to see them":(r[6].equals("1")?"online":r[5].isEmpty()?"offline":"last seen "+r[5])+"  ·  "+r[2]);
                sub.setForeground(!selected.group&&r[6].equals("1")?Theme.GREEN:INK2);
            }
        }
        rebuild();
    }
    private void rebuild() {
        rebuilding=true;
        if(listShown==0&&(!people.isEmpty()||!groups.isEmpty())) {
            listShown=Motion.now();
            Motion.play(list,900);
        }
        model.clear();
        String q=search.getText().trim().toLowerCase(Locale.ROOT);
        if(!filter.equals("Groups"))for(String[] r:people) {
            int n=Integer.parseInt(r[4]);
            if((!filter.equals("Unread")||n>0)&&(r[1]+" "+r[3]).toLowerCase(Locale.ROOT).contains(q))model.addElement(new Contact(new Target(false,r[0],r[1]),r[6].equals("1")?"online · "+r[2]:r[5].isEmpty()?r[2]:"last seen "+r[5]+" · "+r[2],n,r[6].equals("1")));
        }
        for(String[] r:groups) {
            int n=Integer.parseInt(r[4]);
            if((!filter.equals("Unread")||n>0)&&r[1].toLowerCase(Locale.ROOT).contains(q))model.addElement(new Contact(new Target(true,r[0],r[1]),"Group · "+r[3]+" members",n,false));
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
        if(selected==null) {
            JPanel centre=Theme.transparent(new GridBagLayout());
            centre.add(new Welcome(app.user.name()));
            centre.setAlignmentX(.5f);
            messages.add(centre);
        }
        else {
            JLabel notice=notice(history.isEmpty()?"No messages yet. Say hello to start the conversation."
                    :"Messages stay on your campus server, on your own network.");
            messages.add(notice);
            messages.add(Box.createVerticalStrut(10));
            if(more&&!history.isEmpty()) {
                older.setAlignmentX(.5f);
                messages.add(older);
                messages.add(Box.createVerticalStrut(8));
            }
            String previous=null;
            for(String[] r:history.values()) {
                if(Objects.equals(firstUnread,Long.parseLong(r[0]))) {
                    JLabel unread=Theme.pill(" Unread messages ",INK2,new Color(255,255,255,235));
                    unread.setAlignmentX(.5f);
                    messages.add(Box.createVerticalStrut(7));
                    messages.add(unread);
                    messages.add(Box.createVerticalStrut(7));
                    previous=null;
                }
                JPanel row=bubble(r,!r[1].equals(previous));
                previous=r[1];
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
    /** The small yellow note at the top of a conversation, as in WhatsApp. */
    private static JLabel notice(String text) {
        JLabel l=new JLabel(text,Icons.of("lock",13,new Color(84,72,40)),SwingConstants.CENTER) {
            @Override protected void paintComponent(Graphics raw) {
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(255,238,205));
                g.fillRoundRect(0,0,getWidth(),getHeight(),12,12);
                g.dispose();
                super.paintComponent(raw);
            }
        };
        l.setFont(Theme.font(12,false));
        l.setForeground(new Color(84,72,40));
        l.setIconTextGap(6);
        l.setBorder(new EmptyBorder(6,12,6,12));
        l.setAlignmentX(.5f);
        l.setMaximumSize(l.getPreferredSize());
        return l;
    }
    private JPanel bubble(String[] r,boolean tail) {
        boolean mine=r[1].equals(""+app.user.id());
        JPanel line=Theme.transparent(new FlowLayout(mine?FlowLayout.RIGHT:FlowLayout.LEFT,0,0));
        Bubble b=new Bubble(mine,tail);
        long messageId=Long.parseLong(r[0]);
        if(animatedMessages.add(messageId) && animateNext) b.popIn();
        int width=Math.max(160,Math.min(460,(int)(scroll.getViewport().getWidth()*0.62)));
        if(!mine&&selected.group&&tail) {
            JLabel sender=Theme.label(r[2],12,Theme.avatarColor(r[2]),true);
            sender.setAlignmentX(0);
            b.add(sender);
            b.add(Box.createVerticalStrut(2));
        }
        if(!r[5].isEmpty()) {
            try {
                byte[] data=Base64.getMimeDecoder().decode(r[5]);
                BufferedImage im=ImageIO.read(new ByteArrayInputStream(data));
                if(im!=null) {
                    double ratio=Math.min(1,Math.min((double)width/im.getWidth(),260.0/im.getHeight()));
                    Image scaled=im.getScaledInstance(Math.max(1,(int)(im.getWidth()*ratio)),Math.max(1,(int)(im.getHeight()*ratio)),Image.SCALE_SMOOTH);
                    JLabel photo=new JLabel(new ImageIcon(scaled));
                    photo.setAlignmentX(0);
                    photo.setBorder(new EmptyBorder(2,0,4,0));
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
        JPanel stamp=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,3,0));
        JLabel time=Theme.label(r[6].replaceFirst("^\\d{2} \\w{3} ",""),11,new Color(102,119,129),false);
        time.setToolTipText(r[6]);
        stamp.add(time);
        if(mine) {
            JLabel tick=new JLabel(Icons.of(r[7].equals("sent")?"check":"checks",15,r[7].equals("read")?READ:new Color(140,150,158)));
            tick.setToolTipText(r[7].substring(0,1).toUpperCase()+r[7].substring(1));
            stamp.add(tick);
        }
        if(!r[3].isBlank()) {
            JTextArea text=new JTextArea(r[3]);
            text.setFont(Theme.font(14,false));
            text.setForeground(new Color(17,27,33));
            text.setOpaque(false);
            text.setEditable(false);
            text.setLineWrap(true);
            text.setWrapStyleWord(true);
            text.setBorder(null);
            int stampWidth=stamp.getPreferredSize().width+10;
            int natural=Math.min(width,Math.max(60,text.getFontMetrics(text.getFont()).stringWidth(r[3].lines().max(Comparator.comparingInt(String::length)).orElse(""))+6));
            text.setSize(new Dimension(natural,Short.MAX_VALUE));
            Dimension pref=text.getPreferredSize();
            boolean oneLine=pref.height<=text.getFontMetrics(text.getFont()).getHeight()+2&&natural+stampWidth<=width;
            if(oneLine) {
                JPanel row=Theme.transparent(new BorderLayout(10,0));
                text.setPreferredSize(new Dimension(natural,pref.height));
                row.add(text,BorderLayout.CENTER);
                JPanel down=Theme.transparent(new BorderLayout());
                down.add(stamp,BorderLayout.SOUTH);
                down.setBorder(new EmptyBorder(4,0,0,0));
                row.add(down,BorderLayout.EAST);
                row.setAlignmentX(0);
                b.add(row);
            }
            else {
                text.setPreferredSize(new Dimension(natural,pref.height));
                text.setMaximumSize(new Dimension(natural,pref.height));
                text.setAlignmentX(0);
                b.add(text);
                stamp.setAlignmentX(0);
                b.add(stamp);
            }
        }
        else {
            stamp.setAlignmentX(0);
            b.add(stamp);
        }
        line.add(b);
        line.setBorder(new EmptyBorder(tail?6:1,mine?60:2,0,mine?2:60));
        line.setAlignmentX(.5f);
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
    /** WhatsApp-style chat background: warm beige with faint drawings of campus things. */
    private static class ChatWallpaper extends JPanel {
        private static final String[] DOODLES={"chat","book","phone","heart","star","mail","bulb","music","cap","clock"};
        ChatWallpaper(){setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));setBackground(WALL);}
        protected void paintComponent(Graphics raw) {
            super.paintComponent(raw);
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(214,205,192));
            g.setStroke(new BasicStroke(1.3f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            Rectangle clip=g.getClipBounds();
            int step=86;
            for(int y=(clip==null?0:clip.y/step*step)-step;y<(clip==null?getHeight():clip.y+clip.height)+step;y+=step)
                for(int x=0,i=0;x<getWidth()+step;x+=step,i++) {
                    int k=Math.floorMod(x/step*7+y/step*3,DOODLES.length);
                    int ox=x+((y/step)%2==0?0:step/2),oy=y+(int)(Math.sin((x+y)*0.05)*8);
                    doodle(g,DOODLES[k],ox+20,oy+20);
                }
            g.dispose();
        }
        private static void doodle(Graphics2D g,String kind,int x,int y) {
            switch(kind) {
                case "chat" -> { g.drawRoundRect(x-11,y-8,22,15,7,7); g.drawLine(x-5,y+7,x-8,y+12); g.drawLine(x-8,y+12,x,y+7); }
                case "book" -> { g.drawLine(x,y-7,x,y+8); g.drawArc(x-12,y-8,12,6,0,180); g.drawArc(x,y-8,12,6,0,180); g.drawLine(x-12,y-5,x-12,y+8); g.drawLine(x+12,y-5,x+12,y+8); g.drawLine(x-12,y+8,x+12,y+8); }
                case "phone" -> { g.drawRoundRect(x-6,y-10,12,20,4,4); g.drawLine(x-2,y+6,x+2,y+6); }
                case "heart" -> { java.awt.geom.Path2D p=new java.awt.geom.Path2D.Double(); p.moveTo(x,y+8); p.curveTo(x-14,y-2,x-7,y-12,x,y-4); p.curveTo(x+7,y-12,x+14,y-2,x,y+8); g.draw(p); }
                case "star" -> { java.awt.geom.Path2D p=new java.awt.geom.Path2D.Double(); for(int i=0;i<10;i++){double a=Math.PI/2+i*Math.PI/5,r=i%2==0?9:4;double px=x+Math.cos(a)*r,py=y-Math.sin(a)*r;if(i==0)p.moveTo(px,py);else p.lineTo(px,py);} p.closePath(); g.draw(p); }
                case "mail" -> { g.drawRoundRect(x-10,y-7,20,14,3,3); g.drawLine(x-9,y-6,x,y+1); g.drawLine(x,y+1,x+9,y-6); }
                case "bulb" -> { g.drawOval(x-7,y-11,14,14); g.drawLine(x-3,y+4,x-3,y+8); g.drawLine(x+3,y+4,x+3,y+8); g.drawLine(x-3,y+8,x+3,y+8); }
                case "music" -> { g.drawOval(x-9,y+3,7,6); g.drawLine(x-2,y+6,x-2,y-9); g.drawLine(x-2,y-9,x+8,y-11); g.drawLine(x+8,y-11,x+8,y+3); g.drawOval(x+1,y+1,7,6); }
                case "cap" -> { int[] xs={x-12,x,x+12,x}; int[] ys={y-3,y-9,y-3,y+3}; g.drawPolygon(xs,ys,4); g.drawArc(x-7,y-4,14,10,180,180); g.drawLine(x+10,y-2,x+10,y+6); }
                default -> { g.drawOval(x-9,y-9,18,18); g.drawLine(x,y,x,y-5); g.drawLine(x,y,x+4,y+2); }
            }
        }
    }
    /** A message bubble with WhatsApp's little tail on the first message of each run. */
    private static final class Bubble extends JPanel {
        private final boolean mine,tail;
        private long popped;
        Bubble(boolean mine,boolean tail) {
            this.mine=mine;
            this.tail=tail;
            setOpaque(false);
            setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(6,mine?9:17,6,mine?17:9));
        }
        void popIn() {
            popped=Motion.now();
            Motion.play(this,320);
        }
        @Override public void paint(Graphics raw) {
            float p=popped==0?1:Motion.outBack(Motion.progress(popped,Motion.now(),0,300));
            if(p>=1) {
                super.paint(raw);
                return;
            }
            Graphics2D g=(Graphics2D)raw.create();
            double ax=mine?getWidth():0;
            g.translate(ax,getHeight());
            g.scale(0.8+0.2*p,0.8+0.2*p);
            g.translate(-ax,-getHeight());
            Motion.fade(g,Motion.clamp(p));
            super.paint(g);
            g.dispose();
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight(),left=mine?0:8,right=mine?w-8:w;
            java.awt.geom.Area shape=new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Float(left,0,right-left,h-1,14,14));
            if(tail) {
                java.awt.geom.Path2D t=new java.awt.geom.Path2D.Float();
                if(mine) { t.moveTo(right-10,0); t.lineTo(w,0); t.quadTo(w-6,5,right,13); t.lineTo(right-10,13); }
                else { t.moveTo(left+10,0); t.lineTo(0,0); t.quadTo(6,5,left,13); t.lineTo(left+10,13); }
                t.closePath();
                shape.add(new java.awt.geom.Area(t));
                shape.add(new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Float(mine?right-10:left,0,10,8)));
            }
            g.setColor(new Color(11,20,26,30));
            g.translate(0,1);
            g.fill(shape);
            g.translate(0,-1);
            g.setColor(mine?MINE:Color.WHITE);
            g.fill(shape);
            g.dispose();
        }
    }
    /** What the conversation side shows before a chat is chosen: a moving picture of two computers talking. */
    private static final class Welcome extends JComponent {
        private final String name;
        private final long born=Motion.now();
        private final javax.swing.Timer timer=new javax.swing.Timer(33,e->repaint());
        Welcome(String name) {
            this.name=name.trim().isEmpty()?"":name.trim().split("\\s+")[0];
            setPreferredSize(new Dimension(460,360));
            setMaximumSize(new Dimension(460,360));
        }
        @Override public void addNotify() { super.addNotify(); timer.start(); }
        @Override public void removeNotify() { timer.stop(); super.removeNotify(); }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            double t=(Motion.now()-born)/1000.0;
            float in=Motion.outCubic(Motion.clamp((float)(t/0.7)));
            Motion.fade(g,in);
            g.translate(0,(1-in)*20);
            int w=getWidth(),cx=w/2;
            // soft circle behind the picture
            g.setColor(new Color(255,255,255,150));
            g.fillOval(cx-120,6,240,200);
            for(int i=0;i<2;i++) {
                double p=(t/2.4+i/2.0)%1,r=100+p*40;
                g.setColor(new Color(220,38,38,(int)(60*(1-p))));
                g.setStroke(new BasicStroke(2f));
                g.draw(new java.awt.geom.Ellipse2D.Double(cx-r,106-r*0.85,r*2,r*1.7));
            }
            laptop(g,cx-92,118,t,0);
            laptop(g,cx+92,118,t,1);
            // a message travelling along the arc between them
            java.awt.geom.QuadCurve2D arc=new java.awt.geom.QuadCurve2D.Double(cx-70,86,cx,10,cx+70,86);
            g.setColor(new Color(220,38,38,90));
            g.setStroke(new BasicStroke(2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND,1,new float[] {4,6},(float)(10-(t*20)%10)));
            g.draw(arc);
            for(int dir=0;dir<2;dir++) {
                double u=(t/2.0+dir*0.5)%1;
                if(dir==1)u=1-u;
                double a=(1-u)*(1-u),b=2*(1-u)*u,c=u*u;
                double x=a*(cx-70)+b*cx+c*(cx+70),y=a*86+b*10+c*86;
                g.setColor(dir==0?Theme.RED:new Color(245,158,11));
                g.fill(new java.awt.geom.RoundRectangle2D.Double(x-9,y-7,18,13,6,6));
                g.setColor(Color.WHITE);
                for(int k=-1;k<=1;k++)g.fillOval((int)(x+k*4.5-1.5),(int)(y-1.5),3,3);
            }
            g.setStroke(new BasicStroke(1f));
            String title=name.isEmpty()?"Welcome to Campus Connect":"Welcome, "+name;
            g.setFont(Theme.font(26,false));
            g.setColor(new Color(65,82,91));
            FontMetrics m=g.getFontMetrics();
            g.drawString(title,cx-m.stringWidth(title)/2,250);
            g.setFont(Theme.font(14,false));
            g.setColor(new Color(102,119,129));
            m=g.getFontMetrics();
            String[] lines={"Send messages, photos and calls to anyone on your campus network.","Pick a chat on the left, or start a new group with the + button."};
            for(int i=0;i<lines.length;i++)g.drawString(lines[i],cx-m.stringWidth(lines[i])/2,282+i*22);
            String foot="No internet needed  ·  messages stay on your campus server";
            g.setFont(Theme.font(12,false));
            m=g.getFontMetrics();
            Icons.paint(g,"lock",new Color(134,150,160),cx-m.stringWidth(foot)/2.0-10,342,12);
            g.setColor(new Color(134,150,160));
            g.drawString(foot,cx-m.stringWidth(foot)/2+4,346);
            g.dispose();
        }
        private static void laptop(Graphics2D g0,int x,int y,double t,int side) {
            Graphics2D g=(Graphics2D)g0.create();
            g.translate(x,y+Math.sin(t*2+side*Math.PI)*3);
            g.setColor(new Color(55,65,81));
            g.fillRoundRect(-52,-40,104,68,10,10);
            g.setPaint(new GradientPaint(0,-34,new Color(239,68,68),0,22,new Color(153,27,27)));
            g.fillRoundRect(-46,-34,92,56,6,6);
            g.setColor(new Color(209,213,219));
            g.fillRoundRect(-64,28,128,9,6,6);
            g.setColor(new Color(156,163,175));
            g.fillRoundRect(-14,28,28,4,3,3);
            // chat bubble with typing dots on the screen
            g.setColor(new Color(255,255,255,235));
            g.fillRoundRect(-22,-18,44,26,12,12);
            g.fillPolygon(new int[] {-12,-4,-14},new int[] {6,6,14},3);
            for(int i=0;i<3;i++) {
                double p=(t/1.2-i*0.15+side*0.4)%1,lift=p>0&&p<0.35?Math.sin(Math.PI*p/0.35):0;
                g.setColor(new Color(220,38,38));
                g.fill(new java.awt.geom.Ellipse2D.Double(-12+i*10-3,-6-lift*4-3,6,6));
            }
            g.dispose();
        }
    }
    /** A round icon button, as in WhatsApp's headers; {@code accent} makes the red send button. */
    static final class Round extends JButton {
        private final boolean accent;
        private final Motion.Tween hover=new Motion.Tween(this,160,0);
        private final String icon;
        Round(String icon,String tip,boolean accent) {
            this.icon=icon;
            this.accent=accent;
            setToolTipText(tip);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(accent?44:40,accent?44:40));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover.to(1); }
                @Override public void mouseExited(MouseEvent e) { hover.to(0); }
            });
        }
        @Override protected void paintComponent(Graphics raw) {
            Graphics2D g=(Graphics2D)raw.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int w=getWidth(),h=getHeight(),d=Math.min(w,h)-2;
            float f=isEnabled()?hover.value():0;
            boolean down=getModel().isPressed();
            if(accent) {
                if(!isEnabled())g.setComposite(AlphaComposite.SrcOver.derive(0.5f));
                if(f>0.01) {
                    g.setColor(new Color(220,38,38,Math.round(45*f)));
                    g.fillOval((w-d)/2-2,(h-d)/2-2,d+4,d+4);
                }
                g.setColor(down?Theme.RED_DARK:Motion.mix(Theme.RED,new Color(200,22,22),f));
                g.fillOval((w-d)/2+1,(h-d)/2+1,d-2,d-2);
                Icons.paint(g,icon,Color.WHITE,w/2.0+1,h/2.0,19);
            }
            else {
                if(f>0.01||down) {
                    g.setColor(new Color(0,0,0,down?26:Math.round(14*f)));
                    g.fillOval((w-d)/2,(h-d)/2,d,d);
                }
                Icons.paint(g,icon,isEnabled()?INK2:Theme.FAINT,w/2.0,h/2.0,21);
            }
            g.dispose();
        }
    }
    /** WhatsApp's filter chips: All, Unread, Groups. */
    static final class Chips extends JPanel {
        private final java.util.List<java.util.function.IntConsumer> listeners=new ArrayList<>();
        private final List<JButton> chips=new ArrayList<>();
        private int selected;
        Chips(String... names) {
            super(new FlowLayout(FlowLayout.LEFT,8,0));
            setOpaque(false);
            for(int i=0;i<names.length;i++) {
                int index=i;
                JButton b=new JButton(names[i]) {
                    @Override protected void paintComponent(Graphics raw) {
                        Graphics2D g=(Graphics2D)raw.create();
                        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                        boolean on=selected==index;
                        g.setColor(on?new Color(254,226,226):getModel().isRollover()?new Color(233,237,239):PANE);
                        g.fillRoundRect(0,0,getWidth(),getHeight(),getHeight(),getHeight());
                        g.dispose();
                        setForeground(on?Theme.RED_DARK:INK2);
                        super.paintComponent(raw);
                    }
                };
                b.setFont(Theme.font(13,true));
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setRolloverEnabled(true);
                b.setOpaque(false);
                b.setBorder(new EmptyBorder(6,14,6,14));
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.addActionListener(e-> {
                    if(selected==index)return;
                    select(index);
                    for(var l:listeners)l.accept(index);
                });
                chips.add(b);
                add(b);
            }
            setMaximumSize(new Dimension(Integer.MAX_VALUE,34));
        }
        void onChange(java.util.function.IntConsumer l) {
            listeners.add(l);
        }
        void select(int i) {
            selected=i;
            repaint();
        }
    }
    private class ContactRenderer implements ListCellRenderer<Contact> {
        public Component getListCellRendererComponent(JList<? extends Contact> l,Contact c,int i,boolean isSelected,boolean focused) {
            float in=listShown==0?1:Motion.outCubic(Motion.progress(listShown,Motion.now(),Math.min(i,10)*45,420));
            boolean hot=i==hovered;
            JPanel row=new JPanel(new BorderLayout(14,0)) {
                @Override public void paint(Graphics raw) {
                    if(in>=1) {
                        super.paint(raw);
                        return;
                    }
                    Graphics2D g=(Graphics2D)raw.create();
                    g.translate((1-in)*-30,0);
                    Motion.fade(g,in);
                    super.paint(g);
                    g.dispose();
                }
                @Override protected void paintComponent(Graphics raw) {
                    Graphics2D g=(Graphics2D)raw.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                    if(isSelected||hot) {
                        g.setColor(isSelected?SELECT:new Color(245,246,246));
                        g.fillRoundRect(6,2,getWidth()-12,getHeight()-4,14,14);
                    }
                    if(isSelected) {
                        g.setColor(Theme.RED);
                        g.fillRoundRect(6,16,3,getHeight()-32,3,3);
                    }
                    g.dispose();
                }
            };
            row.setOpaque(false);
            row.setBorder(new EmptyBorder(10,18,10,18));
            JComponent avatar=new JComponent() {
                {
                    setPreferredSize(new Dimension(50,50));
                }
                @Override protected void paintComponent(Graphics raw) {
                    Graphics2D d=(Graphics2D)raw.create();
                    d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                    if(c.target.group) {
                        d.setColor(new Color(223,229,231));
                        d.fillOval(0,1,48,48);
                        Icons.paint(d,"group",Color.WHITE,24,25,26);
                    }
                    else Theme.paintAvatar(d,c.target.name,0,1,48);
                    if(c.online) {
                        d.setColor(Theme.WHITE);
                        d.fillOval(34,34,15,15);
                        d.setColor(new Color(37,211,102));
                        d.fillOval(36,36,11,11);
                    }
                    d.dispose();
                }
            };
            row.add(avatar,BorderLayout.WEST);
            JPanel info=new JPanel(new GridLayout(2,1,0,3)) {
                @Override protected void paintComponent(Graphics raw) {
                    if(isSelected)return;
                    raw.setColor(new Color(233,237,239));
                    raw.fillRect(0,getHeight()+9,getWidth()+18,1);
                }
            };
            info.setOpaque(false);
            JLabel name=Theme.label(c.target.name,15,new Color(17,27,33),c.unread>0);
            if(c.unread==0)name.setFont(Theme.font(15,false).deriveFont(Font.PLAIN));
            info.add(name);
            info.add(Theme.label(c.detail,13,c.online?new Color(5,150,105):INK2,false));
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
            return row;
        }
    }
}
