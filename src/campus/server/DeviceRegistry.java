package campus.server;

import campus.dao.ClientDAO;
import campus.net.DeviceId;
import campus.net.NetworkInfo;
import java.net.*;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

final class DeviceRegistry {
    static final String APPROVED = "APPROVED", PENDING = "PENDING", BLOCKED = "BLOCKED", DETECTED = "DETECTED", SERVER = "SERVER", UNKNOWN = "UNKNOWN";

    record Peer(InetAddress address, String deviceId, String hostname) {
        Peer {
            if (!DeviceId.valid(deviceId)) deviceId = null;
            hostname = NetworkInfo.clean(hostname);
        }
        String ip() {
            return address.getHostAddress();
        }
        static Peer of(InetAddress a) {
            return new Peer(a, null, "");
        }
    }

    private record Row(int id, String deviceId, String ip, String label, String status, String hostname, String mac, String lastSeen) {
    }

    private record Snapshot(List<Row> all, Map<String, Row> byDevice, Map<String, Row> byAddress, Map<String, Row> deviceByIp) {
    }

    private static final class Seen {
        volatile String hostname = "", mac = "";
        volatile long appAt, networkAt;
        volatile boolean lookingUp;
    }

    private final ClientDAO dao;
    private final Consumer<String[]> accessRequested;
    private final Consumer<String> scanFinished;
    private final Runnable devicesChanged;
    private volatile Snapshot snapshot = new Snapshot(List.of(), Map.of(), Map.of(), Map.of());
    private final Map<String, Seen> seen = new ConcurrentHashMap<>();
    private final Map<String, Long> saved = new ConcurrentHashMap<>();
    private final ExecutorService background = Executors.newSingleThreadExecutor(LanScanner.daemon("device-registry"));
    private final ExecutorService names = Executors.newFixedThreadPool(2, LanScanner.daemon("device-names"));
    private final LanScanner scanner = new LanScanner();
    private volatile boolean scanning;
    private volatile long lastScan, lastScanTook;
    private volatile String scanSummary = "The network has not been scanned yet.";

    DeviceRegistry(ClientDAO dao, Consumer<String[]> accessRequested, Consumer<String> scanFinished, Runnable devicesChanged) {
        this.dao = dao;
        this.accessRequested = accessRequested;
        this.scanFinished = scanFinished;
        this.devicesChanged = devicesChanged;
    }

    synchronized void reload() throws SQLException {
        List<Row> all = new ArrayList<>();
        Map<String, Row> byDevice = new HashMap<>(), byAddress = new HashMap<>(), deviceByIp = new HashMap<>();
        for (String[] r : dao.list()) {
            Row row = new Row(Integer.parseInt(r[0]), r[1].isEmpty() ? null : r[1], r[2], r[3], r[4], r[5], r[6], r[7]);
            all.add(row);
            if (row.deviceId() != null) {
                byDevice.put(row.deviceId(), row);
                if (!row.ip().isEmpty()) deviceByIp.put(row.ip(), row);
            } else if (!row.ip().isEmpty()) byAddress.put(row.ip(), row);
        }
        snapshot = new Snapshot(List.copyOf(all), Map.copyOf(byDevice), Map.copyOf(byAddress), Map.copyOf(deviceByIp));
    }

    String status(Peer p) {
        if (NetworkInfo.isThisComputer(p.address())) return SERVER;
        Snapshot s = snapshot;
        Row byAddress = s.byAddress().get(p.ip());
        if (p.deviceId() != null) {
            Row device = s.byDevice().get(p.deviceId());
            if (device != null) {
                if (device.status().equals(PENDING) && byAddress != null && !byAddress.status().equals(PENDING)) return byAddress.status();
                return device.status();
            }
            return byAddress != null ? byAddress.status() : UNKNOWN;
        }
        if (byAddress != null) return byAddress.status();
        Row device = s.deviceByIp().get(p.ip());
        return device != null ? device.status() : UNKNOWN;
    }

    boolean permitted(Peer p) {
        String s = status(p);
        return s.equals(SERVER) || s.equals(APPROVED);
    }

    private Seen seen(String ip) {
        return seen.computeIfAbsent(ip, k -> new Seen());
    }

    void noteApp(Peer p) {
        if (!(p.address() instanceof Inet4Address) || NetworkInfo.isThisComputer(p.address())) return;
        String ip = p.ip();
        long now = System.currentTimeMillis();
        Seen s = seen(ip);
        s.appAt = now;
        s.networkAt = now;
        if (!p.hostname().isEmpty()) s.hostname = p.hostname();
        Snapshot now0 = snapshot;
        Row known = p.deviceId() == null ? null : now0.byDevice().get(p.deviceId());
        Row decided = now0.byAddress().get(ip);
        boolean urgent = p.deviceId() != null && (known == null || (decided != null && known.status().equals(PENDING) && !decided.status().equals(PENDING)));
        String key = p.deviceId() != null ? p.deviceId() + "@" + ip : ip;
        Long last = saved.get(key);
        if (!urgent && last != null && now - last < 10_000) return;
        saved.put(key, now);
        if (s.hostname.isEmpty() && !s.lookingUp) {
            s.lookingUp = true;
            names.execute(() -> {
                try {
                    String found = LanScanner.reverse(ip);
                    if (!found.isEmpty() && s.hostname.isEmpty()) {
                        s.hostname = found;
                        background.execute(() -> {
                            try {
                                Snapshot snap = snapshot;
                                Row r = p.deviceId() != null && snap.byDevice().containsKey(p.deviceId()) ? snap.byDevice().get(p.deviceId()) : snap.byAddress().get(ip);
                                if (r != null && r.hostname().isEmpty()) {
                                    dao.touch(r.id(), null, found, s.mac);
                                    changed();
                                }
                            } catch (Exception e) {
                                System.err.println("Device registry: " + e.getMessage());
                            }
                        });
                    }
                } finally {
                    s.lookingUp = false;
                }
            });
        }
        background.execute(() -> {
            try {
                Snapshot snap = snapshot;
                Row device = p.deviceId() == null ? null : snap.byDevice().get(p.deviceId());
                Row byAddress = snap.byAddress().get(ip);
                if (device != null) {
                    if (byAddress != null && device.status().equals(PENDING) && !byAddress.status().equals(PENDING)) {
                        dao.merge(device.id(), byAddress.id());
                        changed();
                    } else {
                        dao.touch(device.id(), ip, s.hostname, s.mac);
                        if (!ip.equals(device.ip())) {
                            System.out.println("Computer " + device.label() + " moved from " + (device.ip().isEmpty() ? "?" : device.ip()) + " to " + ip);
                            changed();
                        }
                    }
                } else if (byAddress != null) {
                    if (p.deviceId() != null && dao.bind(byAddress.id(), p.deviceId(), s.hostname)) changed();
                    else dao.touch(byAddress.id(), null, s.hostname, s.mac);
                } else if (dao.requestAccess(p.deviceId(), ip, s.hostname)) {
                    changed();
                    System.out.println("Access request from " + (s.hostname.isEmpty() ? "" : s.hostname + " ") + ip + " - approve it in Admin.");
                    accessRequested.accept(new String[]{ip, s.hostname});
                } else if (p.deviceId() == null) {
                    Row other = snap.deviceByIp().get(ip);
                    if (other != null) dao.touch(other.id(), null, s.hostname, s.mac);
                }
            } catch (Exception e) {
                System.err.println("Device registry: " + e.getMessage());
            }
        });
    }

    private void changed() throws SQLException {
        reload();
        devicesChanged.run();
    }

    void approve(String key, String label) throws SQLException {
        Row r = row(key);
        if (r != null) {
            dao.setStatus(r.id(), APPROVED);
            if (label != null && !label.isBlank()) dao.rename(r.id(), label.trim());
        } else {
            Seen s = seen.get(key);
            dao.setAddressStatus(address(key), APPROVED, label, s == null ? null : s.hostname, s == null ? null : s.mac);
        }
        reload();
    }

    void block(String key) throws SQLException {
        Row r = row(key);
        if (r != null) dao.setStatus(r.id(), BLOCKED);
        else {
            Seen s = seen.get(key);
            dao.setAddressStatus(address(key), BLOCKED, null, s == null ? null : s.hostname, s == null ? null : s.mac);
        }
        reload();
    }

    void remove(String key) throws SQLException {
        Row r = row(key);
        if (r != null) dao.remove(r.id());
        reload();
    }

    void rename(String key, String label) throws SQLException {
        Row r = row(key);
        if (r == null) throw new IllegalArgumentException("Approve or block this computer first, then rename it.");
        dao.rename(r.id(), label);
        reload();
    }

    boolean refersTo(String key, Peer p) {
        Row r = row(key);
        if (r == null) return NetworkInfo.isIPv4(key) && (key.equals(p.ip()) || isServerAddress(key));
        if (r.deviceId() != null && r.deviceId().equals(p.deviceId())) return true;
        return r.deviceId() == null && r.ip().equals(p.ip());
    }

    boolean isServerAddress(String ip) {
        try {
            return NetworkInfo.isThisComputer(InetAddress.getByName(ip));
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private Row row(String key) {
        if (key == null || !key.startsWith("#")) return null;
        int id;
        try {
            id = Integer.parseInt(key.substring(1));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Unknown computer");
        }
        for (Row r : snapshot.all()) if (r.id() == id) return r;
        throw new IllegalArgumentException("This computer is no longer in the list. Refresh and try again.");
    }

    private String address(String key) {
        if (!NetworkInfo.isIPv4(key)) throw new IllegalArgumentException("Enter a valid IPv4 address, for example 192.168.1.25");
        if (isServerAddress(key)) throw new IllegalArgumentException("This is the server computer; it always has access");
        return key;
    }

    synchronized boolean scan(boolean force) {
        // Automatic scans wait at least a minute, and longer on big networks where one scan takes minutes.
        if (scanning || (!force && System.currentTimeMillis() - lastScan < Math.max(60_000, 3 * lastScanTook))) return false;
        scanning = true;
        scanSummary = "Scanning the local network…";
        Thread t = new Thread(() -> {
            long started = System.currentTimeMillis();
            try {
                List<NetworkInfo.Lan> lans = LanScanner.targets();
                if (lans.isEmpty()) {
                    scanSummary = "No active network adapter. Connect this computer to the local network.";
                    return;
                }
                List<LanScanner.Found> found = scanner.scan(lans);
                long now = System.currentTimeMillis();
                for (LanScanner.Found f : found) {
                    Seen s = seen(f.ip());
                    s.networkAt = now;
                    if (!f.mac().isEmpty()) s.mac = f.mac();
                    if (!f.hostname().isEmpty() && s.hostname.isEmpty()) s.hostname = f.hostname();
                }
                scanSummary = found.size() + " computer" + (found.size() == 1 ? "" : "s") + " found on " + String.join(", ", LanScanner.describe(lans))
                        + " in " + Math.max(1, (now - started) / 1000) + " s.";
            } catch (Exception e) {
                scanSummary = "Network scan failed: " + e.getMessage();
            } finally {
                lastScan = System.currentTimeMillis();
                lastScanTook = lastScan - started;
                scanning = false;
                scanFinished.accept(scanSummary);
            }
        }, "lan-scan");
        t.setDaemon(true);
        t.start();
        return true;
    }

    /**
     * Looks for one computer by its IPv4 address (the search on the Admin page). A computer that answers is added to
     * the list as "Detected", so it can be approved. Returns {found 1/0, ip, hostname, mac, explanation}.
     */
    String[] probe(String ip) {
        if (!NetworkInfo.isIPv4(ip)) throw new IllegalArgumentException("Enter a complete IPv4 address, for example 192.168.1.25");
        if (isServerAddress(ip)) return new String[]{"1", ip, NetworkInfo.hostName(), "", "This is the server computer."};
        Seen known = seen.get(ip);
        LanScanner.Found f = LanScanner.probe(ip);
        long now = System.currentTimeMillis();
        boolean app = known != null && now - known.appAt < 120_000;
        if (f == null && !app) {
            boolean local = false;
            for (NetworkInfo.Lan lan : LanScanner.targets()) {
                try {
                    if (lan.contains(InetAddress.getByName(ip))) local = true;
                } catch (UnknownHostException ignored) {
                }
            }
            return new String[]{"0", ip, "", "", local
                    ? "No computer answered at " + ip + ". It may be switched off, asleep, or its firewall blocks every request."
                    : ip + " is not on this server's network (" + String.join(", ", LanScanner.describe(LanScanner.targets())) + "), and nothing answered there."};
        }
        Seen s = seen(ip);
        s.networkAt = now;
        if (f != null && !f.mac().isEmpty()) s.mac = f.mac();
        if (f != null && !f.hostname().isEmpty() && s.hostname.isEmpty()) s.hostname = f.hostname();
        return new String[]{"1", ip, s.hostname, s.mac, "Found a computer at " + ip + (s.hostname.isEmpty() ? "" : " (" + s.hostname + ")") + "."};
    }

    String[] scanState() {
        return new String[]{scanning ? "1" : "0", scanSummary, String.join(", ", NetworkInfo.addresses()), lastScan == 0 ? "" : time(lastScan)};
    }

    List<String[]> rows(Map<String, List<String>> signedIn) throws SQLException {
        reload();
        long now = System.currentTimeMillis();
        List<String[]> list = new ArrayList<>();
        Set<String> listedIps = new HashSet<>();
        String serverName = NetworkInfo.hostName();
        List<String> serverIps = NetworkInfo.addresses();
        String serverIp = serverIps.isEmpty() ? "127.0.0.1" : serverIps.get(0);
        List<String> serverUsers = new ArrayList<>();
        for (var e : signedIn.entrySet()) if (NetworkInfo.isIPv4(e.getKey()) && isServerAddress(e.getKey())) serverUsers.addAll(e.getValue());
        list.add(new String[]{serverIp, String.join(", ", serverIps.isEmpty() ? List.of(serverIp) : serverIps), "This server (" + serverName + ")", SERVER, serverName, "", "1", String.join(", ", serverUsers), "Now"});
        listedIps.addAll(serverIps);
        for (Row r : snapshot.all()) {
            Seen s = r.ip().isEmpty() ? null : seen.get(r.ip());
            boolean app = s != null && now - s.appAt < 120_000;
            List<String> users = new ArrayList<>();
            if (r.deviceId() != null) users.addAll(signedIn.getOrDefault(r.deviceId(), List.of()));
            else if (!r.ip().isEmpty()) users.addAll(signedIn.getOrDefault(r.ip(), List.of()));
            String last = r.lastSeen();
            if (!users.isEmpty()) last = "Now";
            else if (s != null && Math.max(s.appAt, s.networkAt) > 0 && now - Math.max(s.appAt, s.networkAt) < 600_000) last = time(Math.max(s.appAt, s.networkAt));
            list.add(new String[]{"#" + r.id(), r.ip(), r.label(), r.status(), r.hostname().isEmpty() && s != null ? s.hostname : r.hostname(),
                    r.mac().isEmpty() && s != null ? s.mac : r.mac(), app || !users.isEmpty() ? "1" : "0", String.join(", ", users), last});
            if (!r.ip().isEmpty()) listedIps.add(r.ip());
        }
        for (var e : seen.entrySet()) {
            String ip = e.getKey();
            if (listedIps.contains(ip) || isServerAddress(ip)) continue;
            Seen s = e.getValue();
            long last = Math.max(s.appAt, s.networkAt);
            list.add(new String[]{ip, ip, "", DETECTED, s.hostname, s.mac, now - s.appAt < 120_000 ? "1" : "0", "", last > 0 ? time(last) : ""});
        }
        List<String> order = List.of(PENDING, SERVER, APPROVED, DETECTED, BLOCKED);
        list.sort(Comparator.<String[]>comparingInt(r -> order.indexOf(r[3])).thenComparingLong(r -> r[1].isEmpty() ? Long.MAX_VALUE : LanScanner.order(r[1].split(",")[0].trim())));
        return list;
    }

    private static String time(long millis) {
        return new SimpleDateFormat("dd MMM HH:mm:ss").format(new Date(millis));
    }
}
