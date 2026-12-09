package campus.app;
import campus.config.connection;
import campus.service.Passwords;
import java.util.Scanner;
public class CreateUserMain {
    public static void main(String[] args) throws Exception {
        Scanner input=new Scanner(System.in);
        System.out.print("Username: ");
        String username=input.nextLine().trim();
        System.out.print("Full name: ");
        String name=input.nextLine().trim();
        System.out.print("Role (Student/Lecturer): ");
        String role=input.nextLine().trim();
        String password;
        if(System.console()!=null)password=new String(System.console().readPassword("Password (at least 8 characters): "));
        else {
            System.out.print("Password (visible in IDE console): ");
            password=input.nextLine();
        }
        if(username.isBlank()||username.length()>60||name.isBlank()||name.length()>100||!java.util.Set.of("Student","Lecturer").contains(role)||password.length()<8||password.length()>200)throw new IllegalArgumentException("Invalid user information");
        try(var c=connection.connect();var p=c.prepareStatement("INSERT INTO users(username,full_name,role,password_hash) VALUES (?,?,?,?)")) {
            p.setString(1,username);
            p.setString(2,name);
            p.setString(3,role);
            p.setString(4,Passwords.hash(password));
            p.executeUpdate();
            System.out.println("Account created. The user can now sign in from any allowed client.");
        }
    }
}
