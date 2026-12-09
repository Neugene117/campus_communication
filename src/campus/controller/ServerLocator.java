package campus.controller;

import campus.net.Discovery;
import campus.net.NetworkInfo;
import java.net.InetAddress;

public final class ServerLocator {
    public enum State { ONLINE, PENDING, BLOCKED, OFFLINE }

    public record Result(State state, String host, int port, String message) {
    }

    private static volatile long lastSweep;

    private ServerLocator() {
    }

    public static Result locate(String host, int port, int discoveryPort) {
        Result r = check(host, port, onThisNetwork(host) ? 2000 : 700);
        if (r.state() == State.OFFLINE) {
            Discovery.Server s = Discovery.find(host, discoveryPort, 1500);
            if (s == null && System.currentTimeMillis() - lastSweep > 15_000) {
                lastSweep = System.currentTimeMillis();
                s = Discovery.sweep(discoveryPort, 1500);
            }
            if (s != null) {
                Result found = check(s.host(), s.port(), 2000);
                if (found.state() != State.OFFLINE) return found;
            }
        } else if (r.state() == State.PENDING) {
            Discovery.find(host, discoveryPort, 400);
        }
        return r;
    }

    public static boolean onThisNetwork(String host) {
        if (host == null || host.isBlank()) return false;
        if (!NetworkInfo.isIPv4(host)) return true;
        try {
            InetAddress a = InetAddress.getByName(host);
            if (a.isLoopbackAddress()) return true;
            for (NetworkInfo.Lan lan : NetworkInfo.lans()) if (lan.contains(a)) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    public static Result check(String host, int port) {
        return check(host, port, 3000);
    }

    public static Result check(String host, int port, int timeoutMs) {
        if (host == null || host.isBlank()) return new Result(State.OFFLINE, "", port, "Server not reachable");
        ChatClient c = null;
        try {
            c = new ChatClient(host, port, timeoutMs);
            c.request("PING");
            return new Result(State.ONLINE, host, port, "Server online");
        } catch (Exception e) {
            if (c != null && c.deniedStatus() != null)
                return new Result(c.deniedStatus().equals("BLOCKED") ? State.BLOCKED : State.PENDING, host, port, c.deniedMessage());
            return new Result(State.OFFLINE, host, port, "Server not reachable");
        } finally {
            if (c != null) c.close();
        }
    }
}
