package campus.ui;

import campus.net.Discovery;
import campus.net.HostNames;
import campus.net.NetworkInfo;
import java.awt.Component;
import java.util.*;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;

/**
 * Sets up the server's web names (e.g. http://ines.ne and http://eugene.ne) on this computer, so that a browser opens
 * Campus Connect by name on any network, without changing the router. The names are saved in the Windows hosts
 * file; Windows asks for permission once. The question is asked again only when the server's address changes.
 */
final class NameSetup {
    private static final Preferences PREFS = Preferences.userNodeForPackage(NameSetup.class);
    private static final Set<String> asked = Collections.synchronizedSet(new HashSet<>());
    private static volatile boolean busy;
    private static volatile String lastHost = "";
    private static volatile long lastCheck;

    record State(String ip, List<String> names, boolean ready) {
        String key() {
            return ip + "|" + String.join(",", names);
        }
    }

    private NameSetup() {
    }

    /** The names and whether they already lead to the server. Slow (network): call off the Swing thread. */
    static State state(String serverHost, boolean serverComputer, int discoveryPort) {
        String ip = serverComputer ? "127.0.0.1" : serverHost;
        if (ip == null || !NetworkInfo.isIPv4(ip)) return new State("", List.of(), true);
        List<String> names = List.of();
        String local = System.getProperty("campus.webNames");
        if (serverComputer && local != null) names = HostNames.clean(Arrays.asList(local.split(",")));
        else {
            Discovery.Server s = Discovery.find(serverComputer ? "127.0.0.1" : serverHost, discoveryPort, 900);
            if (s != null && (serverComputer || s.host().equals(serverHost))) names = s.names();
        }
        if (names.isEmpty()) return new State(ip, names, true);
        return new State(ip, names, HostNames.pointsTo(ip, names) || HostNames.write(ip, names));
    }

    /** Asks once per server address, after the sign-in window has found the server. */
    static void offer(Component owner, String serverHost, boolean serverComputer, int discoveryPort) {
        long now = System.currentTimeMillis();
        if (busy || serverHost.equals(lastHost) && now - lastCheck < 60_000) return;
        busy = true;
        lastHost = serverHost;
        lastCheck = now;
        Thread t = new Thread(() -> {
            try {
                State s = state(serverHost, serverComputer, discoveryPort);
                if (s.ready() || s.names().isEmpty()) return;
                if (PREFS.get("declined", "").equals(s.key()) || !asked.add(s.key())) return;
                SwingUtilities.invokeLater(() -> ask(owner, s, false));
            } finally {
                busy = false;
            }
        }, "campus-names");
        t.setDaemon(true);
        t.start();
    }

    /** Text for the network settings dialog. */
    static String describe(State s) {
        if (s.names().isEmpty()) return "";
        String list = String.join(" and ", s.names().stream().map(n -> "http://" + n).toList());
        return s.ready() ? "Web names: " + list + " open Campus Connect in a browser on this computer."
                : "Web names: " + list + " are not set up on this computer yet.";
    }

    static void ask(Component owner, State s, boolean fromSettings) {
        if (owner != null && !owner.isShowing()) return;
        String login = s.names().get(0), other = s.names().size() > 1 ? s.names().get(1) : null;
        String message = "Open Campus Connect in any web browser on this computer by typing:\n\n"
                + "    http://" + login + "    sign in\n"
                + (other == null ? "" : "    http://" + other + "    download the desktop app\n")
                + "\nWindows asks for permission once, to save these names on this computer.";
        int choice = fromSettings ? 1 : Dialogs.options(owner, "Set up " + String.join(" and ", s.names()) + "?", message, Dialogs.Kind.QUESTION, "Not now", "Set up names");
        if (choice != 1) {
            if (!fromSettings) PREFS.put("declined", s.key());
            return;
        }
        PREFS.remove("declined");
        Thread t = new Thread(() -> {
            boolean ok = HostNames.writeAsAdministrator(s.ip(), s.names());
            SwingUtilities.invokeLater(() -> {
                if (ok) Dialogs.success(owner, "Names ready", "This computer now opens Campus Connect at http://" + login + (other == null ? "" : " and http://" + other) + ".");
                else Dialogs.warning(owner, "Names not saved", "Windows did not allow the change, so the names were not saved.\n\n"
                        + "You can try again later from Network settings. Until then, open Campus Connect with the server's IP address.");
            });
        }, "campus-names-admin");
        t.setDaemon(true);
        t.start();
    }
}
