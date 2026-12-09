package campus.ui;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;

public class EmailPanel extends JPanel {
    private final MainFrame app;
    private List<String[]> people=List.of(),inbox=List.of(),sent=List.of();
    private final List<String[]> shown=new ArrayList<>();
    private boolean showingSent;
    private final DefaultTableModel model=new DefaultTableModel(new String[] {"From","Subject","Date","Status"},0) {
        public boolean isCellEditable(int r,int c) {
            return false;
        }
    };
    private final JTable table=new JTable(model);
    private final Theme.Segmented box=new Theme.Segmented("Inbox","Sent");
    private final JTextField search=new Theme.HintField("Search by name or subject");
    private final JLabel count=Theme.label(" ",12,Theme.MUTED,false);
    private String signature="";
    public EmailPanel(MainFrame app) {
        super(new BorderLayout(0,20));
        this.app=app;
        setBackground(Theme.BG);
        setBorder(new EmptyBorder(24,28,28,28));
        JPanel top=Theme.transparent(new BorderLayout(16,0));
        top.add(Theme.pageTitle("mail","Internal email","Private email between students, lecturers and staff, on the campus network."),BorderLayout.CENTER);
        JButton compose=Theme.button("Compose email","edit",Theme.Style.PRIMARY);
        compose.addActionListener(e->compose(null,""));
        JPanel actions=Theme.transparent(new GridBagLayout());
        actions.add(compose);
        top.add(actions,BorderLayout.EAST);
        add(top,BorderLayout.NORTH);

        Theme.RoundPanel card=Theme.card(new BorderLayout(0,14));
        card.setBorder(new EmptyBorder(18,20,14,20));
        JPanel bar=Theme.transparent(new BorderLayout(12,0));
        JPanel leftBar=Theme.transparent(new FlowLayout(FlowLayout.LEFT,12,0));
        leftBar.add(box);
        leftBar.add(count);
        bar.add(leftBar,BorderLayout.WEST);
        JPanel rightBar=Theme.transparent(new FlowLayout(FlowLayout.RIGHT,10,0));
        Theme.field(search);
        search.setPreferredSize(new Dimension(260,40));
        rightBar.add(search);
        JButton open=Theme.button("Open","eye",Theme.Style.SECONDARY);
        open.addActionListener(e->open());
        rightBar.add(open);
        bar.add(rightBar,BorderLayout.EAST);
        card.add(bar,BorderLayout.NORTH);
        Theme.table(table);
        table.setRowHeight(58);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setPreferredWidth(230);
        table.getColumnModel().getColumn(1).setPreferredWidth(420);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(110);
        table.setDefaultRenderer(Object.class,new MailRenderer());
        JScrollPane scroller=Theme.scroll(table);
        scroller.setBorder(BorderFactory.createMatteBorder(1,0,0,0,Theme.LINE));
        scroller.getViewport().setBackground(Theme.WHITE);
        card.add(scroller,BorderLayout.CENTER);
        add(card,BorderLayout.CENTER);
        box.onChange(i->switchBox(i==1));
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { redraw(); }
            public void removeUpdate(DocumentEvent e) { redraw(); }
            public void changedUpdate(DocumentEvent e) { redraw(); }
        });
        table.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if(e.getClickCount()==2)open();
            }
        });
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ENTER"),"open-mail");
        table.getActionMap().put("open-mail",new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                open();
            }
        });
    }
    private void switchBox(boolean s) {
        showingSent=s;
        box.select(s?1:0);
        model.setColumnIdentifiers(new String[] {s?"To":"From","Subject","Date","Status"});
        table.getColumnModel().getColumn(0).setPreferredWidth(230);
        table.getColumnModel().getColumn(1).setPreferredWidth(420);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(110);
        redraw();
        app.refresh();
    }
    void update(List<String[]> p,List<String[]> i,List<String[]> s) {
        people=p;
        inbox=i;
        if(s!=null)sent=s;
        long unread=inbox.stream().filter(r->r[4].equals("0")).count();
        box.setText(0,unread==0?"Inbox":"Inbox ("+unread+")");
        draw();
    }
    private void redraw() {
        signature="";
        draw();
    }
    private void draw() {
        List<String[]> rows=showingSent?sent:inbox;
        String q=search.getText().trim().toLowerCase(Locale.ROOT);
        StringBuilder sig=new StringBuilder(q).append('#');
        for(String[] r:rows)sig.append(r[0]).append(r[4]).append(';');
        if(signature.equals(sig.toString()))return;
        signature=sig.toString();
        String selectedId=table.getSelectedRow()>=0&&table.getSelectedRow()<shown.size()?shown.get(table.getSelectedRow())[0]:null;
        model.setRowCount(0);
        shown.clear();
        for(String[] r:rows) {
            if(!q.isEmpty()&&!(r[1]+" "+r[2]).toLowerCase(Locale.ROOT).contains(q))continue;
            shown.add(r);
            model.addRow(new Object[] {r[1],r[2].isBlank()?"(no subject)":r[2],r[3],r[4].equals("0")?(showingSent?"Delivered":"Unread"):(showingSent?"Read":"Read")});
        }
        count.setText(shown.size()+(shown.size()==1?" email":" emails"));
        for(int i=0;i<shown.size();i++)if(shown.get(i)[0].equals(selectedId))table.setRowSelectionInterval(i,i);
    }
    void openId(String id) {
        if(showingSent)switchBox(false);
        search.setText("");
        redraw();
        for(int i=0;i<shown.size();i++)if(shown.get(i)[0].equals(id)) {
            table.setRowSelectionInterval(i,i);
            table.scrollRectToVisible(table.getCellRect(i,0,true));
        }
        show(id);
    }
    private void compose(String recipientName,String subjectText) {
        if(people.isEmpty()) {
            Dialogs.info(this,"No recipients","There is nobody else on Campus Connect yet.");
            return;
        }
        String[] names=people.stream().map(r->r[1]+"  (@"+r[3]+")  ·  "+r[2]).toArray(String[]::new);
        JComboBox<String> to=new JComboBox<>(names);
        if(recipientName!=null)for(int i=0;i<people.size();i++)if(people.get(i)[1].equals(recipientName))to.setSelectedIndex(i);
        JTextField subject=new Theme.HintField("What is it about?");
        subject.setText(subjectText);
        JTextArea body=new Theme.HintArea("Write your message…",9,40);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        Form f=new Form(1)
                .field("To",true,to,"Students, lecturers and staff on Campus Connect.")
                .field("Subject",true,subject,null)
                .field("Message",true,body,"Delivered instantly on the campus network.");
        SwingUtilities.invokeLater(()->(subjectText.isEmpty()?subject:body).requestFocusInWindow());
        boolean ok=Dialogs.form(this,"edit","New email","Send a private email on the campus network",f,"Send email",()->
                subject.getText().isBlank()?"Enter a subject.":body.getText().isBlank()?"Write a message.":subject.getText().trim().length()>200?"The subject can have up to 200 characters.":null);
        if(!ok)return;
        String id=people.get(to.getSelectedIndex())[0],s=subject.getText().trim(),b=body.getText().trim();
        app.job(()->app.client.request("SEND_EMAIL",id,s,b),r-> {
            Toast.show("Email sent","\""+s+"\" was delivered to "+people.stream().filter(p->p[0].equals(id)).map(p->p[1]).findFirst().orElse("the recipient")+".",null);
            app.refresh();
        });
    }
    private void open() {
        int i=table.getSelectedRow();
        if(i<0||i>=shown.size()) {
            Dialogs.info(this,"Open email","Select an email in the list first.");
            return;
        }
        show(shown.get(i)[0]);
    }
    private void show(String id) {
        boolean fromInbox=inbox.stream().anyMatch(r->r[0].equals(id));
        app.job(()->app.client.request("OPEN_EMAIL",id),result-> {
            if(result.isEmpty())return;
            String[] r=result.get(0);
            JPanel p=Theme.transparent(new BorderLayout(0,16));
            JPanel who=Theme.transparent(new BorderLayout(12,0));
            who.add(Theme.avatar(r[0],44),BorderLayout.WEST);
            JPanel lines=Theme.transparent(new GridLayout(2,1,0,2));
            lines.add(Theme.label(r[0],14,Theme.INK,true));
            lines.add(Theme.label("to "+r[1]+"  ·  "+r[4],12,Theme.MUTED,false));
            who.add(lines,BorderLayout.CENTER);
            p.add(who,BorderLayout.NORTH);
            JTextArea text=new JTextArea(r[3]);
            text.setEditable(false);
            text.setLineWrap(true);
            text.setWrapStyleWord(true);
            text.setFont(Theme.fit(Theme.font(14,false),r[3]));
            text.setForeground(Theme.TEXT);
            text.setBorder(new EmptyBorder(14,16,14,16));
            text.setBackground(Theme.SURFACE);
            JScrollPane sp=Theme.scroll(text);
            sp.setBorder(new Theme.RoundBorder(12));
            sp.setPreferredSize(new Dimension(540,Math.min(320,Math.max(140,text.getPreferredSize().height+10))));
            p.add(sp,BorderLayout.CENTER);
            String subject=r[2].isBlank()?"(no subject)":r[2];
            boolean canReply=fromInbox&&people.stream().anyMatch(x->x[1].equals(r[0]));
            int choice=canReply?Dialogs.panel(this,"mail",subject,"Internal email",p,"Close","Reply"):-1;
            if(!canReply)Dialogs.view(this,"mail",subject,"Internal email",p);
            if(choice==1)compose(r[0],subject.toLowerCase(Locale.ROOT).startsWith("re:")?subject:"Re: "+subject);
            app.refresh();
        });
    }

    private class MailRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t,Object v,boolean sel,boolean focus,int row,int col) {
            String s=String.valueOf(v);
            boolean unread=row<shown.size()&&shown.get(row)[4].equals("0");
            Color bg=sel?Theme.RED_SOFT:Theme.WHITE;
            if(col==0) {
                JPanel p=new JPanel(new BorderLayout(10,0));
                p.setBackground(bg);
                p.setBorder(new EmptyBorder(9,14,9,8));
                p.add(Theme.avatar(s,36),BorderLayout.WEST);
                JLabel name=Theme.label(s,13,Theme.INK,unread||col==0);
                p.add(name,BorderLayout.CENTER);
                return p;
            }
            if(col==3) {
                JPanel p=new JPanel(new GridBagLayout());
                p.setBackground(bg);
                Color fg=s.equals("Unread")?Theme.BLUE:s.equals("Delivered")?Theme.AMBER:Theme.GREEN;
                Color soft=s.equals("Unread")?Theme.BLUE_SOFT:s.equals("Delivered")?Theme.AMBER_SOFT:Theme.GREEN_SOFT;
                p.add(Theme.pill(s,fg,soft));
                return p;
            }
            super.getTableCellRendererComponent(t,v,sel,false,row,col);
            setBackground(bg);
            setBorder(new EmptyBorder(0,14,0,14));
            setFont(Theme.fit(Theme.font(13,col==1&&unread),s));
            setForeground(col==2?Theme.MUTED:Theme.INK);
            return this;
        }
    }
}
