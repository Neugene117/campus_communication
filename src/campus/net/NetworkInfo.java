package campus.net;

import java.net.*;
import java.util.*;

public final class NetworkInfo {
    private NetworkInfo() {
    }

    public record Lan(String adapter, Inet4Address address, int prefix, Inet4Address broadcast) {
        public boolean contains(InetAddress other) {
            if (!(other instanceof Inet4Address)) return false;
            int mask = prefix == 0 ? 0 : -1 << (32 - prefix);
            return (toInt(address) & mask) == (toInt(other) & mask);
        }

        public boolean virtual() {
            String n = adapter.toLowerCase(Locale.ROOT);
            return n.contains("virtual") || n.contains("vethernet") || n.contains("vmware") || n.contains("hyper-v")
                    || n.contains("wsl") || n.contains("docker") || n.contains("vpn") || n.contains("tap-") || n.contains("tunnel");
        }
    }

    private static volatile Set<InetAddress> localCache = Set.of();
    private static volatile long localCacheTime;
    private static final Map<InetAddress, Long> notLocal = new java.util.concurrent.ConcurrentHashMap<>();

    public static List<Lan> lans() {
        List<Lan> list = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getAddress() instanceof Inet4Address a && !a.isLinkLocalAddress()) {
                        Inet4Address b = ia.getBroadcast() instanceof Inet4Address x ? x : null;
                        list.add(new Lan(ni.getDisplayName(), a, ia.getNetworkPrefixLength(), b));
                    }
                }
            }
        } catch (SocketException ignored) {
        }
        return list;
    }

    public static List<String> addresses() {
        List<String> real = new ArrayList<>(), virtual = new ArrayList<>();
        for (Lan l : lans()) (l.virtual() ? virtual : real).add(l.address().getHostAddress());
        if (real.isEmpty()) real.addAll(virtual);
        return real;
    }

    public static boolean isThisComputer(InetAddress a) {
        if (a == null) return false;
        if (a.isLoopbackAddress() || a.isAnyLocalAddress()) return true;
        long now = System.currentTimeMillis();
        boolean miss = !localCache.contains(a);
        Long checked = miss ? notLocal.get(a) : null;
        if (now - localCacheTime > 30_000 || (miss && (checked == null || now - checked > 30_000))) {
            Set<InetAddress> next = new HashSet<>();
            try {
                for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces()))
                    next.addAll(Collections.list(ni.getInetAddresses()));
            } catch (SocketException ignored) {
            }
            localCache = next;
            localCacheTime = now;
        }
        boolean local = localCache.contains(a);
        if (!local && notLocal.size() < 10_000) notLocal.put(a, now);
        return local;
    }

    public static String hostName() {
        String name = System.getenv("COMPUTERNAME");
        if (name == null || name.isBlank()) {
            try {
                name = InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                name = "";
            }
        }
        return clean(name);
    }

    public static String clean(String name) {
        if (name == null) return "";
        String s = name.replaceAll("[^A-Za-z0-9._-]", "");
        return s.length() > 63 ? s.substring(0, 63) : s;
    }

    public static boolean isIPv4(String ip) {
        if (ip == null || !ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) return false;
        for (String part : ip.split("\\.")) {
            if (part.length() > 1 && part.startsWith("0")) return false;
            if (Integer.parseInt(part) > 255) return false;
        }
        return true;
    }

    public static int toInt(InetAddress a) {
        byte[] b = a.getAddress();
        return ((b[0] & 255) << 24) | ((b[1] & 255) << 16) | ((b[2] & 255) << 8) | (b[3] & 255);
    }

    public static Inet4Address fromInt(int v) {
        try {
            return (Inet4Address) InetAddress.getByAddress(new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v});
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
