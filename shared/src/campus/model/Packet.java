package campus.model;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public record Packet(String type, int id, List<String[]> rows) {
    public static Packet of(String type, int id, String... fields) {
        return new Packet(type,id,Collections.singletonList(fields));
    }
    public static Packet rows(String type,int id,List<String[]> rows) {
        return new Packet(type,id,rows);
    }
    public String[] fields() {
        return rows.isEmpty()?new String[0]:rows.get(0);
    }
    private static final int MAX_FIELD=1_100_000, MAX_TOTAL=40_000_000;
    private static void put(DataOutputStream out,String s) throws IOException {
        byte[] b=s.getBytes(StandardCharsets.UTF_8);
        if(b.length>MAX_FIELD) throw new IOException("Field too large");
        out.writeInt(b.length);
        out.write(b);
    }
    private static String get(DataInputStream in,int[] total) throws IOException {
        int n=in.readInt();
        if(n<0||n>MAX_FIELD||(total[0]+=n)>MAX_TOTAL) throw new IOException("Invalid packet size");
        byte[] b=new byte[n];
        in.readFully(b);
        return new String(b,StandardCharsets.UTF_8);
    }
    public void write(DataOutputStream out) throws IOException {
        put(out,type);
        out.writeInt(id);
        out.writeInt(rows.size());
        for(String[] row:rows) {
            out.writeInt(row.length);
            for(String s:row) put(out,s==null?"":s);
        }
        out.flush();
    }
    public static Packet read(DataInputStream in) throws IOException {
        int[] total= {
            0
        }
        ;
        String type=get(in,total);
        int id=in.readInt(), n=in.readInt();
        if(n<0||n>10000) throw new IOException("Invalid row count");
        List<String[]> rows=new ArrayList<>();
        for(int i=0;i<n;i++) {
            int m=in.readInt();
            if(m<0||m>30)throw new IOException("Invalid column count");
            String[] row=new String[m];
            for(int j=0;j<m;j++)row[j]=get(in,total);
            rows.add(row);
        }
        return new Packet(type,id,rows);
    }
}
