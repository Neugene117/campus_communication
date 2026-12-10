package campus.server;

import java.io.*;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.stream.Stream;

final class ClientPackage {
    private static volatile Map<String, byte[]> files;

    private ClientPackage() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            System.err.println("Usage: ClientPackage <output.jar> [serverHost] [port]");
            System.exit(2);
        }
        Path out = Path.of(args[0]).toAbsolutePath();
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        Files.write(out, jar(args.length > 1 ? args[1] : "127.0.0.1", args.length > 2 ? Integer.parseInt(args[2]) : 5050));
        System.out.println("Client jar: " + out);
    }

    static byte[] jar(String serverHost, int port) throws IOException {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, "campus.app.Main");
        manifest.getMainAttributes().putValue("Created-By", "Campus Connect server");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JarOutputStream jar = new JarOutputStream(bytes, manifest)) {
            for (var e : files().entrySet()) {
                jar.putNextEntry(new JarEntry(e.getKey()));
                jar.write(e.getValue());
                jar.closeEntry();
            }
            jar.putNextEntry(new JarEntry("campus-client.properties"));
            jar.write(("# Server that this copy was downloaded from. Updated automatically if the server moves.\nserver.host=" + serverHost
                    + "\nserver.port=" + port + "\n").getBytes(StandardCharsets.ISO_8859_1));
            jar.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static Map<String, byte[]> files() throws IOException {
        if (files != null) return files;
        Map<String, byte[]> out = new TreeMap<>();
        Path source;
        try {
            source = Path.of(ClientPackage.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException | NullPointerException e) {
            throw new IOException("Cannot locate the compiled application", e);
        }
        if (Files.isDirectory(source)) {
            try (Stream<Path> walk = Files.walk(source)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    String name = source.relativize(p).toString().replace('\\', '/');
                    if (Files.isRegularFile(p) && included(name)) out.put(name, Files.readAllBytes(p));
                }
            }
        } else {
            try (JarFile jar = new JarFile(source.toFile())) {
                for (JarEntry e : Collections.list(jar.entries())) {
                    if (!e.isDirectory() && included(e.getName())) {
                        try (InputStream in = jar.getInputStream(e)) {
                            out.put(e.getName(), in.readAllBytes());
                        }
                    }
                }
            }
        }
        if (!out.containsKey("campus/app/Main.class")) throw new IOException("Client classes not found in " + source);
        for (String asset : new String[]{"campus.jpg", "login-hero.jpg"}) {
            Path art = Path.of("assets", asset);
            if (Files.isRegularFile(art)) out.put("assets/" + asset, Files.readAllBytes(art));
        }
        files = out;
        return out;
    }

    private static boolean included(String name) {
        if (!name.startsWith("campus/") || !name.endsWith(".class")) return false;
        return !(name.startsWith("campus/server/") || name.startsWith("campus/dao/") || name.startsWith("campus/service/")
                || name.startsWith("campus/config/connection") || name.startsWith("campus/app/ServerMain")
                || name.startsWith("campus/app/CreateUserMain") || name.startsWith("campus/app/LocalServer"));
    }
}
