package campus.dao;
import campus.config.connection;
import java.sql.*;
import java.util.*;
abstract class DAO {
    static PreparedStatement prepare(Connection c,String sql,Object... args) throws SQLException {
        PreparedStatement p=c.prepareStatement(sql);
        for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);
        return p;
    }
    static List<String[]> query(Connection c,String sql,Object...args)throws SQLException {
        try(PreparedStatement p=prepare(c,sql,args);ResultSet r=p.executeQuery()) {
            List<String[]> rows=new ArrayList<>();
            int count=r.getMetaData().getColumnCount();
            while(r.next()) {
                String[] a=new String[count];
                for(int i=0;i<count;i++) {
                    a[i]=r.getString(i+1);
                    if(a[i]==null)a[i]="";
                }
                rows.add(a);
            }
            return rows;
        }
    }
    static List<String[]> query(String sql,Object...args)throws SQLException {
        try(Connection c=connection.connect()) {
            return query(c,sql,args);
        }
    }
    static int update(Connection c,String sql,Object...args)throws SQLException {
        try(PreparedStatement p=prepare(c,sql,args)) {
            return p.executeUpdate();
        }
    }
    static int update(String sql,Object...args)throws SQLException {
        try(Connection c=connection.connect()) {
            return update(c,sql,args);
        }
    }
    static long insert(Connection c,String sql,Object...args)throws SQLException {
        try(PreparedStatement p=c.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS)) {
            for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);
            p.executeUpdate();
            try(ResultSet r=p.getGeneratedKeys()) {
                if(r.next())return r.getLong(1);
                throw new SQLException("No generated key");
            }
        }
    }
    static void require(boolean yes,String message) {
        if(!yes)throw new IllegalArgumentException(message);
    }
}
