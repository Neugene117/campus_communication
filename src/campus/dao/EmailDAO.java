package campus.dao;
import java.sql.*;
import java.util.*;
public class EmailDAO extends DAO {
    public void send(int me,int to,String subject,String body)throws SQLException {
        require(!subject.isBlank()&&subject.length()<=200&&!body.isBlank()&&body.length()<=20000,"Enter a subject (max 200) and message (max 20000)");
        update("INSERT INTO emails(sender_id,recipient_id,subject,body) VALUES (?,?,?,?)",me,to,subject,body);
    }
    public List<String[]> list(int me,boolean sent)throws SQLException {
        return query("SELECT e.id,u.full_name,e.subject,DATE_FORMAT(e.created_at,'%d %b %H:%i'),IF(e.read_at IS NULL,'0','1') FROM emails e JOIN users u ON u.id="+(sent?"e.recipient_id":"e.sender_id")+" WHERE "+(sent?"e.sender_id":"e.recipient_id")+"=? ORDER BY e.id DESC LIMIT 200",me);
    }
    public List<String[]> open(int me,long id)throws SQLException {
        update("UPDATE emails SET read_at=COALESCE(read_at,CURRENT_TIMESTAMP) WHERE id=? AND recipient_id=?",id,me);
        return query("SELECT s.full_name,r.full_name,e.subject,e.body,DATE_FORMAT(e.created_at,'%d %b %H:%i') FROM emails e JOIN users s ON s.id=e.sender_id JOIN users r ON r.id=e.recipient_id WHERE e.id=? AND (e.sender_id=? OR e.recipient_id=?)",id,me,me);
    }
}
