package campus.app;
import campus.config.Settings;
import campus.server.ChatServer;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.List;
public class ServerMain {
    public static void main(String[] args) {
        List<String> options=Arrays.asList(args);
        boolean ui=!options.contains("--no-ui")&&!GraphicsEnvironment.isHeadless();
        try {
            var p=Settings.load("server");
            int port=Settings.number(p,"server.port",5050);
            new ChatServer().start(()->{
                LocalServer.markThisComputer();
                if(ui) {
                    System.setProperty("campus.embeddedServer","true");
                    LocalServer.useThisComputer(port);
                    try{Main.main(new String[0]);}catch(Exception x){throw new IllegalStateException("Sign-in window could not open: "+x.getMessage(),x);}
                }
            });
        }
        catch(Exception e) {
            System.err.println("Server could not start: "+e.getMessage());
            e.printStackTrace();
            if(ui) {
                String hint=e instanceof java.sql.SQLException?"\n\nCheck that MySQL is running and that db.url, db.user and db.password in server/config/server.properties are correct.":"";
                campus.ui.Theme.install();
                campus.ui.Dialogs.message(null,"Server could not start","Campus Connect server could not start:\n"+e.getMessage()+hint,campus.ui.Dialogs.Kind.ERROR);
            }
            System.exit(1);
        }
    }
}
