package campus.app;

import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;

final class Autostart {
    private static final Preferences PREFS = Preferences.userNodeForPackage(Autostart.class);
    private static final String WANTED = "autostart", ARGS = "autostartCommand";

    private Autostart() {
    }

    static boolean supported() {
        return System.getProperty("os.name", "").toLowerCase().startsWith("windows") && !Boolean.getBoolean("campus.noAutostart")
                && System.getenv("APPDATA") != null;
    }

    private static Path link() {
        return Path.of(System.getenv("APPDATA"), "Microsoft", "Windows", "Start Menu", "Programs", "Startup", "Campus Connect.lnk");
    }

    static boolean wanted() {
        return PREFS.getBoolean(WANTED, true);
    }

    static boolean enabled() {
        return supported() && Files.exists(link());
    }

    static void ensure() {
        if (!supported() || !wanted()) return;
        try {
            String[] command = command();
            String key = String.join("|", command);
            if (Files.exists(link()) && key.equals(PREFS.get(ARGS, ""))) return;
            create(command);
            PREFS.put(ARGS, key);
        } catch (Exception e) {
            System.err.println("Could not enable start with Windows: " + e.getMessage());
        }
    }

    static void set(boolean on) throws IOException {
        PREFS.putBoolean(WANTED, on);
        if (on) {
            String[] command = command();
            create(command);
            PREFS.put(ARGS, String.join("|", command));
        } else {
            Files.deleteIfExists(link());
            PREFS.remove(ARGS);
        }
    }

    private static String[] command() throws IOException {
        String launcher = System.getProperty("jpackage.app-path");
        if (launcher != null && Files.isRegularFile(Path.of(launcher))) {
            Path exe = Path.of(launcher).toAbsolutePath();
            return new String[]{exe.toString(), "--background", exe.getParent().toString()};
        }
        Path javaw = Path.of(System.getProperty("java.home"), "bin", "javaw.exe");
        String java = Files.isRegularFile(javaw) ? javaw.toString() : "javaw.exe";
        Path code;
        try {
            code = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toAbsolutePath();
        } catch (Exception e) {
            throw new IOException("Cannot locate Campus Connect", e);
        }
        if (Files.isRegularFile(code))
            return new String[]{java, "-jar \"" + code + "\" --background", code.getParent().toString()};
        Path root = code.getParent();
        return new String[]{java, "-cp \"" + code + ";" + root.resolve("server").resolve("lib") + "\\*\" campus.app.Main --background", root.toString()};
    }

    private static void create(String[] command) throws IOException {
        Files.createDirectories(link().getParent());
        ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command",
                "$s=(New-Object -ComObject WScript.Shell).CreateShortcut($env:CC_LINK);$s.TargetPath=$env:CC_TARGET;"
                        + "$s.Arguments=$env:CC_ARGS;$s.WorkingDirectory=$env:CC_DIR;"
                        + "$s.Description='Campus Connect: opens when the local server is available';$s.Save()");
        pb.environment().put("CC_LINK", link().toString());
        pb.environment().put("CC_TARGET", command[0]);
        pb.environment().put("CC_ARGS", command[1]);
        pb.environment().put("CC_DIR", command[2]);
        pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process p = pb.start();
        try {
            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("Timed out creating the startup shortcut");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
        if (!Files.exists(link())) throw new IOException("The startup shortcut was not created");
    }
}
