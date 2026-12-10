package campus.server;

import campus.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class NameResponder {
    private static final int LLMNR_PORT = 5355, MDNS_PORT = 5353;
    private static final String LLMNR_GROUP = "224.0.0.252", MDNS_GROUP = "224.0.0.251";
    private final Set<String> names;
    private final String name;
    private volatile boolean llmnr, mdns;

    /** Answers every given name, for example "campus", "ines.ne" and "eugene.ne" (and name.local over mDNS). */
    NameResponder(Collection<String> names) {
        Set<String> n = new LinkedHashSet<>();
        for (String s : names) if (s != null && !s.isBlank()) n.add(s.trim().toLowerCase(Locale.ROOT));
        this.names = Set.copyOf(n);
        this.name = String.join(", ", n);
    }

    boolean start() {
        llmnr = listen(LLMNR_PORT, LLMNR_GROUP, false);
        mdns = listen(MDNS_PORT, MDNS_GROUP, true);
        return llmnr || mdns;
    }

    private boolean listen(int port, String group, boolean multicastDns) {
        try {
            MulticastSocket socket = new MulticastSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(port));
            socket.setTimeToLive(255);
            InetSocketAddress g = new InetSocketAddress(InetAddress.getByName(group), port);
            Set<String> joined = new HashSet<>();
            join(socket, g, joined);
            Thread t = new Thread(() -> {
                byte[] buffer = new byte[1500];
                long lastJoin = System.currentTimeMillis();
                while (!socket.isClosed()) {
                    try {
                        if (System.currentTimeMillis() - lastJoin > 15_000) {
                            join(socket, g, joined);
                            lastJoin = System.currentTimeMillis();
                        }
                        socket.setSoTimeout(5000);
                        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                        try {
                            socket.receive(packet);
                        } catch (SocketTimeoutException e) {
                            continue;
                        }
                        answer(socket, packet, multicastDns);
                    } catch (Exception e) {
                    }
                }
            }, multicastDns ? "mdns-name" : "llmnr-name");
            t.setDaemon(true);
            t.start();
            return true;
        } catch (IOException e) {
            System.err.println("  Name \"" + name + "\" (UDP " + port + ") not available: " + e.getMessage());
            return false;
        }
    }

    private static void join(MulticastSocket socket, InetSocketAddress group, Set<String> joined) {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                try {
                    if (!ni.isUp() || ni.isLoopback() || !ni.supportsMulticast() || ni.inetAddresses().noneMatch(a -> a instanceof Inet4Address)) {
                        joined.remove(ni.getName());
                        continue;
                    }
                    if (joined.add(ni.getName())) socket.joinGroup(group, ni);
                } catch (IOException e) {
                }
            }
        } catch (SocketException ignored) {
        }
    }

    private void answer(MulticastSocket socket, DatagramPacket packet, boolean multicastDns) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(packet.getData(), 0, packet.getLength()));
        int id = in.readUnsignedShort(), flags = in.readUnsignedShort(), questions = in.readUnsignedShort();
        in.readUnsignedShort();
        in.readUnsignedShort();
        in.readUnsignedShort();
        if ((flags & 0x8000) != 0 || questions < 1) return;
        ByteArrayOutputStream rawName = new ByteArrayOutputStream();
        List<String> labels = new ArrayList<>();
        for (int len; (len = in.readUnsignedByte()) != 0; ) {
            if (len > 63) return;
            byte[] label = in.readNBytes(len);
            labels.add(new String(label, StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT));
            rawName.write(len);
            rawName.write(label);
        }
        rawName.write(0);
        int type = in.readUnsignedShort(), qclass = in.readUnsignedShort() & 0x7fff;
        if (qclass != 1) return;
        String asked = String.join(".", labels);
        boolean ours = multicastDns ? asked.endsWith(".local") && names.contains(asked.substring(0, asked.length() - 6)) : names.contains(asked);
        if (!ours) return;
        boolean wantsAddress = type == 1 || type == 255;
        if (!wantsAddress && (multicastDns || type != 28)) return;
        Inet4Address address = addressFor(packet.getAddress());
        if (address == null) return;

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        boolean legacy = multicastDns && packet.getPort() != MDNS_PORT;
        boolean withQuestion = !multicastDns || legacy;
        out.writeShort(multicastDns && !legacy ? 0 : id);
        out.writeShort(multicastDns ? 0x8400 : 0x8000);
        out.writeShort(withQuestion ? 1 : 0);
        out.writeShort(wantsAddress ? 1 : 0);
        out.writeShort(0);
        out.writeShort(0);
        if (withQuestion) {
            out.write(rawName.toByteArray());
            out.writeShort(type);
            out.writeShort(1);
        }
        if (wantsAddress) {
            if (withQuestion) out.writeShort(0xc00c);
            else out.write(rawName.toByteArray());
            out.writeShort(1);
            out.writeShort(multicastDns && !legacy ? 0x8001 : 1);
            out.writeInt(multicastDns ? 60 : 30);
            out.writeShort(4);
            out.write(address.getAddress());
        }
        byte[] reply = bytes.toByteArray();
        if (multicastDns && !legacy) {
            socket.send(new DatagramPacket(reply, reply.length, InetAddress.getByName(MDNS_GROUP), MDNS_PORT));
        }
        socket.send(new DatagramPacket(reply, reply.length, packet.getAddress(), packet.getPort()));
    }

    static Inet4Address addressFor(InetAddress asker) {
        Inet4Address fallback = null;
        for (NetworkInfo.Lan lan : NetworkInfo.lans()) {
            if (lan.contains(asker)) return lan.address();
            if (fallback == null && !lan.virtual()) fallback = lan.address();
        }
        return fallback;
    }

    boolean active() {
        return llmnr || mdns;
    }
}
