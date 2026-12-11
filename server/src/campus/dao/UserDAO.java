package campus.dao;
import campus.model.User;
import campus.service.Passwords;
import java.sql.*;
import java.util.*;
public class UserDAO extends DAO {
    public User authenticate(String username,String password)throws SQLException {
        var rows=query("SELECT id,username,full_name,role,password_hash FROM users WHERE username=?",username);
        if(rows.isEmpty())return null;
        String[] a=rows.get(0);
        return Passwords.verify(password,a[4])?new User(Integer.parseInt(a[0]),a[1],a[2],a[3]):null;
    }
    public List<String[]> contacts(int me)throws SQLException {
        return query("SELECT u.id,u.full_name,u.role,u.username, (SELECT COUNT(*) FROM messages m JOIN message_receipts r ON r.message_id=m.id WHERE m.sender_id=u.id AND m.recipient_id=? AND r.user_id=? AND r.read_at IS NULL) AS unread, COALESCE(DATE_FORMAT(u.last_seen,'%d %b %H:%i'),'') FROM users u WHERE u.id<>? ORDER BY u.full_name",me,me,me);
    }
    public boolean create(String username,String fullName,String role,String passwordHash)throws SQLException {
        require(role.equals("Student")||role.equals("Lecturer"),"Invalid role");
        try {
            update("INSERT INTO users(username,full_name,role,password_hash) VALUES (?,?,?,?)",username,fullName,role,passwordHash);
            return true;
        }
        catch(SQLIntegrityConstraintViolationException e) {
            return false;
        }
    }
    public void lastSeen(int id)throws SQLException {
        update("UPDATE users SET last_seen=CURRENT_TIMESTAMP WHERE id=?",id);
    }

    // ---- Deleting an account ---------------------------------------------------------------------------------
    // A deleted account is removed permanently, together with everything that belongs to it: its private messages
    // (sent and received), its group messages, its emails (sent and received), its read receipts and its group
    // memberships. Groups it owned pass to their longest-standing remaining member; a group with no members left
    // is deleted. The same steps run in Java (deleteAccount) and in the database trigger users_before_delete, so
    // deleting a row of the users table directly in MySQL Workbench removes everything in the same way.
    private static final String USER="#";
    private static final String[] CLEANUP={
        "DELETE FROM message_receipts WHERE user_id=#",
        "DELETE FROM messages WHERE sender_id=# OR recipient_id=#",
        "DELETE FROM emails WHERE sender_id=# OR recipient_id=#",
        "DELETE FROM group_members WHERE user_id=#",
        "UPDATE chat_groups g SET g.owner_id=(SELECT m.user_id FROM group_members m WHERE m.group_id=g.id ORDER BY m.joined_at,m.user_id LIMIT 1) "
            +"WHERE g.owner_id=# AND EXISTS(SELECT 1 FROM group_members x WHERE x.group_id=g.id)",
        "DELETE FROM messages WHERE group_id IN (SELECT id FROM chat_groups WHERE owner_id=#)",
        "DELETE FROM chat_groups WHERE owner_id=#"
    };
    public static final String DELETE_TRIGGER="users_before_delete";

    /** All accounts for the administrator: id, username, full name, role, last seen. */
    public List<String[]> accounts()throws SQLException {
        return query("SELECT id,username,full_name,role,COALESCE(DATE_FORMAT(last_seen,'%d %b %Y %H:%i'),'') FROM users ORDER BY FIELD(role,'Admin','Lecturer','Student'),full_name,username");
    }
    /** Deletes the account and all its data permanently, in one transaction. Returns its username, or null if it no longer exists. */
    public String deleteAccount(int id)throws SQLException {
        try(Connection c=campus.config.connection.connect()) {
            c.setAutoCommit(false);
            try {
                var rows=query(c,"SELECT username FROM users WHERE id=? FOR UPDATE",id);
                if(rows.isEmpty()) {
                    c.rollback();
                    return null;
                }
                for(String sql:CLEANUP) {
                    int uses=sql.split(USER,-1).length-1;
                    update(c,sql.replace(USER,"?"),Collections.nCopies(uses,(Object)id).toArray());
                }
                update(c,"DELETE FROM users WHERE id=?",id);
                c.commit();
                return rows.get(0)[0];
            }
            catch(SQLException|RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }
    /** The ids among the given ones whose accounts still exist. */
    public Set<Integer> existing(Collection<Integer> ids)throws SQLException {
        Set<Integer> found=new HashSet<>();
        if(ids.isEmpty())return found;
        String marks=String.join(",",Collections.nCopies(ids.size(),"?"));
        for(String[] r:query("SELECT id FROM users WHERE id IN ("+marks+")",ids.toArray()))found.add(Integer.parseInt(r[0]));
        return found;
    }
    /** (Re)creates the trigger that removes an account's data when its users row is deleted, also outside Campus Connect. */
    public void installDeleteTrigger()throws SQLException {
        StringBuilder body=new StringBuilder("CREATE TRIGGER "+DELETE_TRIGGER+" BEFORE DELETE ON users FOR EACH ROW BEGIN ");
        for(String sql:CLEANUP)body.append(sql.replace(USER,"OLD.id")).append("; ");
        body.append("END");
        try(Connection c=campus.config.connection.connect()) {
            update(c,"DROP TRIGGER IF EXISTS "+DELETE_TRIGGER);
            update(c,body.toString());
        }
    }
}
