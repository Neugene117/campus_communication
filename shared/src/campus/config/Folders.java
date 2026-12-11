package campus.config;
import java.nio.file.*;
/**
 * Where Campus Connect keeps its files. The project folder is split in two:
 * <pre>
 *   client/   everything that runs on the users' computers (desktop app, browser version, images, installer)
 *   server/   everything that runs on the administrator's server computer (server, database, MySQL driver)
 *   shared/   code used by both
 * </pre>
 * Paths are relative to the project folder, which the start scripts use as the working directory.
 * An installed client (CampusConnect-Setup.exe) or a downloaded CampusConnect.jar has no project folder:
 * it keeps its settings in a config folder next to the program.
 */
public final class Folders {
    public static final Path CLIENT = Path.of("client"), SERVER = Path.of("server");
    private Folders() {
    }
    /** Settings of the client app on this computer (client.properties). */
    public static Path clientConfig() {
        String app = System.getProperty("jpackage.app-path");
        if (app != null && !app.isBlank()) return Path.of(app).toAbsolutePath().getParent().resolve("config");
        return Files.isDirectory(CLIENT) ? CLIENT.resolve("config") : Path.of("config");
    }
    /** Settings of the server (server.properties, the HTTPS certificate and the server-computer marker). */
    public static Path serverConfig() {
        return SERVER.resolve("config");
    }
    /** The browser version: served by the server, runs in the browsers of client computers. */
    public static Path web() {
        return CLIENT.resolve("web");
    }
    /** Pictures used by the desktop client app. */
    public static Path assets() {
        return CLIENT.resolve("assets");
    }
    /** The client installer (CampusConnect-Setup.exe) that the server offers for download. */
    public static Path installer() {
        return CLIENT.resolve("dist");
    }
}
