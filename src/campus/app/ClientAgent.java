package campus.app;

import campus.config.Settings;
import campus.controller.ServerLocator;
import campus.controller.ServerLocator.State;
import campus.net.Discovery;
import campus.ui.LoginFrame;
import campus.ui.MainFrame;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;
import javax.swing.*;

public final class ClientAgent {
    private static volatile ClientAgent agent;
    private static FileChannel lockFile;
    private final TrayIcon tray;
    private volatile State last;
    private volatile boolean toldAboutTray;

    public static ClientAgent current() {
        return agent;
    }

    static boolean start() {
        if (!claimSingleInstance()) return false;
        agent = new ClientAgent();
        return true;
    }

    private ClientAgent() {
        tray = createTray();
        Thread t = new Thread(this::run, "campus-agent");
        t.start();
        Thread a = new Thread(Autostart::ensure, "campus-autostart");
        a.setDaemon(true);
        a.start();
    }

    public boolean keepsRunning() {
        return tray != null;
    }

    public static void report(State state) {
        ClientAgent a = agent;
        if (a == null || state == null) return;
        a.last = state;
        a.tooltip(state);
    }

    public void closedToTray() {
        if (tray == null || toldAboutTray) return;
        toldAboutTray = true;
        tray.displayMessage("Campus Connect is still running",
                last == State.ONLINE ? "Double-click the Campus Connect icon to open it again."
                        : "It opens by itself as soon as the server is available and this computer is approved.",
                TrayIcon.MessageType.INFO);
    }

    private void run() {
        while (true) {
            try {
                if (windowOpen()) {
                    Thread.sleep(1000);
                    continue;
                }
                Properties p = Settings.client();
                String host = p.getProperty("server.host", "").trim();
                int port = Settings.number(p, "server.port", 5050), discovery = Settings.number(p, "discovery.port", Discovery.DEFAULT_PORT);
                ServerLocator.Result r = ServerLocator.locate(host, port, discovery);
                if (r.state() != State.OFFLINE && (!r.host().equals(host) || r.port() != port)) {
                    try {
                        Settings.saveClient(r.host(), r.port());
                    } catch (IOException ignored) {
                    }
                }
                if (windowOpen()) continue;
                State before = last;
                last = r.state();
                tooltip(r.state());
                if (r.state() == State.ONLINE && before != State.ONLINE) SwingUtilities.invokeLater(() -> open(before));
                Thread.sleep(switch (r.state()) {
                    case PENDING -> 2000;
                    case OFFLINE -> 3000;
                    case BLOCKED -> 10_000;
                    case ONLINE -> 15_000;
                });
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException x) {
                    return;
                }
            }
        }
    }

    private void open(State before) {
        if (windowOpen()) return;
        boolean approvedNow = before == State.PENDING || before == State.BLOCKED;
        LoginFrame f = new LoginFrame();
        if (approvedNow) f.expectApproval();
        f.setVisible(true);
        front(f);
        if (approvedNow && tray != null)
            tray.displayMessage("Campus Connect", "This computer has been approved. Sign in or create an account.", TrayIcon.MessageType.INFO);
    }

    public void showWindow() {
        Window open = null;
        for (Window w : Window.getWindows()) {
            if (!w.isDisplayable() || !w.isVisible()) continue;
            if (w instanceof MainFrame) {
                open = w;
                break;
            }
            if (w instanceof LoginFrame) open = w;
        }
        if (open == null) {
            open = new LoginFrame();
            open.setVisible(true);
        }
        front(open);
    }

    private static boolean windowOpen() {
        for (Window w : Window.getWindows())
            if (w.isDisplayable() && w.isVisible() && (w instanceof LoginFrame || w instanceof MainFrame)) return true;
        return false;
    }

    public static void front(Window w) {
        if (w instanceof Frame f && (f.getExtendedState() & Frame.ICONIFIED) != 0) f.setExtendedState(f.getExtendedState() & ~Frame.ICONIFIED);
        w.setVisible(true);
        w.setAlwaysOnTop(true);
        w.toFront();
        w.requestFocus();
        Timer t = new Timer(1500, e -> w.setAlwaysOnTop(false));
        t.setRepeats(false);
        t.start();
    }

    private TrayIcon createTray() {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return null;
        try {
            PopupMenu menu = new PopupMenu();
            MenuItem open = new MenuItem("Open Campus Connect");
            open.addActionListener(e -> SwingUtilities.invokeLater(this::showWindow));
            menu.add(open);
            if (Autostart.supported()) {
                CheckboxMenuItem auto = new CheckboxMenuItem("Start with Windows", Autostart.wanted());
                auto.addItemListener(e -> {
                    boolean on = auto.getState();
                    Thread t = new Thread(() -> {
                        try {
                            Autostart.set(on);
                        } catch (IOException x) {
                            SwingUtilities.invokeLater(() -> campus.ui.Dialogs.warning(null, "Setting not changed", "Could not change this setting:\n" + x.getMessage()));
                        }
                    }, "campus-autostart");
                    t.setDaemon(true);
                    t.start();
                });
                menu.add(auto);
            }
            menu.addSeparator();
            MenuItem exit = new MenuItem("Exit Campus Connect");
            exit.addActionListener(e -> System.exit(0));
            menu.add(exit);
            TrayIcon icon = new TrayIcon(image(), "Campus Connect", menu);
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> SwingUtilities.invokeLater(this::showWindow));
            SystemTray.getSystemTray().add(icon);
            return icon;
        } catch (Exception | Error e) {
            return null;
        }
    }

    private void tooltip(State s) {
        if (tray == null) return;
        tray.setToolTip("Campus Connect: " + switch (s) {
            case ONLINE -> "connected to the server";
            case PENDING -> "waiting for administrator approval";
            case BLOCKED -> "blocked by the administrator";
            case OFFLINE -> "looking for the server";
        });
    }

    private static Image image() {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        campus.ui.Theme.paintLogo(g, 0, 0, 32);
        g.dispose();
        return img;
    }

    private static Path dataDir() {
        String custom = System.getProperty("campus.agentDir");
        if (custom != null) return Path.of(custom);
        String local = System.getenv("LOCALAPPDATA");
        return local != null ? Path.of(local, "CampusConnect") : Path.of(System.getProperty("user.home"), ".campus-connect");
    }

    private static boolean claimSingleInstance() {
        try {
            Path dir = dataDir();
            Files.createDirectories(dir);
            lockFile = FileChannel.open(dir.resolve("client.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock;
            try {
                lock = lockFile.tryLock();
            } catch (OverlappingFileLockException e) {
                lock = null;
            }
            if (lock == null) {
                try (Socket s = new Socket()) {
                    int port = Integer.parseInt(Files.readString(dir.resolve("client.port")).trim());
                    s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1500);
                    s.getOutputStream().write("SHOW\n".getBytes(StandardCharsets.US_ASCII));
                    s.getOutputStream().flush();
                    return false;
                } catch (Exception e) {
                    return true;
                }
            }
            ServerSocket listener = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
            Files.writeString(dir.resolve("client.port"), Integer.toString(listener.getLocalPort()));
            Thread t = new Thread(() -> listen(listener), "campus-instance");
            t.setDaemon(true);
            t.start();
        } catch (IOException e) {
        }
        return true;
    }

    private static void listen(ServerSocket listener) {
        while (!listener.isClosed()) {
            try (Socket s = listener.accept();
                 BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII))) {
                s.setSoTimeout(2000);
                String line = in.readLine();
                ClientAgent a = agent;
                if ("SHOW".equals(line) && a != null) SwingUtilities.invokeLater(a::showWindow);
            } catch (IOException ignored) {
            }
        }
    }
}
