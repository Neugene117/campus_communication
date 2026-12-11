package campus.net;

import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Discovery {
    public static final String ASK = "CAMPUS_CONNECT_DISCOVER", ANSWER = "CAMPUS_CONNECT_SERVER";
    public static final int DEFAULT_PORT = 5051;

    private Discovery() {
    }

    /** {@code names}: the server's web names, sign-in name first, e.g. [ines.ne, eugene.ne]; empty from older servers. */
    public record Server(String host, int port, String name, String status, List<String> names) {
    }

    public static Server find(String knownHost, int discoveryPort, int timeoutMs) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            socket.setSoTimeout(200);
            byte[] question = (ASK + "|" + NetworkInfo.hostName() + "|2|" + DeviceId.get()).getBytes(StandardCharsets.UTF_8);
            Set<InetAddress> targets = new LinkedHashSet<>();
            if (knownHost != null && !knownHost.isBlank()) {
                try {
                    targets.add(InetAddress.getByName(knownHost));
                } catch (UnknownHostException ignored) {
                }
            }
            targets.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInfo.Lan lan : NetworkInfo.lans()) if (lan.broadcast() != null) targets.add(lan.broadcast());
            for (InetAddress target : targets) {
                try {
                    socket.send(new DatagramPacket(question, question.length, target, discoveryPort));
                } catch (IOException ignored) {
                }
            }
            return answer(socket, timeoutMs);
        } catch (IOException ignored) {
        }
        return null;
    }

    public static Server sweep(int discoveryPort, int timeoutMs) {
        List<NetworkInfo.Lan> lans = new ArrayList<>(), virtual = new ArrayList<>();
        for (NetworkInfo.Lan lan : NetworkInfo.lans()) (lan.virtual() ? virtual : lans).add(lan);
        lans.addAll(virtual);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(200);
            byte[] question = (ASK + "|" + NetworkInfo.hostName() + "|2|" + DeviceId.get()).getBytes(StandardCharsets.UTF_8);
            int sent = 0;
            for (NetworkInfo.Lan lan : lans) {
                int prefix = Math.max(lan.prefix(), 20);
                if (prefix >= 31) continue;
                int mask = -1 << (32 - prefix), self = NetworkInfo.toInt(lan.address());
                int first = (self & mask) + 1, last = (self | ~mask) - 1;
                for (int a = first; a <= last && sent < 8192; a++) {
                    try {
                        socket.send(new DatagramPacket(question, question.length, NetworkInfo.fromInt(a), discoveryPort));
                    } catch (IOException ignored) {
                    }
                    if (++sent % 128 == 0) {
                        Server s = answer(socket, 15);
                        if (s != null) return s;
                    }
                }
            }
            return sent == 0 ? null : answer(socket, timeoutMs);
        } catch (IOException ignored) {
        }
        return null;
    }

    private static Server answer(DatagramSocket socket, int timeoutMs) throws IOException {
        long end = System.currentTimeMillis() + timeoutMs;
        byte[] buffer = new byte[512];
        socket.setSoTimeout(Math.max(1, Math.min(200, timeoutMs)));
        while (System.currentTimeMillis() < end) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(packet);
            } catch (SocketTimeoutException e) {
                continue;
            }
            String[] parts = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).split("\\|");
            if (parts.length >= 4 && parts[0].equals(ANSWER)) {
                try {
                    int port = Integer.parseInt(parts[1]);
                    if (port > 0 && port < 65536) {
                        List<String> names = parts.length > 4 ? HostNames.clean(Arrays.asList(parts[4].split(","))) : List.of();
                        return new Server(packet.getAddress().getHostAddress(), port, parts[2], parts[3], names);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }
}
