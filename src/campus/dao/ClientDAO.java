package campus.dao;
import campus.config.connection;
import campus.net.NetworkInfo;
import java.sql.*;
import java.util.*;
public class ClientDAO extends DAO {
    public static final Set<String> STATUSES=Set.of("APPROVED","PENDING","BLOCKED");
    public void ensureSchema() throws SQLException {
        try(Connection c=connection.connect()) {
            update(c,"CREATE TABLE IF NOT EXISTS client_computers (id INT AUTO_INCREMENT PRIMARY KEY, device_id VARCHAR(64) NULL UNIQUE, "
                    +"ip_address VARCHAR(15) NULL, label VARCHAR(100) NOT NULL, status ENUM('APPROVED','PENDING','BLOCKED') NOT NULL DEFAULT 'APPROVED', "
                    +"hostname VARCHAR(255) NULL, mac_address VARCHAR(17) NULL, last_seen DATETIME NULL, created_at DATETIME DEFAULT CURRENT_TIMESTAMP, "
                    +"INDEX ip_idx(ip_address)) ENGINE=InnoDB");
            Set<String> columns=new HashSet<>();
            for(String[] r:query(c,"SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='client_computers'"))columns.add(r[0].toLowerCase(Locale.ROOT));
            if(!columns.contains("status"))update(c,"ALTER TABLE client_computers ADD COLUMN status ENUM('APPROVED','PENDING','BLOCKED') NOT NULL DEFAULT 'APPROVED' AFTER label");
            if(!columns.contains("hostname"))update(c,"ALTER TABLE client_computers ADD COLUMN hostname VARCHAR(255) NULL AFTER status");
            if(!columns.contains("mac_address"))update(c,"ALTER TABLE client_computers ADD COLUMN mac_address VARCHAR(17) NULL AFTER hostname");
            if(!columns.contains("last_seen"))update(c,"ALTER TABLE client_computers ADD COLUMN last_seen DATETIME NULL AFTER mac_address");
            if(!columns.contains("id"))update(c,"ALTER TABLE client_computers DROP PRIMARY KEY, ADD COLUMN id INT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST, MODIFY ip_address VARCHAR(15) NULL, ADD INDEX ip_idx(ip_address)");
            if(!columns.contains("device_id"))update(c,"ALTER TABLE client_computers ADD COLUMN device_id VARCHAR(64) NULL UNIQUE AFTER id");
            var role=query(c,"SELECT COLUMN_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND COLUMN_NAME='role'");
            if(!role.isEmpty()&&!role.get(0)[0].contains("'Admin'"))update(c,"ALTER TABLE users MODIFY role ENUM('Student','Lecturer','Admin') NOT NULL");
            if(query(c,"SELECT 1 FROM users WHERE role='Admin' LIMIT 1").isEmpty()) {
                update(c,"INSERT IGNORE INTO users(username,full_name,role,password_hash) VALUES ('admin','Campus Administrator','Admin','jDs3mjqrpAxfLm2Anl42eQ==:hhb32+8sw7xLAjQkoN/uQgPYWpcFLu7NwZD63F9loeY=')");
                System.out.println("Created administrator account: admin / Admin@123");
            }
        }
    }
    public List<String[]> list() throws SQLException {
        return query("SELECT id,COALESCE(device_id,''),COALESCE(ip_address,''),label,status,COALESCE(hostname,''),COALESCE(mac_address,''),COALESCE(DATE_FORMAT(last_seen,'%d %b %H:%i'),'') FROM client_computers ORDER BY INET_ATON(ip_address),id");
    }
    public void setStatus(int id,String status) throws SQLException {
        require(STATUSES.contains(status),"Unknown status");
        require(update("UPDATE client_computers SET status=? WHERE id=?",status,id)>0,"This computer is no longer in the list. Refresh and try again.");
    }
    public void setAddressStatus(String ip,String status,String label,String hostname,String mac) throws SQLException {
        validIp(ip);
        require(STATUSES.contains(status),"Unknown status");
        if(update("UPDATE client_computers SET status=?,label=IF(?='',label,?) WHERE ip_address=? AND device_id IS NULL",status,clean(label),clean(label),ip)>0)return;
        update("INSERT INTO client_computers(ip_address,label,status,hostname,mac_address) VALUES (?,?,?,?,?)",ip,label(label,hostname,ip),status,blank(hostname),blank(mac));
    }
    public void rename(int id,String label) throws SQLException {
        require(!label.isBlank()&&label.length()<=100,"Enter a computer name (1–100 characters)");
        require(update("UPDATE client_computers SET label=? WHERE id=?",label.trim(),id)>0,"This computer is no longer in the list. Refresh and try again.");
    }
    public boolean requestAccess(String deviceId,String ip,String hostname) throws SQLException {
        validIp(ip);
        if(deviceId==null)return update("INSERT INTO client_computers(ip_address,label,status,hostname,last_seen) SELECT ?,?,'PENDING',?,CURRENT_TIMESTAMP FROM DUAL WHERE NOT EXISTS(SELECT 1 FROM client_computers WHERE ip_address=?)",ip,label("",hostname,ip),blank(hostname),ip)>0;
        return update("INSERT IGNORE INTO client_computers(device_id,ip_address,label,status,hostname,last_seen) VALUES (?,?,?,'PENDING',?,CURRENT_TIMESTAMP)",deviceId,ip,label("",hostname,ip),blank(hostname))>0;
    }
    public boolean bind(int id,String deviceId,String hostname) throws SQLException {
        return update("UPDATE client_computers SET device_id=?,hostname=COALESCE(?,hostname),last_seen=CURRENT_TIMESTAMP WHERE id=? AND device_id IS NULL",deviceId,blank(hostname),id)>0;
    }
    public void merge(int deviceRow,int addressRow) throws SQLException {
        try(Connection c=connection.connect()) {
            c.setAutoCommit(false);
            update(c,"UPDATE client_computers d JOIN client_computers a ON a.id=? SET d.status=a.status,d.label=a.label WHERE d.id=?",addressRow,deviceRow);
            update(c,"DELETE FROM client_computers WHERE id=? AND device_id IS NULL",addressRow);
            c.commit();
        }
    }
    public void touch(int id,String ip,String hostname,String mac) throws SQLException {
        update("UPDATE client_computers SET last_seen=CURRENT_TIMESTAMP,ip_address=COALESCE(?,ip_address),hostname=COALESCE(?,hostname),mac_address=COALESCE(?,mac_address) WHERE id=?",blank(ip),blank(hostname),blank(mac),id);
    }
    public void remove(int id) throws SQLException {
        update("DELETE FROM client_computers WHERE id=?",id);
    }
    private static void validIp(String ip) {
        require(NetworkInfo.isIPv4(ip),"Enter a valid IPv4 address, for example 192.168.1.25");
    }
    private static String clean(String label) {
        if(label==null)return "";
        String s=label.trim();
        return s.length()>100?s.substring(0,100):s;
    }
    private static String label(String label,String hostname,String ip) {
        String s=label!=null&&!label.isBlank()?label.trim():hostname!=null&&!hostname.isBlank()?hostname:"Computer "+ip;
        return s.length()>100?s.substring(0,100):s;
    }
    private static String blank(String s) {
        if(s==null||s.isBlank())return null;
        return s.length()>255?s.substring(0,255):s;
    }
}
