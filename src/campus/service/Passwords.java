package campus.service;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.util.Base64;
public class Passwords {
    public static String hash(String password) throws GeneralSecurityException {
        byte[] salt=new byte[16];
        new SecureRandom().nextBytes(salt);
        PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,120000,256);
        byte[] hash=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        return Base64.getEncoder().encodeToString(salt)+":"+Base64.getEncoder().encodeToString(hash);
    }
    public static boolean verify(String password,String stored) {
        try {
            String[] p=stored.split(":");
            byte[] salt=Base64.getDecoder().decode(p[0]);
            byte[] expected=Base64.getDecoder().decode(p[1]);
            PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,120000,256);
            byte[] actual=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            spec.clearPassword();
            return MessageDigest.isEqual(actual,expected);
        }
        catch(Exception e) {
            return false;
        }
    }
}
