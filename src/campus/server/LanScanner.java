package campus.server;

import campus.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

final class LanScanner {
    record Found(String ip, String mac, String hostname) {
    }

    /** Largest subnet scanned completely (a /16). Bigger networks are scanned in the /16 around the server. */
    private static final int SMALLEST_PREFIX = 16;
    private static final int THREADS = 256, PING_TIMEOUT = 500;
    /** Ports that answer (or actively refuse) on most Windows, Linux and macOS computers, even when ping is blocked. */
    private static final int[] PROBE_PORTS = {445, 139, 135, 3389, 22, 80, 443, 5357, 7680, 5040, 62078};
    private static final Pattern WINDOWS_ARP = Pattern.compile("^\\s*(\\d{1,3}(?:\\.\\d{1,3}){3})\\s+([0-9a-fA-F]{2}(?:-[0-9a-fA-F]{2}){5})\\s");
    private static final Pattern UNIX_ARP = Pattern.compile("\\((\\d{1,3}(?:\\.\\d{1,3}){3})\\) at ([0-9a-fA-F]{1,2}(?::[0-9a-fA-F]{1,2}){5})");

    static List<String> describe(List<NetworkInfo.Lan> lans) {
        List<String> out = new ArrayList<>();
        for (NetworkInfo.Lan lan : lans) {
            int prefix = effectivePrefix(lan);
            int mask = prefix == 0 ? 0 : -1 << (32 - prefix);
            out.add(NetworkInfo.fromInt(NetworkInfo.toInt(lan.address()) & mask).getHostAddress() + "/" + prefix + " (" + lan.adapter() + ")");
        }
        return out;
    }

    static List<NetworkInfo.Lan> targets() {
        List<NetworkInfo.Lan> real = new ArrayList<>(), virtual = new ArrayList<>();
        for (NetworkInfo.Lan lan : NetworkInfo.lans()) (lan.virtual() ? virtual : real).add(lan);
        // A network card shared with Hyper-V shows up as "vEthernet": scan it rather than nothing.
        return real.isEmpty() ? virtual : real;
    }

    private static int effectivePrefix(NetworkInfo.Lan lan) {
        return Math.min(Math.max(lan.prefix(), SMALLEST_PREFIX), 30);
    }

    List<Found> scan(List<NetworkInfo.Lan> lans) {
        Set<String> own = new HashSet<>();
        List<Inet4Address> hosts = new ArrayList<>();
        Set<Integer> queued = new HashSet<>();
        for (NetworkInfo.Lan lan : lans) {
            own.add(lan.address().getHostAddress());
            int prefix = effectivePrefix(lan);
            int mask = -1 << (32 - prefix);
            int self = NetworkInfo.toInt(lan.address()), network = self & mask, size = ~mask - 1;
            List<Integer> range = new ArrayList<>(size);
            for (int i = 1; i <= size; i++) if (queued.add(network + i)) range.add(network + i);
            // Nearest addresses first: computers in the server's own part of the network appear quickly.
            range.sort(Comparator.comparingLong(v -> Math.abs((long) v - self)));
            for (int v : range) hosts.add(NetworkInfo.fromInt(v));
        }
        Set<String> alive = ConcurrentHashMap.newKeySet();
        // Windows keeps only about 256 ARP entries per adapter and drops old ones while a big network is scanned,
        // so the table is read again and again during the scan instead of once at the end.
        Map<String, String> macs = new ConcurrentHashMap<>();
        ScheduledExecutorService arp = Executors.newSingleThreadScheduledExecutor(daemon("lan-arp"));
        arp.scheduleWithFixedDelay(() -> macs.putAll(arpTable()), 0, 1500, TimeUnit.MILLISECONDS);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS, daemon("lan-ping"));
        try {
            for (Inet4Address host : hosts) {
                if (own.contains(host.getHostAddress())) continue;
                pool.execute(() -> {
                    try {
                        if (host.isReachable(PING_TIMEOUT)) alive.add(host.getHostAddress());
                    } catch (IOException ignored) {
                    }
                });
            }
            pool.shutdown();
            long limit = 60_000L + (long) hosts.size() * PING_TIMEOUT / THREADS * 3;
            pool.awaitTermination(limit, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
            arp.shutdownNow();
        }
        macs.putAll(arpTable());
        Map<String, String> found = new TreeMap<>(Comparator.comparingLong(LanScanner::order));
        for (String ip : alive) found.put(ip, macs.getOrDefault(ip, ""));
        for (var e : macs.entrySet()) {
            String ip = e.getKey();
            if (own.contains(ip) || !inside(ip, lans)) continue;
            found.putIfAbsent(ip, e.getValue());
        }
        Map<String, String> names = hostnames(found.keySet());
        List<Found> result = new ArrayList<>();
        for (var e : found.entrySet()) result.add(new Found(e.getKey(), e.getValue(), names.getOrDefault(e.getKey(), "")));
        return result;
    }

    /**
     * Looks for one computer by its address, also when it blocks ping: a refused connection, an ARP reply or a
     * NetBIOS answer each prove that a computer uses the address. Returns null when nothing answers.
     */
    static Found probe(String ip) {
        Inet4Address target;
        try {
            target = (Inet4Address) InetAddress.getByName(ip);
        } catch (Exception e) {
            return null;
        }
        ExecutorService pool = Executors.newFixedThreadPool(PROBE_PORTS.length + 2, daemon("lan-probe"));
        CompletableFuture<Boolean> answered = new CompletableFuture<>();
        CompletableFuture<String> netbios = new CompletableFuture<>();
        try {
            pool.execute(() -> {
                try {
                    if (target.isReachable(1500)) answered.complete(true);
                } catch (IOException ignored) {
                }
            });
            pool.execute(() -> netbios.complete(netbiosName(target, 1500)));
            for (int port : PROBE_PORTS) pool.execute(() -> {
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress(target, port), 1500);
                    answered.complete(true);
                } catch (ConnectException e) {
                    // "Connection refused" comes from the computer itself: something is at this address.
                    String m = String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
                    if (m.contains("refused")) answered.complete(true);
                } catch (IOException ignored) {
                }
            });
            long deadline = System.currentTimeMillis() + 2600;
            String name = "";
            try {
                name = netbios.get(2600, TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
            }
            boolean alive = !name.isEmpty();
            if (!alive) {
                try {
                    alive = answered.get(Math.max(1, deadline - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                } catch (Exception ignored) {
                }
            }
            String mac = arpTable().getOrDefault(ip, "");
            if (!alive && mac.isEmpty()) return null;
            if (name.isEmpty()) {
                // Windows' reverse lookup can take several seconds when the network has no name for the address.
                Future<String> lookup = pool.submit(() -> reverse(ip));
                try {
                    name = lookup.get(1500, TimeUnit.MILLISECONDS);
                } catch (Exception ignored) {
                }
            }
            return new Found(ip, mac, name);
        } finally {
            pool.shutdownNow();
        }
    }

    static Map<String, String> arpTable() {
        Map<String, String> out = new HashMap<>();
        try {
            Process p = new ProcessBuilder("arp", "-a").redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.defaultCharset()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    Matcher m = WINDOWS_ARP.matcher(line);
                    if (!m.find()) m = UNIX_ARP.matcher(line);
                    else m.reset();
                    if (!m.find()) continue;
                    String ip = m.group(1), mac = m.group(2).toLowerCase(Locale.ROOT).replace(':', '-');
                    if (mac.equals("ff-ff-ff-ff-ff-ff") || mac.equals("00-00-00-00-00-00") || mac.startsWith("01-00-5e")) continue;
                    if (ip.endsWith(".255") || ip.startsWith("224.") || ip.startsWith("239.")) continue;
                    out.put(ip, mac);
                }
            }
            p.waitFor(5, TimeUnit.SECONDS);
            p.destroy();
        } catch (Exception ignored) {
        }
        return out;
    }

    private static boolean inside(String ip, List<NetworkInfo.Lan> lans) {
        try {
            InetAddress a = InetAddress.getByName(ip);
            for (NetworkInfo.Lan lan : lans) {
                if (!lan.contains(a)) continue;
                int v = NetworkInfo.toInt(a), mask = -1 << (32 - lan.prefix());
                if ((v & ~mask) != 0 && (v | mask) != -1) return true;
            }
        } catch (UnknownHostException ignored) {
        }
        return false;
    }

    private static Map<String, String> hostnames(Collection<String> ips) {
        Map<String, String> out = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(48, daemon("lan-names"));
        try {
            for (String ip : ips) pool.execute(() -> {
                String name = reverse(ip);
                if (name.isEmpty()) {
                    try {
                        name = netbiosName((Inet4Address) InetAddress.getByName(ip), 1200);
                    } catch (Exception ignored) {
                    }
                }
                if (!name.isEmpty()) out.put(ip, name);
            });
            pool.shutdown();
            pool.awaitTermination(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }
        return out;
    }

    static String reverse(String ip) {
        try {
            String name = InetAddress.getByName(ip).getCanonicalHostName();
            return name.equals(ip) ? "" : NetworkInfo.clean(name);
        } catch (Exception e) {
            return "";
        }
    }

    /** Asks a computer for its Windows (NetBIOS) name on UDP 137; works without any DNS server on the network. */
    static String netbiosName(Inet4Address target, int timeoutMs) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(timeoutMs);
            ByteArrayOutputStream q = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(q);
            int id = ThreadLocalRandom.current().nextInt(1, 0xffff);
            out.writeShort(id);
            out.writeShort(0);
            out.writeShort(1);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
            out.writeByte(32);
            byte[] wildcard = new byte[16];
            wildcard[0] = '*';
            for (byte b : wildcard) {
                out.writeByte('A' + ((b >> 4) & 15));
                out.writeByte('A' + (b & 15));
            }
            out.writeByte(0);
            out.writeShort(0x21);
            out.writeShort(1);
            byte[] question = q.toByteArray();
            socket.send(new DatagramPacket(question, question.length, target, 137));
            byte[] buffer = new byte[1500];
            DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
            socket.receive(reply);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(buffer, 0, reply.getLength()));
            if (in.readUnsignedShort() != id) return "";
            in.skipBytes(4);
            int answers = in.readUnsignedShort();
            in.skipBytes(4);
            if (answers < 1) return "";
            for (int len; (len = in.readUnsignedByte()) != 0; ) {
                if ((len & 0xc0) == 0xc0) {
                    in.readUnsignedByte();
                    break;
                }
                in.skipBytes(len);
            }
            in.skipBytes(2 + 2 + 4 + 2);
            int count = in.readUnsignedByte();
            for (int i = 0; i < count; i++) {
                byte[] raw = in.readNBytes(15);
                int suffix = in.readUnsignedByte(), flags = in.readUnsignedShort();
                if (raw.length < 15) break;
                if (suffix == 0 && (flags & 0x8000) == 0) return NetworkInfo.clean(new String(raw, StandardCharsets.US_ASCII).trim());
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    static long order(String ip) {
        try {
            return NetworkInfo.toInt(InetAddress.getByName(ip)) & 0xffffffffL;
        } catch (UnknownHostException e) {
            return Long.MAX_VALUE;
        }
    }

    static ThreadFactory daemon(String name) {
        return r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        };
    }
}
