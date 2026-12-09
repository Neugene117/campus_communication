package campus.ui;
import campus.media.*;
import campus.model.Packet;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

public class CallWindow implements AutoCloseable {
    private final MainFrame app;
    private volatile String id="";private String mode="",name="";
    private JDialog window;private JLabel status,detail;private JPanel tiles,actions,callStage;private JButton micButton,cameraButton;
    private volatile AudioCall audio;private volatile CameraBridge camera;private Ringtone ring;
    private boolean muted=false;private volatile boolean active=false;
    private final Map<Integer,VideoTile> views=new HashMap<>();
    private final Map<Integer,byte[]> latest=new ConcurrentHashMap<>();
    private final Map<Integer,Long> lastFrame=new HashMap<>();
    private final javax.swing.Timer videoTimer=new javax.swing.Timer(180,e->renderFrames());
    private final ExecutorService outgoing=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"call-signaling");t.setDaemon(true);return t;});
    public CallWindow(MainFrame app){this.app=app;videoTimer.start();}
    public void start(ChatPanel.Target target,String type){if(target==null)return;if(!id.isEmpty()){Dialogs.info(app,"Call in progress","You already have a call. End it before starting another one.");return;}request("CALL_START",target.kind(),target.id(),type);}
    private void request(String action,String... values){outgoing.submit(()->{try{app.client.request(action,values);}catch(Exception e){SwingUtilities.invokeLater(()->Theme.error(app,e));}});}
    public void receive(Packet p){String[] a=p.fields();if(p.type().equals("CALL_MEDIA")){
        if(a.length!=4||!active||!id.equals(a[0]))return;try{int from=Integer.parseInt(a[1]);byte[] data=Base64.getDecoder().decode(a[3]);AudioCall current=audio;if(a[2].equals("AUDIO")&&current!=null)current.play(from,data);else if(a[2].equals("VIDEO")&&data.length<=130000)latest.put(from,data);else if(a[2].equals("CAMERA_OFF"))SwingUtilities.invokeLater(()->removeTile(from));}catch(Exception ignored){}return;}
        SwingUtilities.invokeLater(()->event(a));
    }
    private void event(String[] a){if(a.length<2)return;String action=a[0],call=a[1];
        if(action.equals("INCOMING")||action.equals("OUTGOING")){if(!id.isEmpty()&&!id.equals(call))return;id=call;mode=a[2];name=a[3];show(action.equals("INCOMING"));return;}
        if(!id.equals(call))return;
        switch(action){case "ACCEPTED" -> {stopRing();show(false);connect();}
            case "PARTICIPANTS" -> {int count=Integer.parseInt(a[2]);if(count>=2)connect();if(status!=null)status.setText(count+" participants · "+(count>=2?"Connected":"Waiting for participants"));}
            case "NOTICE" -> {if(detail!=null)detail.setText(a[2]);}
            case "LEFT" -> {int who=Integer.parseInt(a[2]);if(audio!=null)audio.remove(who);latest.remove(who);VideoTile tile=views.remove(who);if(tile!=null){tiles.remove(tile);tiles.revalidate();tiles.repaint();}}
            case "ENDED" -> {String reason=a[2];reset();Toast.show("Call ended",reason,null);}
        }
    }
    private void show(boolean incoming){
        if(window!=null)window.dispose();
        if(incoming&&(app.getExtendedState()&Frame.ICONIFIED)!=0)app.setExtendedState(app.getExtendedState()&~Frame.ICONIFIED);
        views.clear();
        window=new JDialog(app,(mode.equals("VIDEO")?"Video":"Voice")+" call · Campus Connect",false);
        window.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){end();}});
        JPanel root=Theme.panel(new BorderLayout(0,14),Theme.WHITE);
        root.setBorder(new EmptyBorder(24,28,24,28));
        JPanel top=Theme.vertical(Theme.WHITE);
        JLabel kind=Theme.pill(mode.equals("VIDEO")?"VIDEO CALL":"VOICE CALL",Theme.RED,Theme.RED_SOFT);
        kind.setIcon(Icons.of(mode.equals("VIDEO")?"video":"phone",13,Theme.RED));
        kind.setIconTextGap(6);
        kind.setAlignmentX(.5f);
        top.add(kind);
        top.add(Box.createVerticalStrut(12));
        JLabel title=Theme.heading(name,24);
        title.setAlignmentX(.5f);
        top.add(title);
        top.add(Box.createVerticalStrut(6));
        status=Theme.label(incoming?"Incoming "+mode.toLowerCase()+" call":"Calling…",14,Theme.GREEN,true);
        status.setAlignmentX(.5f);
        top.add(status);
        root.add(top,BorderLayout.NORTH);
        tiles=Theme.panel(new GridLayout(0,2,10,10),Theme.BG);
        JPanel center=Theme.panel(new BorderLayout(0,12),Theme.WHITE);
        detail=Theme.label(incoming?"Accept or decline this call":"Waiting for the other participants to answer",13,Theme.MUTED,false);
        detail.setHorizontalAlignment(SwingConstants.CENTER);
        center.add(detail,BorderLayout.SOUTH);
        callStage=Theme.panel(new BorderLayout(),Theme.WHITE);
        JComponent halo=new JComponent(){
            {setPreferredSize(new Dimension(170,170));}
            @Override protected void paintComponent(Graphics raw){
                Graphics2D g=(Graphics2D)raw.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                int s=Math.min(getWidth(),getHeight()),x=(getWidth()-s)/2,y=(getHeight()-s)/2;
                g.setColor(new Color(254,242,242));g.fillOval(x,y,s,s);
                g.setColor(new Color(254,226,226));g.fillOval(x+14,y+14,s-28,s-28);
                g.dispose();
                Theme.paintAvatar((Graphics2D)raw,name,x+30,y+30,s-60);
            }
        };
        JPanel avatarWrap=Theme.panel(new GridBagLayout(),Theme.WHITE);
        avatarWrap.add(halo);
        callStage.add(avatarWrap);
        center.add(callStage,BorderLayout.CENTER);
        root.add(center,BorderLayout.CENTER);
        actions=Theme.panel(new FlowLayout(FlowLayout.CENTER,12,0),Theme.WHITE);
        root.add(actions,BorderLayout.SOUTH);
        if(incoming){
            JButton yes=Theme.button("Accept","phone",Theme.Style.SUCCESS);
            JButton no=Theme.button("Decline","phoneOff",Theme.Style.PRIMARY);
            for(JButton b:new JButton[]{yes,no})b.setPreferredSize(new Dimension(150,44));
            yes.addActionListener(e->{yes.setEnabled(false);no.setEnabled(false);stopRing();request("CALL_ANSWER",id,"YES");});
            no.addActionListener(e->{stopRing();request("CALL_ANSWER",id,"NO");});
            actions.add(no);actions.add(yes);
            ring=new Ringtone(Ringtone.get(app.user.username()));
        }
        else controls();
        window.setContentPane(root);
        window.setSize(500,470);
        window.setLocationRelativeTo(app);
        window.setVisible(true);
        window.toFront();
    }
    private void controls(){
        actions.removeAll();
        micButton=Theme.button(muted?"Unmute mic":"Mute mic",muted?"micOff":"mic",Theme.Style.SECONDARY);
        micButton.setEnabled(active);
        micButton.addActionListener(e->{muted=!muted;if(audio!=null)audio.mute(muted);micButton.setText(muted?"Unmute mic":"Mute mic");micButton.setIcon(Icons.of(muted?"micOff":"mic",16,micButton.getForeground()));});
        actions.add(micButton);
        if(mode.equals("VIDEO")){
            cameraButton=Theme.button(camera==null?"Start camera":"Stop camera",camera==null?"video":"videoOff",Theme.Style.SECONDARY);
            cameraButton.setEnabled(active);
            cameraButton.addActionListener(e->toggleCamera());
            actions.add(cameraButton);
        }
        JButton end=Theme.button("End call","phoneOff",Theme.Style.PRIMARY);
        end.addActionListener(e->end());
        actions.add(end);
        for(Component c:actions.getComponents())c.setPreferredSize(new Dimension(Math.max(140,c.getPreferredSize().width),44));
        actions.revalidate();
        actions.repaint();
    }
    private void connect(){if(active)return;active=true;stopRing();status.setText("Connected · "+mode.toLowerCase()+" call");detail.setText(mode.equals("VIDEO")?"Click Start camera to share video":"Microphone is on · use headphones to avoid echo");
        if(mode.equals("VIDEO")){callStage.removeAll();callStage.add(Theme.scroll(tiles));window.setSize(720,530);window.setLocationRelativeTo(app);callStage.revalidate();callStage.repaint();}
        audio=new AudioCall(data->send("AUDIO",data),msg->SwingUtilities.invokeLater(()->{if(active&&detail!=null)detail.setText(msg);}));controls();}
    private void toggleCamera(){if(camera!=null){camera.close();camera=null;send("CAMERA_OFF",new byte[]{1});cameraButton.setText("Start camera");cameraButton.setIcon(Icons.of("video",16,cameraButton.getForeground()));detail.setText("Camera off");latest.remove(app.user.id());VideoTile tile=views.remove(app.user.id());if(tile!=null){tiles.remove(tile);tiles.revalidate();tiles.repaint();}return;}
        try{camera=new CameraBridge(data->{if(!active)return;latest.put(app.user.id(),data);send("VIDEO",data);},msg->SwingUtilities.invokeLater(()->{if(active&&detail!=null)detail.setText(msg);}));cameraButton.setText("Stop camera");cameraButton.setIcon(Icons.of("videoOff",16,cameraButton.getForeground()));detail.setToolTipText(camera.url());}catch(Exception e){Theme.error(window,e);}}
    private void send(String kind,byte[] data){String call=id;if(!active||call.isEmpty())return;try{app.client.media(call,kind,Base64.getEncoder().encodeToString(data));}catch(IOException ignored){}}
    private void removeTile(int who){latest.remove(who);lastFrame.remove(who);VideoTile tile=views.remove(who);if(tile!=null&&tiles!=null){tiles.remove(tile);tiles.revalidate();tiles.repaint();}}
    private void renderFrames(){if(!active||!mode.equals("VIDEO")||tiles==null)return;for(int who:new ArrayList<>(lastFrame.keySet()))if(System.currentTimeMillis()-lastFrame.get(who)>2500)removeTile(who);for(var entry:new ArrayList<>(latest.entrySet())){int who=entry.getKey();byte[] bytes=entry.getValue();if(!latest.remove(who,bytes))continue;try{BufferedImage frame=decodeFrame(bytes);if(frame==null)continue;VideoTile tile=views.get(who);if(tile==null){tile=new VideoTile(who==app.user.id()?"You":"Participant #"+who);views.put(who,tile);tiles.add(tile);tiles.revalidate();}lastFrame.put(who,System.currentTimeMillis());tile.image=frame;tile.repaint();}catch(Exception ignored){}}}
    private BufferedImage decodeFrame(byte[] bytes)throws IOException {try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){var readers=ImageIO.getImageReaders(input);if(!readers.hasNext())return null;var reader=readers.next();try{reader.setInput(input);if(reader.getWidth(0)>1920||reader.getHeight(0)>1080)return null;return reader.read(0);}finally{reader.dispose();}}}
    public void ringtoneSettings(){
        JComboBox<String> choices=Theme.combo(new JComboBox<>(Ringtone.NAMES));
        choices.setSelectedItem(Ringtone.get(app.user.username()));
        JButton preview=Theme.button("Preview","volume",Theme.Style.SECONDARY);
        final Ringtone[] test={null};
        preview.addActionListener(e->{if(test[0]!=null)test[0].close();test[0]=new Ringtone((String)choices.getSelectedItem());});
        JPanel ring=Theme.transparent(new BorderLayout(10,0));
        ring.add(choices,BorderLayout.CENTER);
        ring.add(preview,BorderLayout.EAST);
        JCheckBox sound=Theme.check(new JCheckBox("Play a sound when a message arrives",Notifier.soundOn(app.user.username())));
        JButton test2=Theme.button("Test","bell",Theme.Style.SECONDARY);
        test2.addActionListener(e->Notifier.chime());
        JPanel msg=Theme.transparent(new BorderLayout(10,0));
        msg.add(sound,BorderLayout.CENTER);
        msg.add(test2,BorderLayout.EAST);
        Form form=new Form(1)
            .field("Incoming call ringtone",true,ring,"Plays on this computer when someone calls you.")
            .field("New messages",false,msg,"A short chime and a pop-up in the corner of the screen.");
        boolean ok=Dialogs.form(app,"music","Ringtones & sounds","Choose how Campus Connect sounds for "+app.user.name(),form,"Save");
        if(test[0]!=null)test[0].close();
        if(ok){Ringtone.save(app.user.username(),(String)choices.getSelectedItem());Notifier.setSoundOn(app.user.username(),sound.isSelected());Toast.show("Sounds saved","Ringtone: "+choices.getSelectedItem()+(sound.isSelected()?" · message sound on":" · message sound off"),null);}
    }
    private void end(){String call=id;if(!call.isEmpty()){stopRing();request("CALL_END",call);}}
    private void stopRing(){if(ring!=null){ring.close();ring=null;}}
    private void reset(){active=false;id="";stopRing();if(audio!=null){audio.close();audio=null;}if(camera!=null){camera.close();camera=null;}latest.clear();views.clear();lastFrame.clear();muted=false;if(window!=null){window.dispose();window=null;}}
    public void close(){reset();videoTimer.stop();outgoing.shutdownNow();}
    private static class VideoTile extends JPanel {BufferedImage image;final String label;VideoTile(String label){this.label=label;setPreferredSize(new Dimension(260,200));setBackground(new Color(35,47,61));}protected void paintComponent(Graphics g){super.paintComponent(g);if(image!=null){double scale=Math.min((double)getWidth()/image.getWidth(),(double)getHeight()/image.getHeight());int w=(int)(image.getWidth()*scale),h=(int)(image.getHeight()*scale);g.drawImage(image,(getWidth()-w)/2,(getHeight()-h)/2,w,h,null);}g.setColor(Color.WHITE);g.drawString(label,12,getHeight()-12);}}
}
