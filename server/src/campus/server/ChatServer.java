package campus.server;
import campus.dao.*;
import campus.model.*;
import campus.config.*;
import campus.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.file.Path;
public class ChatServer {
    private static final int MAX_CONNECTIONS=200;
    private static final Packet CHANGED=Packet.of("EVENT",0,"CHANGED");
    /** DENIED status sent to a signed-in user whose account was deleted; the client signs out at once. */
    static final String ACCOUNT_DELETED="DELETED";
    private static final String DELETED_MESSAGE="Your account has been deleted by the administrator. It has been removed from Campus Connect permanently.";
    private final UserDAO users=new UserDAO();
    private final GroupDAO groups=new GroupDAO();
    private final MessageDAO messages=new MessageDAO();
    private final EmailDAO emails=new EmailDAO();
    private final ClientDAO clients=new ClientDAO();
    private final Set<Session> connections=ConcurrentHashMap.newKeySet();
    private final ConcurrentMap<Integer,Session> online=new ConcurrentHashMap<>();
    private final CallService calls=new CallService(new CallService.Network(){
        public boolean online(int id){return online.containsKey(id);}
        public void send(int id,Packet packet){Session s=online.get(id);if(s!=null)s.push(packet);}
    });
    private final DeviceRegistry devices=new DeviceRegistry(clients,this::accessRequested,this::scanFinished,this::devicesChanged);
    private final ExecutorService workers=Executors.newCachedThreadPool(LanScanner.daemon("campus-session"));
    private final Semaphore slots=new Semaphore(MAX_CONNECTIONS);
    private int port;
    private volatile int webPort,webHttpPort;
    private AppDownloadServer downloadApp;
    private DiscoveryResponder discovery;
    public void start()throws Exception {start(()->{});}
    public void start(Runnable ready)throws Exception {
        Properties p=Settings.load("server");
        try(var c=connection.connect()) {
            System.out.println("MySQL connected: "+c.getCatalog());
        }
        clients.ensureSchema();
        try {
            users.installDeleteTrigger();
        }
        catch(java.sql.SQLException e) {
            System.err.println("  Could not create the database trigger "+UserDAO.DELETE_TRIGGER+" ("+e.getMessage()+"). Delete accounts on the Admin page; deleting them directly in MySQL may fail.");
        }
        devices.reload();
        port=Settings.number(p,"server.port",5050);
        int discoveryPort=Settings.number(p,"discovery.port",5051), downloadPort=Settings.number(p,"download.port",5052);
        String bind=p.getProperty("server.bind","0.0.0.0");
        try(ServerSocket listener=new ServerSocket()) {
            listener.setReuseAddress(true);
            try {
                listener.bind(new InetSocketAddress(bind,port));
            }
            catch(BindException e) {
                throw new BindException("Port "+port+" is already in use. Campus Connect server may already be running on this computer.");
            }
            System.out.println("Campus Connect server listening on "+bind+":"+port);
            for(String ip:NetworkInfo.addresses())System.out.println("  Server address for client computers: "+ip+":"+port);
            try {
                discovery=new DiscoveryResponder(discoveryPort,port,devices);
                discovery.start();
                System.out.println("  Automatic discovery: UDP "+discoveryPort);
            }
            catch(IOException e) {
                System.err.println("  Automatic discovery disabled (UDP "+discoveryPort+"): "+e.getMessage());
            }
            downloadApp=new AppDownloadServer(downloadPort,port,devices);
            if(downloadPort>0)try {
                downloadApp.start();
                webPort=downloadPort;
                for(String ip:NetworkInfo.addresses())System.out.println("  App download for approved computers: http://"+ip+":"+downloadPort);
            }
            catch(IOException e) {
                System.err.println("  App download page disabled (TCP "+downloadPort+"): "+e.getMessage());
            }
            startWeb(p);
            watchAccounts();
            ready.run();
            while(true) {
                Socket socket=listener.accept();
                if(!slots.tryAcquire()) {
                    closeQuietly(socket);
                    continue;
                }
                workers.execute(()-> {
                    Session session=new Session(socket);
                    connections.add(session);
                    try {
                        session.run();
                    }
                    finally {
                        connections.remove(session);
                        slots.release();
                    }
                });
            }
        }
    }
    private volatile String webAddress="",loginAddress="",downloadAddress="";
    /** A name from server.properties such as ines.ne; empty when it is switched off (empty value) or not valid. */
    private static String webName(Properties p,String key,String standard) {
        String n=p.getProperty(key,standard).trim().toLowerCase(Locale.ROOT);
        if(n.endsWith("."))n=n.substring(0,n.length()-1);
        if(n.isEmpty())return "";
        if(n.length()<=253&&n.matches("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*"))return n;
        System.err.println("  "+key+"=\""+n+"\" is not a valid name; it is ignored.");
        return "";
    }
    private void startWeb(Properties p) {
        int https=Settings.number(p,"web.port",443);
        if(https<=0)return;
        Path root=WebGateway.findRoot();
        if(root==null) {
            System.err.println("  Browser version disabled: the web folder was not found.");
            return;
        }
        String name=webName(p,"web.name","campus"),login=webName(p,"web.login.name","ines.ne"),download=webName(p,"web.download.name","eugene.ne");
        List<String> answered=new ArrayList<>();
        for(String n:new String[]{name,login,download})if(!n.isEmpty()&&!answered.contains(n))answered.add(n);
        boolean named=!answered.isEmpty()&&new NameResponder(answered).start();
        int dnsPort=Settings.number(p,"dns.port",53);
        List<String> upstream=new ArrayList<>();
        for(String u:p.getProperty("dns.upstream","").split(","))if(!u.isBlank())upstream.add(u.trim());
        boolean dns=dnsPort>0&&!answered.isEmpty()&&new DnsResponder(answered,dnsPort,upstream).start();
        List<String> certNames=new ArrayList<>();
        String self=NetworkInfo.hostName().toLowerCase(Locale.ROOT);
        if(!self.isEmpty())certNames.add(self);
        certNames.addAll(answered);
        if(!name.isEmpty()&&!name.contains("."))certNames.add(name+".local");
        try {
            WebGateway web=new WebGateway(port,root);
            web.preferHost(named&&!name.isEmpty()?name:null);
            web.downloadPort=webPort;
            web.downloads=downloadApp;
            web.loginName=login;
            web.downloadName=download;
            web.start(https,Settings.number(p,"web.port.fallback",5443),Settings.number(p,"web.http.port",80),Settings.number(p,"web.http.port.fallback",8080),certNames);
            webHttpPort=web.httpPort();
            AppDownloadServer.webHttpPort=webHttpPort;
            List<String> webNames=new ArrayList<>();
            for(String n:new String[]{login,download})if(!n.isEmpty()&&!webNames.contains(n))webNames.add(n);
            if(discovery!=null)discovery.names=String.join(",",webNames);
            downloadApp.names=webNames;
            System.setProperty("campus.webNames",String.join(",",webNames));
            // The names on this computer itself: written directly when the server runs as administrator,
            // otherwise the sign-in window offers to set them up (Windows asks for permission once).
            boolean here=!webNames.isEmpty()&&campus.net.HostNames.write("127.0.0.1",webNames);
            webAddress=web.address(named&&!name.isEmpty()?name:NetworkInfo.hostName());
            loginAddress=login.isEmpty()?"":web.address(login);
            downloadAddress=download.isEmpty()?"":web.address(download);
            AppDownloadServer.webApp=webAddress;
            System.out.println("  Browser version (nothing to install on clients): "+webAddress);
            for(String ip:NetworkInfo.addresses())System.out.println("    or "+web.address(ip)+"   (desktop app: "+web.address(ip)+"/download)");
            if(!login.isEmpty())System.out.println("  Sign-in page by name: "+loginAddress);
            if(!download.isEmpty())System.out.println("  Desktop app download by name: "+downloadAddress
                    +(AppDownloadServer.setupFile()==null?"   [installer not built yet: run client\\build-client-package.ps1]":""));
            if(!webNames.isEmpty())System.out.println(here?"  This computer opens "+String.join(" and ",webNames)+" (hosts file).":"  This computer does not know "+String.join(" and ",webNames)+" yet: the sign-in window offers to set them up.");
            System.out.println("  Client computers: the desktop app offers to set up these names; browser-only computers use campus-names.cmd from the download page.");
            if(dns)System.out.println("  DNS server for these names: UDP "+dnsPort+" (only for computers that use this computer as DNS server, e.g. set in the router's DHCP settings: see README, section 5).");
            if(webHttpPort>0&&webHttpPort!=80&&(!login.isEmpty()||!download.isEmpty()))
                System.err.println("  Note: port 80 is in use by another program, so the names need the port: "+loginAddress+" and "+downloadAddress);
        }
        catch(Exception e) {
            System.err.println("  Browser version disabled: "+e.getMessage());
        }
    }
    private static String refusal(String status,String ip) {
        return status.equals(DeviceRegistry.BLOCKED)
                ?"This computer ("+ip+") has been blocked by the Campus Connect administrator."
                :"This computer ("+ip+") is waiting for administrator approval. Ask the administrator to approve it in Campus Connect > Admin.";
    }
    private final ConcurrentMap<String,Deque<Long>> registrations=new ConcurrentHashMap<>();
    private boolean registrationAllowed(String computer) {
        Deque<Long> times=registrations.computeIfAbsent(computer,k->new ArrayDeque<>());
        synchronized(times) {
            long now=System.currentTimeMillis();
            while(!times.isEmpty()&&now-times.peekFirst()>3_600_000)times.pollFirst();
            if(times.size()>=5)return false;
            times.addLast(now);
            return true;
        }
    }
    private static void closeQuietly(Socket s){try{s.close();}catch(IOException ignored){}}
    private void changed() {
        for(Session s:online.values())s.event();
    }
    private void admins(Packet p) {
        for(Session s:online.values()){User u=s.user;if(u!=null&&u.role().equals("Admin")){s.push(p);s.event();}}
    }
    /** Signs out at once whoever is signed in with a deleted account. */
    private boolean signOutDeleted(int id) {
        Session s=online.get(id);
        if(s==null)return false;
        s.accountDeleted();
        return true;
    }
    /**
     * Every few seconds: an account deleted outside Campus Connect (for example directly in MySQL Workbench) is signed
     * out immediately as well. Deletions on the Admin page sign the user out at once without waiting for this check.
     */
    private void watchAccounts() {
        ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor(LanScanner.daemon("campus-accounts"));
        timer.scheduleWithFixedDelay(()-> {
            try {
                Set<Integer> signedIn=new HashSet<>(online.keySet());
                if(signedIn.isEmpty())return;
                signedIn.removeAll(users.existing(signedIn));
                for(int id:signedIn)if(signOutDeleted(id))System.out.println("Account "+id+" was deleted from the database: signed out.");
            }
            catch(Exception e) {
                // The database is briefly unreachable: check again at the next run.
            }
        },3,3,TimeUnit.SECONDS);
    }
    private void accessRequested(String[] device){admins(Packet.of("NOTICE",0,"ACCESS_REQUEST",device[0],device[1]));}
    private void scanFinished(String summary){admins(Packet.of("NOTICE",0,"SCAN_DONE",summary));}
    private void devicesChanged(){enforce();for(Session s:online.values()){User u=s.user;if(u!=null&&u.role().equals("Admin"))s.event();}}
    private void enforce() {
        for(Session s:connections) {
            if(s.identified&&!devices.permitted(s.peer()))s.kick(devices.status(s.peer()));
        }
    }
    private Map<String,List<String>> signedIn() {
        Map<String,List<String>> map=new HashMap<>();
        for(Session s:online.values()){User u=s.user;if(u!=null)map.computeIfAbsent(s.deviceId!=null&&!devices.isServerAddress(s.ip)?s.deviceId:s.ip,k->new ArrayList<>()).add(u.username());}
        return map;
    }
    private class Session {
        final Socket socket;
        volatile InetAddress address;
        volatile String ip;
        volatile DataOutputStream out;
        volatile User user;
        volatile boolean closed,identified;
        volatile String deviceId,hostname="";
        int failures;
        DeviceRegistry.Peer peer(){return new DeviceRegistry.Peer(address,deviceId,hostname);}
        boolean sameComputer(Session other){return deviceId!=null?deviceId.equals(other.deviceId):ip.equals(other.ip);}
        final BlockingQueue<Packet> outbox=new LinkedBlockingQueue<>();
        final AtomicBoolean eventQueued=new AtomicBoolean();
        Session(Socket socket) {
            this.socket=socket;
            this.address=socket.getInetAddress();
            this.ip=address.getHostAddress();
        }
        synchronized void send(Packet packet)throws IOException {
            if(out==null)throw new IOException("Not connected");
            packet.write(out);
        }
        void push(Packet p) {
            if(closed)return;
            if(p.type().equals("CALL_MEDIA")&&outbox.size()>48)return;
            outbox.offer(p);
        }
        void event() {
            if(eventQueued.compareAndSet(false,true))push(CHANGED);
        }
        void kick(String status) {
            try {
                send(Packet.of("DENIED",0,status.equals(DeviceRegistry.BLOCKED)?status:DeviceRegistry.PENDING,ip,status.equals(DeviceRegistry.BLOCKED)?refusal(status,ip):"The administrator removed access for this computer ("+ip+")."));
            }
            catch(IOException ignored) {
            }
            close();
        }
        void close() {
            closed=true;
            closeQuietly(socket);
        }
        void accountDeleted() {
            try {
                send(Packet.of("DENIED",0,ACCOUNT_DELETED,ip,DELETED_MESSAGE));
            }
            catch(IOException ignored) {
            }
            close();
        }
        private void writeLoop() {
            try {
                while(!closed) {
                    Packet p=outbox.poll(1,TimeUnit.SECONDS);
                    if(p==null)continue;
                    if(p==CHANGED)eventQueued.set(false);
                    send(p);
                }
            }
            catch(IOException|InterruptedException e) {
                close();
            }
        }
        private void refuse(String status,DataInputStream in) {
            String s=status.equals(DeviceRegistry.BLOCKED)?status:DeviceRegistry.PENDING;
            try {
                send(Packet.of("DENIED",0,s,ip,refusal(s,ip)));
                socket.shutdownOutput();
                socket.setSoTimeout(2000);
                byte[] skip=new byte[4096];int total=0;
                for(int n;(n=in.read(skip))>=0&&(total+=n)<65536;);
            }
            catch(IOException ignored) {
            }
        }
        void run() {
            try(socket) {
                socket.setTcpNoDelay(true);
                out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
                DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                socket.setSoTimeout(5000);
                Packet first=Packet.read(in);
                if(first.type().equals("VIA_WEB")&&socket.getInetAddress().isLoopbackAddress()) {
                    String[] w=first.fields();
                    if(w.length!=3||!(NetworkInfo.isIPv4(w[0])||w[0].matches("[0-9a-fA-F:.%A-Za-z]+")))return;
                    DeviceRegistry.Peer said=new DeviceRegistry.Peer(InetAddress.getByName(w[0]),w[1].isEmpty()?null:w[1],w[2]);
                    address=said.address();
                    ip=address.getHostAddress();
                    deviceId=said.deviceId();
                    hostname=said.hostname();
                    first=null;
                }
                else if(first.type().equals("HELLO")) {
                    String[] h=first.fields();
                    DeviceRegistry.Peer said=new DeviceRegistry.Peer(socket.getInetAddress(),h.length>0?h[0]:null,h.length>1?h[1]:"");
                    deviceId=said.deviceId();
                    hostname=said.hostname();
                    first=null;
                }
                identified=true;
                devices.noteApp(peer());
                if(!devices.permitted(peer())) {
                    refuse(devices.status(peer()),in);
                    return;
                }
                socket.setSoTimeout(35000);
                workers.execute(this::writeLoop);
                while(true) {
                    Packet p=first!=null?first:Packet.read(in);
                    first=null;
                    if(!devices.permitted(peer())){kick(devices.status(peer()));break;}
                    try {
                        handle(p);
                    }
                    catch(IllegalArgumentException e) {
                        send(Packet.of("ERROR",p.id(),e.getMessage()==null?"Invalid request":e.getMessage()));
                    }
                    catch(java.sql.SQLException e) {
                        System.err.println("SQL: "+e.getMessage());
                        send(Packet.of("ERROR",p.id(),"Database request failed. Check server console."));
                    }
                    catch(Exception e) {
                        System.err.println(e);
                        send(Packet.of("ERROR",p.id(),"Request failed."));
                    }
                }
            }
            catch(IOException ignored) {
            }
            finally {
                closed=true;
                User u=user;
                if(u!=null&&online.remove(u.id(),this)) {
                    calls.disconnect(u.id());
                    try {
                        users.lastSeen(u.id());
                    }
                    catch(Exception ignored) {
                    }
                    changed();
                }
                close();
            }
        }
        void admin(){check(user!=null&&user.role().equals("Admin"),"Administrator access required");}
        void ok(Packet p,String... fields)throws IOException {
            send(Packet.of("OK",p.id(),fields));
        }
        void result(Packet p,List<String[]> rows)throws IOException {
            send(Packet.rows("OK",p.id(),rows));
        }
        String device(String[] a,int count) {
            check(a.length==count&&!a[0].isBlank(),"Select a computer");
            check(a[0].startsWith("#")||NetworkInfo.isIPv4(a[0]),"Enter a valid IPv4 address");
            check(a[0].startsWith("#")||!devices.isServerAddress(a[0]),"This is the server computer; it always has access");
            return a[0];
        }
        void handle(Packet p)throws Exception {
            String[] a=p.fields();
            if(p.type().equals("PING")) {
                ok(p,"Campus Connect");
                return;
            }
            if(p.type().equals("HELLO")||p.type().equals("VIA_WEB"))return;
            if(p.type().equals("REGISTER")) {
                check(user==null,"Sign out before creating another account");
                check(a.length==4,"Invalid account details");
                String username=a[0].trim(),name=a[1].trim().replaceAll("\\s+"," "),role=a[2],secret=a[3];
                check(username.matches("[A-Za-z0-9._-]{3,60}"),"Username: 3 to 60 letters, digits, dots, dashes or underscores (no spaces)");
                check(!name.isEmpty()&&name.length()<=100,"Enter your full name (up to 100 characters)");
                check(role.equals("Student")||role.equals("Lecturer"),"Choose Student or Lecturer");
                check(secret.length()>=8&&secret.length()<=200,"The password must have at least 8 characters");
                check(registrationAllowed(deviceId!=null?deviceId:ip),"Too many new accounts from this computer. Try again in an hour.");
                if(!users.create(username,name,role,campus.service.Passwords.hash(secret)))throw new IllegalArgumentException("The username \""+username+"\" is already taken. Choose another one.");
                System.out.println("New account "+username+" ("+role+") created from "+(hostname==null||hostname.isEmpty()?ip:hostname+" "+ip));
                ok(p);
                changed();
                return;
            }
            if(p.type().equals("LOGIN")) {
                check(user==null,"Already logged in");
                check(a.length==2&&a[0].length()<=60&&a[1].length()<=200,"Invalid credentials");
                User found=users.authenticate(a[0],a[1]);
                if(found==null) {
                    failures++;
                    send(Packet.of("ERROR",p.id(),"Incorrect username or password"));
                    if(failures>=5)close();
                    return;
                }
                Session previous=online.get(found.id());
                if(previous!=null&&previous!=this&&sameComputer(previous)) {
                    if(online.remove(found.id(),previous)){calls.disconnect(found.id());previous.close();}
                }
                if(online.putIfAbsent(found.id(),this)!=null)throw new IllegalArgumentException("Account is already signed in on another computer");
                user=found;
                ok(p,""+found.id(),found.name(),found.role(),found.username());
                changed();
                return;
            }
            check(user!=null,"Please sign in first");
            int me=user.id();
            switch(p.type()) {
                case "NET_STATE" -> {admin();String[] s=devices.scanState();ok(p,s[0],s[1],s[2],""+port,s[3],webPort>0?""+webPort:"",webAddress,loginAddress,downloadAddress,webHttpPort>0?""+webHttpPort:"");}
                case "DEVICES" -> {admin();result(p,devices.rows(signedIn()));}
                case "DEVICE_PROBE" -> {admin();check(a.length==1&&NetworkInfo.isIPv4(a[0].trim()),"Enter a complete IPv4 address, for example 192.168.1.25");ok(p,devices.probe(a[0].trim()));}
                case "SCAN" -> {admin();ok(p,devices.scan(a.length==1&&a[0].equals("force"))?"STARTED":"SKIPPED");}
                case "DEVICE_APPROVE" -> {admin();check(a.length==2,"Invalid computer");devices.approve(device(new String[]{a[0]},1),a[1]);ok(p);changed();}
                case "DEVICE_BLOCK","DEVICE_REMOVE" -> {
                    admin();String target=device(a,1);
                    check(!devices.refersTo(target,peer()),"You cannot remove access from the computer you are using");
                    if(p.type().equals("DEVICE_BLOCK"))devices.block(target);else devices.remove(target);
                    enforce();ok(p);changed();
                }
                case "DEVICE_RENAME" -> {admin();check(a.length==2,"Invalid computer");devices.rename(device(new String[]{a[0]},1),a[1]);ok(p);changed();}
                case "USERS" -> {
                    admin();
                    var rows=users.accounts();
                    for(int i=0;i<rows.size();i++) {
                        String[] x=Arrays.copyOf(rows.get(i),6);
                        x[5]=online.containsKey(Integer.parseInt(x[0]))?"1":"0";
                        rows.set(i,x);
                    }
                    result(p,rows);
                }
                case "USER_DELETE" -> {
                    admin();
                    check(a.length==1&&a[0].matches("\\d{1,9}"),"Select an account");
                    int target=Integer.parseInt(a[0]);
                    check(target!=me,"You cannot delete the account you are signed in with.");
                    String deleted=users.deleteAccount(target);
                    check(deleted!=null,"This account no longer exists. Refresh the list.");
                    signOutDeleted(target);
                    System.out.println("Account "+deleted+" deleted permanently by "+user.username()+".");
                    ok(p);
                    changed();
                }
                case "CALL_START" -> {
                    check(a.length==3,"Invalid call");boolean group=isGroup(a[0]);long target=Long.parseLong(a[1]);
                    List<Integer> ids=new ArrayList<>();String title=user.name(), destination="Conversation";
                    if(group){for(String[] r:groups.members(me,target))ids.add(Integer.parseInt(r[0]));
                        for(String[] r:groups.list(me))if(r[0].equals(a[1])){title=user.name()+" • "+r[1];destination=r[1];}
                    }else{check(target>0&&target<=Integer.MAX_VALUE&&target!=me,"Invalid recipient");ids.add((int)target);Session other=online.get((int)target);User u=other==null?null:other.user;if(u!=null)destination=u.name();}
                    ok(p,calls.start(me,a[2],title,destination,ids));
                }
                case "CALL_ANSWER" -> {check(a.length==2,"Invalid answer");calls.answer(me,a[0],a[1].equals("YES"));ok(p);}
                case "CALL_END" -> {check(a.length==1,"Invalid call");calls.leave(me,a[0]);ok(p);}
                case "CALL_MEDIA" -> {if(a.length==3)calls.media(me,a[0],a[1],a[2]);}

                case "CONTACTS" -> {
                    var rows=users.contacts(me);
                    for(int i=0;i<rows.size();i++) {
                        String[] r=rows.get(i);
                        String[] x=Arrays.copyOf(r,7);
                        x[6]=online.containsKey(Integer.parseInt(r[0]))?"1":"0";
                        rows.set(i,x);
                    }
                    result(p,rows);
                }
                case "GROUPS" -> result(p,groups.list(me));
                case "CREATE_GROUP" -> {
                    check(a.length>=1,"Missing group name");
                    int[] members=new int[a.length-1];
                    for(int i=1;i<a.length;i++)members[i-1]=Integer.parseInt(a[i]);
                    ok(p,""+groups.create(me,a[0],members));
                    changed();
                }
                case "MEMBERS" -> {
                    check(a.length==1,"Invalid group");
                    result(p,groups.members(me,Long.parseLong(a[0])));
                }
                case "ADD_MEMBER","REMOVE_MEMBER" -> {
                    check(a.length==2,"Invalid membership");
                    groups.change(me,Long.parseLong(a[0]),Integer.parseInt(a[1]),p.type().equals("ADD_MEMBER"));
                    ok(p);
                    changed();
                }
                case "SEND" -> {
                    check(a.length==5,"Invalid message");
                    ok(p,""+messages.send(me,isGroup(a[0]),Long.parseLong(a[1]),a[2],a[3],a[4]));
                    changed();
                }
                case "HISTORY" -> {
                    check(a.length==3||a.length==4,"Invalid history request");
                    result(p,messages.history(me,isGroup(a[0]),Long.parseLong(a[1]),Long.parseLong(a[2]),a.length==4?Long.parseLong(a[3]):0));
                }
                case "PENDING" -> result(p,messages.pending(me));
                case "DELIVERED","READ" -> {
                    int count=0;
                    for(String[] row:p.rows()) {
                        check(row.length==1,"Invalid receipt");
                        count+=messages.ack(me,Long.parseLong(row[0]),p.type().equals("READ"));
                    }
                    ok(p);
                    if(count>0)changed();
                }
                case "SEND_EMAIL" -> {
                    check(a.length==3,"Invalid email");
                    emails.send(me,Integer.parseInt(a[0]),a[1],a[2]);
                    ok(p);
                    changed();
                }
                case "INBOX","SENT" -> result(p,emails.list(me,p.type().equals("SENT")));
                case "OPEN_EMAIL" -> {
                    check(a.length==1,"Invalid email");
                    result(p,emails.open(me,Long.parseLong(a[0])));
                }
                default -> throw new IllegalArgumentException("Unknown command");
            }
        }
    }
    private static boolean isGroup(String s) {
        check(s.equals("G")||s.equals("P"),"Unknown conversation type");
        return s.equals("G");
    }
    private static void check(boolean yes,String message) {
        if(!yes)throw new IllegalArgumentException(message);
    }
}
