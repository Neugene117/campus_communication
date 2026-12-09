package campus.server;
import java.util.*;
import java.util.concurrent.*;
import campus.model.Packet;

public class CallService {
    public interface Network { boolean online(int id); void send(int id,Packet p); }
    private final Network net;
    private final Map<String,Room> rooms=new HashMap<>();
    private final Map<Integer,String> busy=new HashMap<>();
    private final ScheduledExecutorService clock=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"call-timeouts");t.setDaemon(true);return t;});
    private static class Room {
        final String id=UUID.randomUUID().toString(); final int host; final String mode,name;
        final Set<Integer> waiting=new HashSet<>(), active=new HashSet<>();
        final Map<String,Long> last=new HashMap<>();
        Room(int host,String mode,String name){this.host=host;this.mode=mode;this.name=name;active.add(host);}
    }
    public CallService(Network net){this.net=net;}
    private void event(int user,String action,String... args){String[] fields=new String[args.length+1];fields[0]=action;System.arraycopy(args,0,fields,1,args.length);net.send(user,Packet.of("CALL_EVENT",0,fields));}
    private void require(boolean yes,String text){if(!yes)throw new IllegalArgumentException(text);}
    public synchronized String start(int host,String mode,String name,Collection<Integer> invitees){return start(host,mode,name,name,invitees);}
    public synchronized String start(int host,String mode,String name,String destination,Collection<Integer> invitees){
        require(mode.equals("VOICE")||mode.equals("VIDEO"),"Invalid call type");
        require(!busy.containsKey(host),"You are already in a call");
        Room r=new Room(host,mode,name);
        for(int id:invitees)if(id!=host&&net.online(id)&&!busy.containsKey(id))r.waiting.add(id);
        require(!r.waiting.isEmpty(),"No available online participants");
        rooms.put(r.id,r);busy.put(host,r.id);
        event(host,"OUTGOING",r.id,mode,destination,Integer.toString(r.waiting.size()));
        for(int id:r.waiting){busy.put(id,r.id);event(id,"INCOMING",r.id,mode,name);}
        clock.schedule(()->expire(r.id),35,TimeUnit.SECONDS);
        return r.id;
    }
    public synchronized void answer(int user,String id,boolean accept){
        Room r=rooms.get(id);require(r!=null&&r.waiting.remove(user),"Call is no longer ringing");
        if(accept){r.active.add(user);event(user,"ACCEPTED",id,r.mode,r.name);broadcast(r,"PARTICIPANTS",id,Integer.toString(r.active.size()));}
        else{busy.remove(user,id);event(user,"ENDED",id,"Declined");event(r.host,"NOTICE",id,"A participant declined");maybeEnd(r);}
    }
    public synchronized void leave(int user,String id){
        Room r=rooms.get(id);if(r==null)return;
        if(user==r.host){finish(r,"Caller ended the call");return;}
        if(r.waiting.remove(user)||r.active.remove(user)){busy.remove(user,id);event(user,"ENDED",id,"You left the call");broadcast(r,"LEFT",id,Integer.toString(user));broadcast(r,"PARTICIPANTS",id,Integer.toString(r.active.size()));maybeEnd(r);}
    }
    public synchronized void disconnect(int user){String id=busy.get(user);if(id!=null)leave(user,id);}
    private synchronized void expire(String id){Room r=rooms.get(id);if(r==null)return;for(int user:r.waiting){busy.remove(user,id);event(user,"ENDED",id,"Missed call");}r.waiting.clear();maybeEnd(r);}
    private void maybeEnd(Room r){if(r.waiting.isEmpty()&&r.active.size()<2)finish(r,"No other participants");}
    private void finish(Room r,String reason){rooms.remove(r.id);Set<Integer> all=new HashSet<>(r.active);all.addAll(r.waiting);for(int u:all){busy.remove(u,r.id);event(u,"ENDED",r.id,reason);}}
    private void broadcast(Room r,String action,String... fields){for(int id:r.active)event(id,action,fields);}
    public void media(int from,String id,String kind,String data){
        List<Integer> targets;
        synchronized(this){Room r=rooms.get(id);if(r==null||!r.active.contains(from)||r.active.size()<2)return;
            int limit=kind.equals("AUDIO")?6000:kind.equals("VIDEO")&&r.mode.equals("VIDEO")?180000:kind.equals("CAMERA_OFF")&&r.mode.equals("VIDEO")?4:0;
            if(limit==0||data.length()>limit||data.isEmpty())return;
            String key=from+kind;long now=System.nanoTime();long gap=kind.equals("AUDIO")?5_000_000L:100_000_000L;
            if(now-r.last.getOrDefault(key,0L)<gap)return;r.last.put(key,now);
            targets=new ArrayList<>(r.active);targets.remove(Integer.valueOf(from));
        }
        for(int target:targets)net.send(target,Packet.of("CALL_MEDIA",0,id,Integer.toString(from),kind,data));
    }
}
