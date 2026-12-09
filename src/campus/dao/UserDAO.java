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
}
