package campus.server;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;

final class AppDownloadServer {
    static volatile String webApp = "";
    /** Plain-HTTP port of the browser version (0 = none); the page links to it with the address the visitor used. */
    static volatile int webHttpPort;
    /** The web names, sign-in name first (set by ChatServer). */
    volatile List<String> names = List.of();
    static final String SETUP = "CampusConnect-Setup.exe";

    record Reply(int code, String type, String disposition, byte[] body, Path file) {
        static Reply html(int code, String html) {
            return new Reply(code, "text/html; charset=utf-8", null, html.getBytes(StandardCharsets.UTF_8), null);
        }
        String text() {
            return body == null ? "" : new String(body, StandardCharsets.UTF_8);
        }
    }

    private final int httpPort, tcpPort;
    private final DeviceRegistry devices;

    AppDownloadServer(int httpPort, int tcpPort, DeviceRegistry devices) {
        this.httpPort = httpPort;
        this.tcpPort = tcpPort;
        this.devices = devices;
    }

    void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(httpPort), 16);
        server.setExecutor(Executors.newFixedThreadPool(4, LanScanner.daemon("app-download")));
        server.createContext("/", this::handle);
        server.start();
    }

    private void handle(HttpExchange e) throws IOException {
        try {
            if (!e.getRequestMethod().equals("GET")) {
                e.sendResponseHeaders(405, -1);
                return;
            }
            String localIp = e.getLocalAddress().getAddress().getHostAddress();
            Reply r = reply(e.getRemoteAddress().getAddress(), e.getRequestURI().getPath(), localIp, browserLink(localIp));
            if (r.type() != null) e.getResponseHeaders().set("Content-Type", r.type());
            if (r.disposition() != null) e.getResponseHeaders().set("Content-Disposition", r.disposition());
            e.getResponseHeaders().set("Cache-Control", r.type() != null && r.type().startsWith("image/") ? "max-age=3600" : "no-store");
            e.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            if (r.file() != null) {
                e.sendResponseHeaders(r.code(), Files.size(r.file()));
                Files.copy(r.file(), e.getResponseBody());
            } else if (r.body() == null || r.body().length == 0) {
                e.sendResponseHeaders(r.code(), -1);
            } else {
                e.sendResponseHeaders(r.code(), r.body().length);
                e.getResponseBody().write(r.body());
            }
        } finally {
            e.close();
        }
    }

    private static String browserLink(String localIp) {
        int port = webHttpPort;
        if (port <= 0 || localIp.contains(":")) return webApp;
        return "http://" + localIp + (port == 80 ? "" : ":" + port) + "/";
    }

    /**
     * The answer for one request. Any computer that is not blocked may download the app: installing it does not give
     * access, because the installed app still waits for the administrator's approval before anyone can sign in.
     * A download from a new computer also sends the administrator its access request.
     */
    Reply reply(InetAddress from, String path, String localIp, String browserLink) throws IOException {
        DeviceRegistry.Peer peer = DeviceRegistry.Peer.of(from);
        String ip = from.getHostAddress(), status = devices.status(peer);
        boolean allowed = devices.permitted(peer), blocked = status.equals(DeviceRegistry.BLOCKED);
        switch (path) {
            case "/people.png", "/icon.svg" -> {
                Path root = WebGateway.findRoot(), file = root == null ? null : root.resolve(path.substring(1));
                if (file == null || !Files.isRegularFile(file)) return new Reply(404, null, null, null, null);
                return new Reply(200, path.endsWith(".png") ? "image/png" : "image/svg+xml", null, null, file);
            }
            case "/status" -> {
                if (!allowed && !blocked) devices.noteApp(peer);
                String state = allowed ? "APPROVED" : blocked ? DeviceRegistry.BLOCKED : DeviceRegistry.PENDING;
                return new Reply(200, "application/json", null, ("{\"status\":\"" + state + "\",\"ip\":\"" + ip + "\"}").getBytes(StandardCharsets.UTF_8), null);
            }
            case "/" + SETUP, "/CampusConnect.jar" -> {
                if (blocked) return Reply.html(403, page("bad", ip, false, browserLink, names));
                if (!allowed) devices.noteApp(peer);
                if (path.equals("/CampusConnect.jar")) {
                    byte[] jar = ClientPackage.jar(localIp, tcpPort);
                    return new Reply(200, "application/java-archive", "attachment; filename=\"CampusConnect.jar\"", jar, null);
                }
                Path setup = setupFile();
                if (setup == null) return Reply.html(404, page("missing", ip, true, browserLink, names));
                return new Reply(200, "application/vnd.microsoft.portable-executable", "attachment; filename=\"" + SETUP + "\"", null, setup);
            }
            case "/" + NAMES_FILE -> {
                List<String> n = names;
                if (blocked) return Reply.html(403, page("bad", ip, false, browserLink, n));
                if (n.isEmpty() || !campus.net.NetworkInfo.isIPv4(localIp)) return new Reply(404, null, null, null, null);
                return new Reply(200, "application/octet-stream", "attachment; filename=\"" + NAMES_FILE + "\"", namesScript(localIp, n), null);
            }
            case "/" -> {
                if (blocked) return Reply.html(403, page("bad", ip, false, browserLink, names));
                if (!allowed) {
                    devices.noteApp(peer);
                    return Reply.html(200, page("wait", ip, true, browserLink, names));
                }
                return Reply.html(200, page("ok", ip, true, browserLink, names));
            }
            default -> {
                return new Reply(404, null, null, null, null);
            }
        }
    }

    static final String NAMES_FILE = "campus-names.cmd";

    /**
     * A small Windows script for computers that use only the browser: it asks Windows for permission and writes the
     * web names into the hosts file, so that http://ines.ne and http://eugene.ne open this server.
     */
    static byte[] namesScript(String serverIp, List<String> names) {
        String b64 = campus.net.HostNames.encoded(campus.net.HostNames.script(serverIp, names));
        String first = "http://" + names.get(0) + "/";
        String script = String.join("\r\n",
                "@echo off",
                "rem Campus Connect: lets this computer open " + String.join(" and ", names) + " (server " + serverIp + ").",
                "net session >nul 2>&1",
                "if errorlevel 1 (",
                "  echo Windows will ask for permission to save the Campus Connect names on this computer...",
                "  powershell -NoProfile -Command \"Start-Process -FilePath '%~f0' -Verb RunAs\"",
                "  exit /b",
                ")",
                "powershell -NoProfile -ExecutionPolicy Bypass -EncodedCommand " + b64,
                "if errorlevel 1 (",
                "  echo.",
                "  echo The names could not be saved. Ask the Campus Connect administrator for help.",
                "  pause",
                "  exit /b 1",
                ")",
                "echo.",
                "echo Done. This computer now opens:",
                "for %%n in (" + String.join(" ", names) + ") do echo    http://%%n/",
                "echo.",
                "start \"\" " + first,
                "timeout /t 8",
                "");
        return script.getBytes(StandardCharsets.US_ASCII);
    }

    static Path setupFile() {
        List<Path> places = new ArrayList<>(List.of(campus.config.Folders.installer().resolve(SETUP)));
        try {
            Path code = Path.of(AppDownloadServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (code.getParent() != null) places.add(code.getParent().resolve(campus.config.Folders.installer()).resolve(SETUP));
        } catch (Exception ignored) {
        }
        for (Path p : places) if (Files.isRegularFile(p)) return p.toAbsolutePath();
        return null;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String page(String state, String ip, boolean allowed, String browserLink, List<String> names) throws IOException {
        Path setup = setupFile();
        String size = setup == null ? "" : " (" + Math.max(1, Math.round(Files.size(setup) / 1048576.0)) + " MB)";
        String box, action, steps;
        switch (state) {
            case "ok" -> box = status("ok", "check", "This computer is approved", "This computer (" + ip + ") can download Campus Connect now.");
            case "bad" -> box = status("bad", "block", "This computer is blocked by the administrator", "This computer (" + ip + ") cannot download Campus Connect. Ask the administrator to unblock it.");
            case "missing" -> box = status("wait", "alert", "The installer is not ready yet", "The administrator runs client\\build-client-package.ps1 once on the server computer. Until then, use the browser version or the file for computers that have Java.");
            default -> box = status("wait", "clock", "Download now; sign-in opens after approval",
                    "This computer (" + ip + ") has asked the administrator for access. Install Campus Connect now: it waits in the background and opens the sign-in window by itself as soon as the administrator approves this computer.");
        }
        if (allowed && setup != null) {
            action = "<a class=\"btn primary\" href=\"/" + SETUP + "\" download>" + icon("download") + "Download Campus Connect" + size + "</a>";
            steps = "<ol class=\"steps\">"
                    + "<li><b>Open the downloaded " + SETUP + ".</b> Nothing else is needed: Java is included.</li>"
                    + "<li><b>If Windows shows <i>Windows protected your PC</i></b>, click <b>More info</b> and then <b>Run anyway</b>. The program comes from your own campus server, not from the internet.</li>"
                    + (state.equals("ok") ? "<li><b>Campus Connect installs itself and opens.</b> Sign in, or click <i>Create an account</i>. It starts with Windows and finds the server by itself, even after its IP address changes.</li>"
                    : "<li><b>Campus Connect installs itself and opens.</b> Until the administrator approves this computer it shows <i>Waiting for administrator approval</i>; then the sign-in window opens by itself.</li>")
                    + "</ol>"
                    + "<p class=\"alt\">Computers that already have Java 17 or newer can also use <a href=\"/CampusConnect.jar\">CampusConnect.jar</a>.</p>";
        } else if (allowed) {
            action = "<a class=\"btn primary\" href=\"/CampusConnect.jar\" download>" + icon("download") + "Download CampusConnect.jar</a>";
            steps = "<ol class=\"steps\">"
                    + "<li><b>Java 17 or newer</b> must be installed on this computer.</li>"
                    + "<li><b>Save CampusConnect.jar</b> in its own folder, for example Documents\\CampusConnect, and double-click it.</li>"
                    + "<li><b>Sign in, or click <i>Create an account</i>.</b> It starts with Windows and finds the server by itself.</li>"
                    + "</ol>";
        } else {
            action = "<button class=\"btn locked\" disabled>" + icon("lock") + (state.equals("bad") ? "Download not available" : "Download locked until approval") + "</button>";
            steps = state.equals("bad") ? "" : "<ol class=\"steps muted\">"
                    + "<li><b>The administrator approves this computer</b> on the Network Computers page of the server.</li>"
                    + "<li><b>The download button unlocks here</b> by itself.</li>"
                    + "<li><b>Install Campus Connect</b> and sign in, or create an account.</li>"
                    + "</ol>";
        }
        String browser = browserLink == null || browserLink.isEmpty() || state.equals("bad") ? "" : "<div class=\"divider\"><span>Prefer the browser?</span></div>"
                + "<a class=\"btn outline\" href=\"" + esc(browserLink) + "\">" + icon("globe") + "Open Campus Connect in this browser</a>";
        String byName = names.isEmpty() || state.equals("bad") ? "" : "<div class=\"divider\"><span>Open Campus Connect by name</span></div>"
                + "<p class=\"alt\">If <b>" + String.join("</b> or <b>", names) + "</b> shows <i>This site can't be reached</i> on this computer, run this small file once and click <b>Yes</b> when Windows asks. "
                + "The desktop app does this for you.</p>"
                + "<a class=\"btn outline names\" href=\"/" + NAMES_FILE + "\" download>" + icon("globe") + "Set up " + esc(String.join(" and ", names)) + " on this computer</a>";
        String poll = state.equals("ok") || state.equals("missing") ? "" : "<script>(function(){var s='" + (state.equals("bad") ? "BLOCKED" : "PENDING") + "';"
                + "setInterval(function(){fetch('/status',{cache:'no-store'}).then(function(r){return r.json();}).then(function(d){if(d.status!==s)location.reload();}).catch(function(){});},"
                + (state.equals("bad") ? "10000" : "3000") + ");})();</script>";
        return TEMPLATE.replace("{{BOX}}", box).replace("{{ACTION}}", action).replace("{{STEPS}}", steps)
                .replace("{{BROWSER}}", browser).replace("{{NAMES}}", byName).replace("{{POLL}}", poll)
                .replace("{{TITLE}}", state.equals("bad") ? "Access blocked" : "Download Campus Connect");
    }

    private static String status(String kind, String icon, String title, String text) {
        return "<div class=\"status " + kind + "\"><div class=\"status-icon\">" + icon(icon) + "</div><div><div class=\"status-title\">"
                + esc(title) + "</div><div class=\"status-text\">" + esc(text) + "</div></div></div>";
    }

    private static String icon(String name) {
        String d = switch (name) {
            case "check" -> "<path d=\"M5 12.5 10 17.5 19.5 7\"/>";
            case "block" -> "<circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M5.6 5.6l12.8 12.8\"/>";
            case "alert" -> "<circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M12 7.5V13\"/><circle cx=\"12\" cy=\"16.5\" r=\".3\"/>";
            case "clock" -> "<circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M12 7v5l3.5 2\"/>";
            case "download" -> "<path d=\"M12 3.5v11.5M7 10.5l5 5 5-5M4 19.5h16\"/>";
            case "lock" -> "<rect x=\"4.5\" y=\"10.5\" width=\"15\" height=\"10\" rx=\"2.5\"/><path d=\"M8 10.5V7.5a4 4 0 0 1 8 0v3\"/>";
            case "globe" -> "<circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M3 12h18M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3z\"/>";
            case "shield" -> "<path d=\"M12 3l7.5 3v5.5c0 4.6-3.1 8.2-7.5 9.5-4.4-1.3-7.5-4.9-7.5-9.5V6z\"/><path d=\"M15.5 9.5 11 14l-2.5-2.5\"/>";
            case "monitor" -> "<rect x=\"2.5\" y=\"4\" width=\"19\" height=\"13\" rx=\"2.5\"/><path d=\"M8.5 21h7M12 17v4\"/>";
            case "chat" -> "<path d=\"M6.5 4h11A2.5 2.5 0 0 1 20 6.5v8a2.5 2.5 0 0 1-2.5 2.5H11l-4.5 3.5V17A2.5 2.5 0 0 1 4 14.5v-8A2.5 2.5 0 0 1 6.5 4z\"/><circle cx=\"8\" cy=\"10.5\" r=\".25\"/><circle cx=\"12\" cy=\"10.5\" r=\".25\"/><circle cx=\"16\" cy=\"10.5\" r=\".25\"/>";
            case "video" -> "<rect x=\"2\" y=\"6\" width=\"14\" height=\"12\" rx=\"2.5\"/><path d=\"M16 10.5 22 7v10l-6-3.5z\"/>";
            case "mail" -> "<rect x=\"3\" y=\"5\" width=\"18\" height=\"14\" rx=\"2.5\"/><path d=\"M3.5 7 12 13l8.5-6\"/>";
            default -> "<circle cx=\"9\" cy=\"8\" r=\"3.2\"/><path d=\"M3 19.5c0-3.4 2.7-5.6 6-5.6s6 2.2 6 5.6\"/><circle cx=\"17\" cy=\"9\" r=\"2.5\"/><path d=\"M16.2 13.8c2.9 0 4.8 2 4.8 4.7\"/>";
        };
        return "<svg class=\"ic\" viewBox=\"0 0 24 24\" aria-hidden=\"true\">" + d + "</svg>";
    }

    private static final String LOGO = "<svg class=\"logo\" viewBox=\"0 0 24 24\" aria-hidden=\"true\"><defs><linearGradient id=\"lg\" x1=\"0\" y1=\"0\" x2=\"1\" y2=\"1\">"
            + "<stop offset=\"0\" stop-color=\"#ef4444\"/><stop offset=\"1\" stop-color=\"#b91c1c\"/></linearGradient></defs>"
            + "<rect width=\"24\" height=\"24\" rx=\"4\" fill=\"url(#lg)\"/><rect x=\"9.5\" y=\"5\" width=\"10\" height=\"7.5\" rx=\"2\" fill=\"#fff\" fill-opacity=\".47\"/>"
            + "<path d=\"M16 12 18.5 14.8 17.6 11.5z\" fill=\"#fff\" fill-opacity=\".47\"/><rect x=\"4.5\" y=\"8.5\" width=\"11.5\" height=\"8.5\" rx=\"2.2\" fill=\"#fff\"/>"
            + "<path d=\"M7 16.6 5.6 19.6 9.8 16.6z\" fill=\"#fff\"/><circle cx=\"7.95\" cy=\"12.8\" r=\".75\" fill=\"#dc2626\"/><circle cx=\"10.55\" cy=\"12.8\" r=\".75\" fill=\"#dc2626\"/>"
            + "<circle cx=\"13.15\" cy=\"12.8\" r=\".75\" fill=\"#dc2626\"/></svg>";

    private static final String TEMPLATE = """
            <!doctype html>
            <html lang="en">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>{{TITLE}} - Campus Connect</title>
            <link rel="icon" href="/icon.svg">
            <style>
            *{box-sizing:border-box}
            html,body{margin:0;height:100%}
            body{font:15px/1.45 "Segoe UI",system-ui,-apple-system,Roboto,sans-serif;color:#111827;background:#f4f6f9}
            .page{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);min-height:100%}
            .hero{position:relative;display:flex;flex-direction:column;overflow:hidden;background:linear-gradient(#fff7f5,#fde8e6);border-right:1px solid #e5e7eb;min-height:100vh}
            .hero-text{padding:34px 44px 0}
            .brand{display:flex;align-items:center;gap:10px}
            .logo{width:38px;height:38px;flex:none}
            .card .logo{width:34px;height:34px}
            .brand-name{font-weight:700;font-size:17px;line-height:1.25}
            .card .brand-name{font-size:15px}
            .brand-tag{font-weight:700;font-size:10px;letter-spacing:.3px;color:#dc2626}
            h1.hero-title{font-size:clamp(28px,3vw,36px);line-height:1.25;margin:30px 0 10px}
            h1.hero-title span{color:#dc2626}
            .hero-sub{margin:0;max-width:460px;color:#6b7280}
            .art{flex:1;min-height:0;margin-top:10px}
            .art img{width:100%;height:100%;object-fit:cover;object-position:center bottom;display:block}
            .chips{position:absolute;left:0;right:0;bottom:22px;display:flex;flex-wrap:wrap;justify-content:center;gap:6px;padding:0 12px}
            .chip{display:inline-flex;align-items:center;gap:7px;padding:6px 12px 6px 10px;border-radius:999px;background:rgba(255,255,255,.92);border:1px solid #fecaca;font-size:12px;font-weight:600}
            .chip .ic{color:#dc2626;width:15px;height:15px}
            .side{display:flex;padding:28px 24px;overflow-y:auto}
            .card{margin:auto;width:100%;max-width:520px;background:#fff;border:1px solid #e5e7eb;border-radius:14px;box-shadow:0 10px 30px rgba(17,24,39,.06);padding:34px 38px 30px}
            .ic{width:16px;height:16px;flex:none;fill:none;stroke:currentColor;stroke-width:2;stroke-linecap:round;stroke-linejoin:round}
            h2{font-size:28px;margin:18px 0 4px}
            .lead{margin:0 0 20px;color:#6b7280;font-size:14px}
            .status{display:flex;gap:12px;align-items:flex-start;padding:14px 16px;border-radius:12px;border:1px solid;margin-bottom:18px}
            .status-icon{width:36px;height:36px;border-radius:10px;display:grid;place-items:center;flex:none;background:#fff}
            .status-icon .ic{width:19px;height:19px}
            .status-title{font-weight:700;font-size:14.5px}
            .status-text{font-size:13px;color:#374151;margin-top:2px}
            .status.ok{background:#ecfdf5;border-color:#a7f3d0;color:#047857}
            .status.wait{background:#fffbeb;border-color:#fde68a;color:#b45309}
            .status.wait .status-icon{animation:pulse 1.4s ease-in-out infinite}
            .status.bad{background:#fef2f2;border-color:#fecaca;color:#b91c1c}
            @keyframes pulse{50%{opacity:.45}}
            .btn{width:100%;height:46px;display:inline-flex;align-items:center;justify-content:center;gap:8px;border-radius:8px;font:inherit;font-size:14px;font-weight:600;text-decoration:none;border:1px solid transparent;cursor:pointer}
            .btn.primary{background:#dc2626;color:#fff}
            .btn.primary:hover{background:#b91c1c}
            .btn.locked{background:#f3f4f6;color:#9ca3af;border-color:#e5e7eb;cursor:not-allowed}
            .btn.outline{background:#fff;color:#111827;border-color:#e5e7eb;height:44px}
            .btn.outline:hover{background:#f3f4f6}
            .steps{list-style:none;counter-reset:s;margin:20px 0 0;padding:0}
            .steps li{counter-increment:s;position:relative;padding:0 0 14px 38px;font-size:13.5px;color:#374151}
            .steps li::before{content:counter(s);position:absolute;left:0;top:-1px;width:26px;height:26px;border-radius:50%;background:#fef2f2;color:#dc2626;font-weight:700;font-size:12.5px;display:grid;place-items:center}
            .steps.muted li::before{background:#f3f4f6;color:#6b7280}
            .steps b{color:#111827}
            .alt{font-size:12.5px;color:#6b7280;margin:0}
            .btn.names{margin-top:10px}
            a{color:#dc2626}
            .divider{display:flex;align-items:center;gap:12px;margin:20px 0 12px;color:#6b7280;font-size:12px}
            .divider::before,.divider::after{content:"";flex:1;height:1px;background:#e5e7eb}
            .foot{display:flex;align-items:center;gap:7px;margin-top:16px;color:#6b7280;font-size:12px}
            .foot .ic{color:#059669;width:15px;height:15px}
            @media (max-width:900px){.page{grid-template-columns:1fr}.hero{display:none}}
            @media (max-width:480px){.side{padding:12px}.card{padding:24px 20px}}
            </style>
            </head>
            <body>
            <div class="page">
            <section class="hero">
            <div class="hero-text">
            <div class="brand">{{LOGO}}<div><div class="brand-name">Campus Connect</div><div class="brand-tag">OFFLINE CAMPUS COMMUNICATION</div></div></div>
            <h1 class="hero-title">Install once.<br><span>Stay connected.</span></h1>
            <p class="hero-sub">The Campus Connect desktop app starts with Windows and finds the campus server by itself, even when its address changes.</p>
            </div>
            <div class="art"><img src="/people.png" alt="Four students and lecturers talking: one on a phone, one at a computer"></div>
            <div class="chips"><span class="chip">{{I_CHAT}}Messages</span><span class="chip">{{I_VIDEO}}Voice &amp; video</span><span class="chip">{{I_MAIL}}Email</span><span class="chip">{{I_GROUP}}Groups</span></div>
            </section>
            <section class="side">
            <div class="card">
            <div class="brand">{{LOGO}}<div><div class="brand-name">Campus Connect</div><div class="brand-tag">DESKTOP APP DOWNLOAD</div></div></div>
            <h2>Get the desktop app</h2>
            <p class="lead">Campus Connect for Windows, from your campus server.</p>
            {{BOX}}
            {{ACTION}}
            {{STEPS}}
            {{BROWSER}}
            {{NAMES}}
            <div class="foot">{{I_SHIELD}}Private campus network · No internet required</div>
            </div>
            </section>
            </div>
            {{POLL}}
            </body>
            </html>
            """
            .replace("{{LOGO}}", LOGO).replace("{{I_CHAT}}", icon("chat")).replace("{{I_VIDEO}}", icon("video"))
            .replace("{{I_MAIL}}", icon("mail")).replace("{{I_GROUP}}", icon("group")).replace("{{I_SHIELD}}", icon("shield"));
}
