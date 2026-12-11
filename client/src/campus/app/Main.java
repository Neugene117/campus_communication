package campus.app;
import campus.ui.*;
import java.util.Arrays;
import javax.swing.SwingUtilities;
public class Main {
    public static void main(String[] args) throws Exception {
        boolean background=Arrays.asList(args).contains("--background");
        boolean serverComputer=false;
        SwingUtilities.invokeAndWait(Theme::install);
        if(System.getProperty("campus.serverPort")==null) {
            try {
                Class<?> local=Class.forName("campus.app.LocalServer");
                local.getMethod("startIfThisIsTheServer").invoke(null);
                serverComputer=(Boolean)local.getMethod("markedAsServer").invoke(null);
            }
            catch(ClassNotFoundException e) {
            }
            catch(Exception e) {
                System.err.println("Local server check failed: "+e);
            }
        }
        serverComputer|=System.getProperty("campus.serverPort")!=null;
        if(!serverComputer) {
            if(!ClientAgent.start())return;
            if(background)return;
        }
        SwingUtilities.invokeLater(()->ClientAgent.front(newLogin()));
    }
    private static LoginFrame newLogin() {
        LoginFrame f=new LoginFrame();
        f.setVisible(true);
        return f;
    }
}
