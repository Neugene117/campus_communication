package campus.server;

import campus.model.Packet;
import campus.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

final class WebGateway {
    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final int MAX_MESSAGE = 4 * 1024 * 1024;
    private final int chatPort;
    private final Path root;
    private final ExecutorService pool = Executors.newCachedThreadPool(LanScanner.daemon("web"));
    private volatile int httpsPort, httpPort;
    private volatile String ipv4Name;
    /** Names typed in the browser: loginName opens sign-in, downloadName opens the desktop app download page. */
    volatile String loginName = "", downloadName = "";
    volatile AppDownloadServer downloads;

    WebGateway(int chatPort, Path root) {
        this.chatPort = chatPort;
        this.root = root;
    }

    static Path findRoot() {
        Path here = campus.config.Folders.web();
        if (Files.isRegularFile(here.resolve("index.html"))) return here;
        try {
            Path code = Path.of(WebGateway.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path beside = code.getParent().resolve(campus.config.Folders.web());
            if (Files.isRegularFile(beside.resolve("index.html"))) return beside;
        } catch (Exception ignored) {
        }
        return null;
    }

    void start(int preferredHttps, int fallbackHttps, int preferredHttp, int fallbackHttp, List<String> names) throws Exception {
        List<String> certNames = new ArrayList<>(names);
        certNames.add("localhost");
        List<String> addresses = new ArrayList<>(NetworkInfo.addresses());
        addresses.add("127.0.0.1");
        KeyStore ks = SelfSignedCertificate.loadOrCreate(campus.config.Folders.serverConfig().resolve("web-tls.p12"), certNames, addresses);
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, SelfSignedCertificate.PASSWORD);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(kmf.getKeyManagers(), null, null);
        ServerSocket https = null;
        for (int port : new int[]{preferredHttps, fallbackHttps}) {
            if (port <= 0) continue;
            try {
                https = tls.getServerSocketFactory().createServerSocket();
                https.setReuseAddress(true);
                https.bind(new InetSocketAddress(port), 100);
                httpsPort = port;
                break;
            } catch (IOException e) {
                if (https != null) https.close();
                https = null;
            }
        }
        if (https == null) throw new IOException("HTTPS ports " + preferredHttps + " and " + fallbackHttps + " are in use");
        ServerSocket listener = https;
        Thread t = new Thread(() -> {
            while (!listener.isClosed()) {
                try {
                    Socket s = listener.accept();
                    pool.execute(() -> serve(s, true));
                } catch (IOException e) {
                    if (!listener.isClosed()) System.err.println("Web: " + e.getMessage());
                }
            }
        }, "web-accept");
        t.setDaemon(true);
        t.start();
        // Plain HTTP serves the same pages directly (no redirect): typing the server's address or name shows the
        // sign-in form at once, without the certificate warning of the self-signed HTTPS certificate.
        // HTTPS stays available because browsers allow the microphone and camera (calls) only there.
        for (int port : new int[]{preferredHttp, fallbackHttp}) {
            if (port <= 0) continue;
            ServerSocket http = new ServerSocket();
            try {
                http.setReuseAddress(true);
                http.bind(new InetSocketAddress(port), 100);
            } catch (IOException e) {
                http.close();
                continue;
            }
            httpPort = port;
            Thread h = new Thread(() -> {
                while (!http.isClosed()) {
                    try {
                        Socket s = http.accept();
                        pool.execute(() -> serve(s, false));
                    } catch (IOException e) {
                        if (!http.isClosed()) System.err.println("Web: " + e.getMessage());
                    }
                }
            }, "web-accept-http");
            h.setDaemon(true);
            h.start();
            break;
        }
    }

    int httpPort() {
        return httpPort;
    }

    int httpsPort() {
        return httpsPort;
    }

    volatile int downloadPort;

    void preferHost(String name) {
        ipv4Name = name;
    }

    private String ipv4Host() {
        String name = ipv4Name;
        if (name != null && !name.isBlank()) return name;
        List<String> addresses = NetworkInfo.addresses();
        return addresses.isEmpty() ? "localhost" : addresses.get(0);
    }

    private static boolean overIpv6(InetAddress a) {
        return a instanceof Inet6Address && !a.isLoopbackAddress();
    }

    String httpsAddress(String host) {
        return "https://" + host + (httpsPort == 443 ? "" : ":" + httpsPort);
    }

    String address(String host) {
        if (httpPort > 0) return "http://" + host + (httpPort == 80 ? "" : ":" + httpPort);
        return "https://" + host + (httpsPort == 443 ? "" : ":" + httpsPort);
    }

    private record Request(String method, String path, Map<String, String> headers) {
        String header(String name) {
            return headers.getOrDefault(name.toLowerCase(Locale.ROOT), "");
        }
    }

    private void serve(Socket raw, boolean tls) {
        try (Socket s = raw) {
            s.setSoTimeout(20_000);
            s.setTcpNoDelay(true);
            if (tls) ((SSLSocket) s).startHandshake();
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = new BufferedOutputStream(s.getOutputStream());
            for (int served = 0; served < 100; served++) {
                Request r = readRequest(in);
                if (r == null) return;
                if (overIpv6(s.getInetAddress())) {
                    String to = tls ? httpsAddress(ipv4Host()) : (httpPort > 0 ? address(ipv4Host()) : httpsAddress(ipv4Host()));
                    out.write(("HTTP/1.1 302 Found\r\nLocation: " + to + "/\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                    out.flush();
                    return;
                }
                if (r.path().equals("/ws") && r.header("upgrade").equalsIgnoreCase("websocket")) {
                    upgrade(s, in, out, r, tls);
                    return;
                }
                if (r.path().equals("/net.json")) {
                    send(out, 200, "application/json", ("{\"https\":" + httpsPort + ",\"http\":" + httpPort + "}").getBytes(StandardCharsets.UTF_8));
                    continue;
                }
                if (download(s, r, out)) continue;
                if (!file(r, out)) return;
            }
        } catch (IOException e) {
        }
    }

    private static String hostOf(Request r) {
        String host = r.header("host").toLowerCase(Locale.ROOT).replaceAll(":\\d+$", "");
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host.matches("[a-z0-9.\\-]+") ? host : "";
    }

    /**
     * The desktop app download page, served on this port too: at "/" for the download name (eugene.ne), and at
     * /download (or /install, /setup) on every other address. Returns false when the request is not for it.
     */
    private boolean download(Socket s, Request r, OutputStream out) throws IOException {
        AppDownloadServer d = downloads;
        String path = r.path(), host = hostOf(r);
        boolean downloadHost = !downloadName.isEmpty() && host.equals(downloadName);
        String page = path.equals("/") && downloadHost || path.equals("/download") || path.equals("/install") || path.equals("/setup") ? "/"
                : path.equals("/status") || path.equals("/" + AppDownloadServer.NAMES_FILE) || path.equals("/" + AppDownloadServer.SETUP) || path.equals("/CampusConnect.jar") ? path : null;
        if (page == null) return false;
        if (d == null) {
            if (downloadPort <= 0 || !page.equals("/")) return false;
            String to = "http://" + (host.isEmpty() ? ipv4Host() : host) + ":" + downloadPort + "/";
            out.write(("HTTP/1.1 302 Found\r\nLocation: " + to + "\r\nCache-Control: no-store\r\nContent-Length: 0\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            return true;
        }
        if (!r.method().equals("GET")) {
            send(out, 405, "text/plain", "Method not allowed".getBytes(StandardCharsets.UTF_8));
            return true;
        }
        // On the download name, "/" is the download page, so "open in the browser" goes to the sign-in name.
        String browser = downloadHost ? (loginName.isEmpty() ? "http://" + ipv4Host() + "/" : "http://" + loginName + "/") : "/";
        AppDownloadServer.Reply reply = d.reply(s.getInetAddress(), page, s.getLocalAddress().getHostAddress(), browser);
        StringBuilder h = new StringBuilder("HTTP/1.1 ").append(reply.code()).append(reply.code() < 300 ? " OK" : reply.code() == 403 ? " Forbidden" : " Not Found").append("\r\n");
        if (reply.type() != null) h.append("Content-Type: ").append(reply.type()).append("\r\n");
        if (reply.disposition() != null) h.append("Content-Disposition: ").append(reply.disposition()).append("\r\n");
        long length = reply.file() != null ? Files.size(reply.file()) : reply.body() == null ? 0 : reply.body().length;
        h.append("Content-Length: ").append(length).append("\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: keep-alive\r\n\r\n");
        out.write(h.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (reply.file() != null) Files.copy(reply.file(), out);
        else if (reply.body() != null) out.write(reply.body());
        out.flush();
        return true;
    }

    private static void send(OutputStream out, int code, String type, byte[] body) throws IOException {
        out.write(("HTTP/1.1 " + code + (code == 200 ? " OK" : " Error") + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    private static Request readRequest(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int last4 = 0;
        while (last4 != 0x0d0a0d0a) {
            int b = in.read();
            if (b < 0) return null;
            head.write(b);
            last4 = (last4 << 8) | b;
            if (head.size() > 16_384) throw new IOException("Request too large");
        }
        String[] lines = head.toString(StandardCharsets.ISO_8859_1).split("\r\n");
        String[] first = lines[0].split(" ");
        if (first.length < 3) throw new IOException("Bad request");
        Map<String, String> headers = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int c = lines[i].indexOf(':');
            if (c > 0) headers.put(lines[i].substring(0, c).trim().toLowerCase(Locale.ROOT), lines[i].substring(c + 1).trim());
        }
        String path = first[1];
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        return new Request(first[0], path, headers);
    }

    private static final Map<String, String> TYPES = Map.of("html", "text/html; charset=utf-8", "js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8", "svg", "image/svg+xml", "png", "image/png", "ico", "image/x-icon", "json", "application/json");

    private boolean file(Request r, OutputStream out) throws IOException {
        String path = r.path().equals("/") ? "/index.html" : r.path();
        Path f = null;
        String ext = path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (r.method().equals("GET") && path.matches("/[A-Za-z0-9._-]+") && !path.contains("..") && TYPES.containsKey(ext)) {
            Path candidate = root.resolve(path.substring(1)).normalize();
            if (candidate.startsWith(root.normalize()) && Files.isRegularFile(candidate)) f = candidate;
        }
        if (f == null) {
            byte[] body = "Not found".getBytes(StandardCharsets.UTF_8);
            out.write(("HTTP/1.1 404 Not Found\r\nContent-Type: text/plain\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            out.write(body);
            out.flush();
            return false;
        }
        byte[] body = Files.readAllBytes(f);
        String host = r.header("host").matches("[A-Za-z0-9.\\-]+(:\\d+)?") ? r.header("host") : "";
        String sockets = host.isEmpty() ? "" : " ws://" + host + " wss://" + host;
        String headers = "HTTP/1.1 200 OK\r\nContent-Type: " + TYPES.get(ext) + "\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-cache\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY"
                + "\r\nPermissions-Policy: camera=(self), microphone=(self)"
                + "\r\nContent-Security-Policy: default-src 'self'; img-src 'self' data: blob:; media-src 'self' blob: data:; connect-src 'self'" + sockets + "; style-src 'self' 'unsafe-inline'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'"
                + "\r\nConnection: keep-alive\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
        return true;
    }

    private void upgrade(Socket s, InputStream in, OutputStream out, Request r, boolean tls) throws IOException {
        String host = r.header("host"), origin = r.header("origin"), key = r.header("sec-websocket-key");
        if (key.isEmpty() || origin.isEmpty() || !origin.equalsIgnoreCase((tls ? "https://" : "http://") + host)) {
            out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            return;
        }
        String accept;
        try {
            accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).getBytes(StandardCharsets.ISO_8859_1)));
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
        s.setSoTimeout(70_000);
        WebSocket ws = new WebSocket(in, out);
        byte[] first = ws.read();
        if (first == null) return;
        Packet hello = Packet.read(new DataInputStream(new ByteArrayInputStream(first)));
        String[] f = hello.fields();
        if (!hello.type().equals("WEB_HELLO") || f.length < 1) return;
        String browserId = f[0].matches("[0-9a-fA-F-]{36}") ? f[0] : "";
        try (Socket chat = new Socket()) {
            chat.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), chatPort), 3000);
            chat.setTcpNoDelay(true);
            DataOutputStream toServer = new DataOutputStream(new BufferedOutputStream(chat.getOutputStream()));
            Packet.of("VIA_WEB", 0, s.getInetAddress().getHostAddress(), browserId, "").write(toServer);
            pool.execute(() -> {
                try {
                    DataInputStream fromServer = new DataInputStream(new BufferedInputStream(chat.getInputStream()));
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    while (true) {
                        Packet p = Packet.read(fromServer);
                        buffer.reset();
                        p.write(new DataOutputStream(buffer));
                        ws.send(buffer.toByteArray());
                    }
                } catch (IOException e) {
                    ws.close();
                    closeQuietly(s);
                }
            });
            while (true) {
                byte[] message = ws.read();
                if (message == null) break;
                Packet p = Packet.read(new DataInputStream(new ByteArrayInputStream(message)));
                if (p.type().equals("WEB_PING")) continue;
                synchronized (toServer) {
                    p.write(toServer);
                }
            }
        }
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }

    private static final class WebSocket {
        private final InputStream in;
        private final OutputStream out;
        private volatile boolean closed;

        WebSocket(InputStream in, OutputStream out) {
            this.in = in;
            this.out = out;
        }

        byte[] read() throws IOException {
            ByteArrayOutputStream message = new ByteArrayOutputStream();
            while (true) {
                int b0 = in.read(), b1 = in.read();
                if (b0 < 0 || b1 < 0) return null;
                boolean fin = (b0 & 0x80) != 0, masked = (b1 & 0x80) != 0;
                int op = b0 & 0x0f;
                long len = b1 & 0x7f;
                if (len == 126) len = (read1() << 8) | read1();
                else if (len == 127) {
                    len = 0;
                    for (int i = 0; i < 8; i++) len = (len << 8) | read1();
                }
                if (!masked || len < 0 || len > MAX_MESSAGE || message.size() + len > MAX_MESSAGE) throw new IOException("Invalid WebSocket frame");
                byte[] mask = in.readNBytes(4), data = in.readNBytes((int) len);
                if (mask.length < 4 || data.length < len) return null;
                for (int i = 0; i < data.length; i++) data[i] ^= mask[i & 3];
                switch (op) {
                    case 8 -> {
                        frame(8, new byte[0]);
                        return null;
                    }
                    case 9 -> frame(10, data);
                    case 10 -> {
                    }
                    case 0, 1, 2 -> {
                        message.writeBytes(data);
                        if (fin) return message.toByteArray();
                    }
                    default -> throw new IOException("Unknown WebSocket frame");
                }
            }
        }

        private int read1() throws IOException {
            int b = in.read();
            if (b < 0) throw new EOFException();
            return b;
        }

        void send(byte[] data) throws IOException {
            frame(2, data);
        }

        private synchronized void frame(int op, byte[] data) throws IOException {
            if (closed && op != 8) throw new IOException("closed");
            out.write(0x80 | op);
            int n = data.length;
            if (n < 126) out.write(n);
            else if (n < 65536) {
                out.write(126);
                out.write(n >> 8);
                out.write(n);
            } else {
                out.write(127);
                for (int i = 7; i >= 0; i--) out.write((int) ((long) n >> (8 * i)));
            }
            out.write(data);
            out.flush();
        }

        void close() {
            if (closed) return;
            try {
                frame(8, new byte[0]);
            } catch (IOException ignored) {
            }
            closed = true;
        }
    }
}
