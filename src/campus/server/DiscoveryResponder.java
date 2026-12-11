package campus.server;

import campus.net.Discovery;
import campus.net.NetworkInfo;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class DiscoveryResponder {
    private final int discoveryPort, tcpPort;
    private final DeviceRegistry devices;
    /** The web names (sign-in name first), sent with every answer so client computers can set them up. */
    volatile String names = "";

    DiscoveryResponder(int discoveryPort, int tcpPort, DeviceRegistry devices) {
        this.discoveryPort = discoveryPort;
        this.tcpPort = tcpPort;
        this.devices = devices;
    }

    void start() throws SocketException {
        DatagramSocket socket = new DatagramSocket(null);
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(discoveryPort));
        Thread t = new Thread(() -> run(socket), "lan-discovery");
        t.setDaemon(true);
        t.start();
    }

    private void run(DatagramSocket socket) {
        byte[] buffer = new byte[512];
        String serverName = NetworkInfo.hostName();
        while (!socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String[] parts = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).split("\\|");
                if (parts.length < 1 || !parts[0].equals(Discovery.ASK)) continue;
                InetAddress from = packet.getAddress();
                DeviceRegistry.Peer peer = new DeviceRegistry.Peer(from, parts.length > 3 ? parts[3] : null, parts.length > 1 ? parts[1] : "");
                devices.noteApp(peer);
                String status = devices.status(peer);
                if (status.equals(DeviceRegistry.UNKNOWN)) status = DeviceRegistry.PENDING;
                byte[] answer = (Discovery.ANSWER + "|" + tcpPort + "|" + serverName + "|" + status + "|" + names).getBytes(StandardCharsets.UTF_8);
                socket.send(new DatagramPacket(answer, answer.length, from, packet.getPort()));
            } catch (IOException e) {
                if (!socket.isClosed()) System.err.println("Discovery: " + e.getMessage());
            }
        }
    }
}
