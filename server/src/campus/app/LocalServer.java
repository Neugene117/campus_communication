package campus.app;

import campus.config.Settings;
import campus.config.connection;
import campus.controller.ServerLocator;
import campus.net.Discovery;
import campus.net.NetworkInfo;
import campus.server.ChatServer;
import java.awt.GraphicsEnvironment;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LocalServer {
    private static final Path MARKER = campus.config.Folders.serverConfig().resolve("server-computer.properties");

    private LocalServer() {
    }

    static void markThisComputer() {
        try {
            Properties p = new Properties();
            p.setProperty("computer", NetworkInfo.hostName());
            try (OutputStream out = Files.newOutputStream(MARKER)) {
                p.store(out, "This computer runs the Campus Connect server (delete this file to stop starting it automatically)");
            }
        } catch (IOException ignored) {
        }
    }

    public static boolean markedAsServer() {
        try (InputStream in = Files.newInputStream(MARKER)) {
            Properties p = new Properties();
            p.load(in);
            return NetworkInfo.hostName().equalsIgnoreCase(p.getProperty("computer", ""));
        } catch (IOException e) {
            return false;
        }
    }

    public static void startIfThisIsTheServer() {
        if (!Files.isRegularFile(campus.config.Folders.serverConfig().resolve("server.properties")) || GraphicsEnvironment.isHeadless()) return;
        try {
            Properties p = Settings.load("server");
            int port = Settings.number(p, "server.port", 5050), discovery = Settings.number(p, "discovery.port", Discovery.DEFAULT_PORT);
            if (ServerLocator.check("127.0.0.1", port).state() != ServerLocator.State.OFFLINE) {
                useThisComputer(port);
                return;
            }
            Discovery.Server other = Discovery.find(null, discovery, 1200);
            if (other != null) return;
            try {
                connection.connect().close();
            } catch (Exception e) {
                if (markedAsServer())
                    campus.ui.Dialogs.message(null, "Database not reachable", "This computer is the Campus Connect server, but the MySQL database is not reachable:\n"
                            + e.getMessage() + "\n\nStart the MySQL80 service (Windows Services or MySQL Workbench), then open Campus Connect again.",
                            campus.ui.Dialogs.Kind.ERROR);
                return;
            }
            if (!markedAsServer()) {
                boolean start = campus.ui.Dialogs.options(null, "Start the server here?",
                        "No Campus Connect server is running on this network, and this computer has the Campus Connect database.\n\n"
                                + "Start the server on this computer now?\nOther approved computers connect to it automatically.",
                        campus.ui.Dialogs.Kind.QUESTION, "Not now", "Start server") == 1;
                if (!start) return;
            }
            AtomicBoolean ok = new AtomicBoolean();
            CountDownLatch ready = new CountDownLatch(1);
            Thread t = new Thread(() -> {
                try {
                    new ChatServer().start(() -> {
                        ok.set(true);
                        ready.countDown();
                    });
                } catch (Exception e) {
                    System.err.println("Server could not start: " + e.getMessage());
                    if (!ok.get()) campus.ui.Dialogs.message(null, "Server could not start", "Campus Connect server could not start:\n" + e.getMessage(), campus.ui.Dialogs.Kind.ERROR);
                } finally {
                    ready.countDown();
                }
            }, "campus-server");
            t.start();
            ready.await(60, TimeUnit.SECONDS);
            if (ok.get()) {
                markThisComputer();
                System.setProperty("campus.embeddedServer", "true");
                useThisComputer(port);
            }
        } catch (Exception e) {
            System.err.println("Local server check: " + e.getMessage());
        }
    }

    static void useThisComputer(int port) {
        System.setProperty("campus.serverPort", Integer.toString(port));
        try {
            Settings.saveClient("127.0.0.1", port);
        } catch (IOException ignored) {
        }
    }
}
