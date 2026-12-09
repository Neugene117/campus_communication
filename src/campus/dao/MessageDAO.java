package campus.dao;
import campus.config.connection;
import java.sql.*;
import java.util.*;
import javax.imageio.ImageIO;
import java.io.*;
public class MessageDAO extends DAO {
    public long send(int me,boolean group,long target,String body,String name,String encoded)throws Exception {
        require(body.length()<=4000,"Message maximum: 4000 characters");
        require(!body.isBlank()||!encoded.isEmpty(),"Write a message or attach an image");
        byte[] bytes=null;
        if(!encoded.isEmpty()) {
            bytes=Base64.getDecoder().decode(encoded);
            require(bytes.length<=750000,"Image maximum: 750 KB");
            require(name.length()<=150,"Image name too long");
            try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers=ImageIO.getImageReaders(stream);
                require(readers.hasNext(),"Only valid images are allowed");
                var reader=readers.next();
                try {
                    reader.setInput(stream);
                    require((long)reader.getWidth(0)*reader.getHeight(0)<=12000000,"Image dimensions too large");
                }
                finally {
                    reader.dispose();
                }
            }
        }
        try(Connection c=connection.connect()) {
            c.setAutoCommit(false);
            try {
                if(group) {
                    require(!query(c,"SELECT id FROM chat_groups WHERE id=? FOR UPDATE",target).isEmpty()&&GroupDAO.member(c,me,target),"Not a group member");
                }
                else require(target!=me&&!query(c,"SELECT id FROM users WHERE id=?",target).isEmpty(),"Invalid recipient");
                long id=insert(c,"INSERT INTO messages(sender_id,recipient_id,group_id,body,image_data,image_name) VALUES (?,?,?,?,?,?)",me,group?null:target,group?target:null,body,bytes,bytes==null?null:name);
                if(group)update(c,"INSERT INTO message_receipts(message_id,user_id) SELECT ?,user_id FROM group_members WHERE group_id=? AND user_id<>?",id,target,me);
                else update(c,"INSERT INTO message_receipts(message_id,user_id) VALUES (?,?)",id,target);
                c.commit();
                return id;
            }
            catch(Exception e) {
                c.rollback();
                throw e;
            }
        }
    }
    public List<String[]> history(int me,boolean group,long target,long before,long knownThrough)throws SQLException {
        try(Connection c=connection.connect()) {
            if(group)require(GroupDAO.member(c,me,target),"Not a group member");
            String cond=group?"m.group_id=? AND (m.sender_id=? OR EXISTS(SELECT 1 FROM message_receipts rr WHERE rr.message_id=m.id AND rr.user_id=?))":"((m.sender_id=? AND m.recipient_id=?) OR (m.sender_id=? AND m.recipient_id=?))";
            String sql="SELECT m.id,m.sender_id,u.full_name,m.body,COALESCE(m.image_name,''),CASE WHEN m.id>? THEN COALESCE(TO_BASE64(m.image_data),'') ELSE '' END,DATE_FORMAT(m.created_at,'%d %b %H:%i'), CASE WHEN NOT EXISTS(SELECT 1 FROM message_receipts r WHERE r.message_id=m.id) THEN 'sent' WHEN NOT EXISTS(SELECT 1 FROM message_receipts r WHERE r.message_id=m.id AND r.read_at IS NULL) THEN 'read' WHEN NOT EXISTS(SELECT 1 FROM message_receipts r WHERE r.message_id=m.id AND r.delivered_at IS NULL) THEN 'delivered' ELSE 'sent' END, CASE WHEN m.sender_id=? OR EXISTS(SELECT 1 FROM message_receipts rx WHERE rx.message_id=m.id AND rx.user_id=? AND rx.read_at IS NOT NULL) THEN '1' ELSE '0' END FROM messages m JOIN users u ON u.id=m.sender_id WHERE "+cond+" AND m.id<? ORDER BY m.id DESC LIMIT 30";
            List<String[]> rows=group?query(c,sql,knownThrough,me,me,target,me,me,before):query(c,sql,knownThrough,me,me,me,target,target,me,before);
            Collections.reverse(rows);
            return rows;
        }
    }
    public List<String[]> pending(int me)throws SQLException {
        return query("SELECT r.message_id,m.sender_id,u.full_name,LEFT(m.body,140),COALESCE(m.image_name,''),COALESCE(m.group_id,''),COALESCE(g.name,'') FROM message_receipts r JOIN messages m ON m.id=r.message_id JOIN users u ON u.id=m.sender_id LEFT JOIN chat_groups g ON g.id=m.group_id WHERE r.user_id=? AND r.delivered_at IS NULL ORDER BY r.message_id LIMIT 100",me);
    }
    public int ack(int me,long id,boolean read)throws SQLException {
        return update(read?"UPDATE message_receipts SET delivered_at=COALESCE(delivered_at,CURRENT_TIMESTAMP),read_at=CURRENT_TIMESTAMP WHERE user_id=? AND message_id=? AND read_at IS NULL":"UPDATE message_receipts SET delivered_at=CURRENT_TIMESTAMP WHERE user_id=? AND message_id=? AND delivered_at IS NULL",me,id);
    }
}
