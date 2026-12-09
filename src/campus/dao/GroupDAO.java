package campus.dao;
import campus.config.connection;
import java.sql.*;
import java.util.*;
public class GroupDAO extends DAO {
    public List<String[]> list(int me)throws SQLException {
        return query("SELECT g.id,g.name,g.owner_id,(SELECT COUNT(*) FROM group_members x WHERE x.group_id=g.id),(SELECT COUNT(*) FROM messages m JOIN message_receipts r ON r.message_id=m.id WHERE m.group_id=g.id AND r.user_id=? AND r.read_at IS NULL) FROM chat_groups g JOIN group_members gm ON gm.group_id=g.id WHERE gm.user_id=? ORDER BY g.name",me,me);
    }
    public long create(int me,String name,int[] members)throws SQLException {
        require(!name.isBlank()&&name.length()<=100,"Group name must be 1–100 characters");
        try(Connection c=connection.connect()) {
            c.setAutoCommit(false);
            try {
                long id=insert(c,"INSERT INTO chat_groups(name,owner_id) VALUES (?,?)",name,me);
                update(c,"INSERT INTO group_members(group_id,user_id) VALUES (?,?)",id,me);
                for(int u:members)if(u!=me)update(c,"INSERT IGNORE INTO group_members(group_id,user_id) VALUES (?,?)",id,u);
                c.commit();
                return id;
            }
            catch(Exception e) {
                c.rollback();
                throw e;
            }
        }
    }
    static boolean member(Connection c,int me,long group)throws SQLException {
        return !query(c,"SELECT 1 FROM group_members WHERE group_id=? AND user_id=?",group,me).isEmpty();
    }
    public List<String[]> members(int me,long group)throws SQLException {
        try(Connection c=connection.connect()) {
            require(member(c,me,group),"Not a group member");
            return query(c,"SELECT u.id,u.full_name,u.role FROM group_members gm JOIN users u ON u.id=gm.user_id WHERE gm.group_id=? ORDER BY u.full_name",group);
        }
    }
    public void change(int me,long group,int user,boolean add)throws SQLException {
        try(Connection c=connection.connect()) {
            c.setAutoCommit(false);
            try {
                require(!query(c,"SELECT id FROM chat_groups WHERE id=? AND owner_id=? FOR UPDATE",group,me).isEmpty(),"Only the group owner can manage members");
                require(user!=me,"The owner cannot be removed");
                if(add)update(c,"INSERT IGNORE INTO group_members(group_id,user_id) VALUES (?,?)",group,user);
                else update(c,"DELETE FROM group_members WHERE group_id=? AND user_id=?",group,user);
                c.commit();
            }
            catch(Exception e) {
                c.rollback();
                throw e;
            }
        }
    }
}
