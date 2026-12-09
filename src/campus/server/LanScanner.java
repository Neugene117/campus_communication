package campus.server;

import campus.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

final class LanScanner {
    record Found(String ip, String mac, String hostname) {
    }

    private static final int MAX_HOSTS = 4094;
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
        List<NetworkInfo.Lan> real = new ArrayList<>();
        for (NetworkInfo.Lan lan : NetworkInfo.lans()) if (!lan.virtual()) real.add(lan);
        return real;
    }

    private static int effectivePrefix(NetworkInfo.Lan lan) {
        return lan.prefix() < 20 ? 22 : Math.min(lan.prefix(), 30);
    }

    List<Found> scan(List<NetworkInfo.Lan> lans) {
        List<Inet4Address> hosts = new ArrayList<>();
        Set<String> own = new HashSet<>();
        for (NetworkInfo.Lan lan : lans) {
            own.add(lan.address().getHostAddress());
            int prefix = effectivePrefix(lan);
            int mask = -1 << (32 - prefix);
            int network = NetworkInfo.toInt(lan.address()) & mask;
            int size = Math.min(~mask - 1, MAX_HOSTS);
            for (int i = 1; i <= size; i++) hosts.add(NetworkInfo.fromInt(network + i));
        }
        Set<String> alive = ConcurrentHashMap.newKeySet();
        ExecutorService pool = Executors.newFixedThreadPool(128, daemon("lan-ping"));
        try {
            List<Future<?>> jobs = new ArrayList<>();
            for (Inet4Address host : hosts) {
                if (own.contains(host.getHostAddress())) continue;
                jobs.add(pool.submit(() -> {
                    try {
                        if (host.isReachable(600)) alive.add(host.getHostAddress());
                    } catch (IOException ignored) {
                    }
                }));
            }
            for (Future<?> job : jobs) {
                try {
                    job.get(10, TimeUnit.SECONDS);
                } catch (Exception ignored) {
                }
            }
        } finally {
            pool.shutdownNow();
        }
        Map<String, String> macs = arpTable();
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
        ExecutorService pool = Executors.newFixedThreadPool(32, daemon("lan-names"));
        try {
            List<Future<?>> jobs = new ArrayList<>();
            for (String ip : ips) jobs.add(pool.submit(() -> {
                String name = reverse(ip);
                if (!name.isEmpty()) out.put(ip, name);
            }));
            long end = System.currentTimeMillis() + 8000;
            for (Future<?> job : jobs) {
                try {
                    job.get(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                } catch (Exception ignored) {
                }
            }
        } finally {
            pool.shutdownNow();
        }
        return out;
    }

    static String reverse(String ip) {
        try {
            String name = InetAddress.getByName(ip).getCanonicalHostName();
            return name.equals(ip) ? "" : name;
        } catch (Exception e) {
            return "";
        }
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
