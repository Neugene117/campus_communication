package campus.server;

import campus.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * A small DNS server (UDP 53) on the server computer. It answers the Campus Connect names (for example ines.ne and
 * eugene.ne) with this computer's address on the asking computer's network, so the names keep working when the
 * server's IP address changes. Every other name is passed on to the DNS servers this computer uses itself, so
 * client computers that use this server for DNS can still reach other sites.
 * Client computers use it when the router hands out this computer's address as DNS server (DHCP), or when their
 * DNS server is set to it by hand.
 */
final class DnsResponder {
    private static final int TYPE_A = 1, TYPE_ANY = 255, MAX_PACKET = 4096;
    private final Set<String> names;
    private final int port;
    private final List<String> configuredUpstream;
    private final ExecutorService forwarders = new ThreadPoolExecutor(2, 16, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(256),
            LanScanner.daemon("dns-forward"), new ThreadPoolExecutor.DiscardPolicy());
    private volatile List<InetAddress> upstream = List.of();
    private volatile DatagramSocket socket;

    DnsResponder(Collection<String> names, int port, List<String> configuredUpstream) {
        Set<String> n = new LinkedHashSet<>();
        for (String name : names) if (name != null && !name.isBlank()) n.add(trim(name));
        this.names = Set.copyOf(n);
        this.port = port;
        this.configuredUpstream = List.copyOf(configuredUpstream);
    }

    private static String trim(String name) {
        String s = name.trim().toLowerCase(Locale.ROOT);
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    boolean start() {
        try {
            DatagramSocket s = new DatagramSocket(null);
            s.bind(new InetSocketAddress(port));
            socket = s;
        } catch (IOException e) {
            System.err.println("  Names " + String.join(", ", names) + " (DNS, UDP " + port + ") not available: " + e.getMessage()
                    + (port == 53 ? " (Windows Internet Connection Sharing or a mobile hotspot may be using port 53)" : ""));
            return false;
        }
        Thread refresh = new Thread(() -> {
            while (!socket.isClosed()) {
                upstream = findUpstream();
                try {
                    Thread.sleep(300_000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "dns-upstream");
        refresh.setDaemon(true);
        refresh.start();
        Thread t = new Thread(this::run, "dns-server");
        t.setDaemon(true);
        t.start();
        return true;
    }

    private void run() {
        byte[] buffer = new byte[MAX_PACKET];
        while (!socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                byte[] query = Arrays.copyOf(packet.getData(), packet.getLength());
                InetAddress from = packet.getAddress();
                int fromPort = packet.getPort();
                byte[] reply = answer(query, from);
                if (reply == null) forwarders.execute(() -> forward(query, from, fromPort));
                else if (reply.length > 0) send(reply, from, fromPort);
            } catch (Exception e) {
                if (socket.isClosed()) return;
            }
        }
    }

    private void send(byte[] reply, InetAddress to, int toPort) {
        try {
            socket.send(new DatagramPacket(reply, reply.length, to, toPort));
        } catch (IOException ignored) {
        }
    }

    /** The reply for one of our names, an empty array for a packet to ignore, or null to forward the query. */
    private byte[] answer(byte[] query, InetAddress asker) throws IOException {
        if (query.length < 17) return new byte[0];
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(query));
        int id = in.readUnsignedShort(), flags = in.readUnsignedShort(), questions = in.readUnsignedShort();
        if ((flags & 0x8000) != 0) return new byte[0];
        if (questions != 1 || ((flags >> 11) & 15) != 0) return null;
        in.skipBytes(6);
        List<String> labels = new ArrayList<>();
        int read = 12;
        for (int len; (len = in.readUnsignedByte()) != 0; ) {
            read++;
            if (len > 63) return null;
            labels.add(new String(in.readNBytes(len), StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT));
            read += len;
        }
        read++;
        int type = in.readUnsignedShort(), qclass = in.readUnsignedShort();
        read += 4;
        if (!names.contains(String.join(".", labels))) return null;
        Inet4Address address = NameResponder.addressFor(asker);
        boolean withAddress = address != null && (qclass == 1 || qclass == 255) && (type == TYPE_A || type == TYPE_ANY);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(id);
        // Response, authoritative, recursion desired copied, recursion available; NOERROR (an empty answer for AAAA).
        out.writeShort(0x8000 | 0x0400 | (flags & 0x0100) | 0x0080);
        out.writeShort(1);
        out.writeShort(withAddress ? 1 : 0);
        out.writeShort(0);
        out.writeShort(0);
        out.write(query, 12, read - 12);
        if (withAddress) {
            out.writeShort(0xc00c);
            out.writeShort(TYPE_A);
            out.writeShort(1);
            out.writeInt(60);
            out.writeShort(4);
            out.write(address.getAddress());
        }
        return bytes.toByteArray();
    }

    private void forward(byte[] query, InetAddress from, int fromPort) {
        List<InetAddress> servers = upstream;
        if (!servers.isEmpty()) {
            try (DatagramSocket s = new DatagramSocket()) {
                s.setSoTimeout(1500);
                byte[] buffer = new byte[MAX_PACKET];
                for (InetAddress server : servers) {
                    try {
                        s.send(new DatagramPacket(query, query.length, server, 53));
                        DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
                        s.receive(reply);
                        if (reply.getLength() >= 2 && buffer[0] == query[0] && buffer[1] == query[1]) {
                            send(Arrays.copyOf(buffer, reply.getLength()), from, fromPort);
                            return;
                        }
                    } catch (IOException ignored) {
                    }
                }
            } catch (IOException ignored) {
            }
        }
        // No other DNS server (an offline campus network): say so at once instead of letting the client wait.
        if (query.length >= 12) {
            byte[] fail = Arrays.copyOf(query, query.length);
            fail[2] = (byte) (0x80 | (query[2] & 0x01));
            fail[3] = (byte) (0x80 | 2);
            send(fail, from, fromPort);
        }
    }

    private List<InetAddress> findUpstream() {
        List<String> found = new ArrayList<>(configuredUpstream);
        if (found.isEmpty()) found.addAll(systemDnsServers());
        List<InetAddress> out = new ArrayList<>();
        for (String ip : found) {
            try {
                if (!NetworkInfo.isIPv4(ip)) continue;
                InetAddress a = InetAddress.getByName(ip);
                if (a.isLoopbackAddress() || a.isAnyLocalAddress() || NetworkInfo.isThisComputer(a) || out.contains(a)) continue;
                out.add(a);
            } catch (UnknownHostException ignored) {
            }
        }
        return List.copyOf(out);
    }

    private static List<String> systemDnsServers() {
        List<String> out = new ArrayList<>();
        try {
            ProcessBuilder pb = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
                    ? new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    "Get-DnsClientServerAddress -AddressFamily IPv4 | ForEach-Object { $_.ServerAddresses }")
                    : new ProcessBuilder("sh", "-c", "grep '^nameserver' /etc/resolv.conf | awk '{print $2}'");
            Process p = pb.redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) if (NetworkInfo.isIPv4(line.trim())) out.add(line.trim());
            }
            p.waitFor(15, TimeUnit.SECONDS);
            p.destroy();
        } catch (Exception ignored) {
        }
        return out;
    }
}
