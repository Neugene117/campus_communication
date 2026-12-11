package campus.config;
import java.nio.file.*;
import java.io.*;
import java.util.Properties;
public class Settings {
    /** server.properties is in server/config, client.properties in client/config (see {@link Folders}). */
    private static Path configDir(String name) {
        return name.equals("server") ? Folders.serverConfig() : Folders.clientConfig();
    }
    public static Properties load(String name) throws IOException {
        Properties p = new Properties();
        Path file = configDir(name).resolve(name + ".properties");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            }
            return p;
        }
        if (name.equals("client")) {
            try (InputStream in = Settings.class.getResourceAsStream("/campus-client.properties")) {
                if (in != null) p.load(in);
            }
            return p;
        }
        throw new FileNotFoundException("Missing settings file: " + file.toAbsolutePath());
    }
    public static Properties client() {
        try {
            return load("client");
        }
        catch (IOException e) {
            return new Properties();
        }
    }
    public static int number(Properties p, String key, int fallback) {
        try {
            return Integer.parseInt(p.getProperty(key, "" + fallback).trim());
        }
        catch (NumberFormatException e) {
            return fallback;
        }
    }
    public static void saveServerPort(int port) throws IOException {
        Path file = Folders.serverConfig().resolve("server.properties");
        java.util.List<String> lines = new java.util.ArrayList<>(Files.readAllLines(file, java.nio.charset.StandardCharsets.ISO_8859_1));
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().matches("server\\.port\\s*[=:].*")) {
                lines.set(i, "server.port=" + port);
                found = true;
            }
        }
        if (!found) lines.add("server.port=" + port);
        Files.write(file, lines, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    public static void saveClient(String host, int port) throws IOException {
        Properties p = client();
        p.setProperty("server.host", host);
        p.setProperty("server.port", String.valueOf(port));
        Files.createDirectories(Folders.clientConfig());
        try (OutputStream out = Files.newOutputStream(Folders.clientConfig().resolve("client.properties"))) {
            p.store(out, "Campus Connect network settings (updated automatically when the server is found)");
        }
    }
}
