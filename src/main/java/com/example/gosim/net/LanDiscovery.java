package com.example.gosim.net;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 局域网房间发现：UDP 广播房间号，房主应答自己的 TCP 端口。
 * <p>有了它，客人只需要报出六位房间号即可，不必抄 IP。广播不可用（防火墙、跨网段）时
 * 仍然可以直接输入 {@code IP:端口} 连接。</p>
 */
public final class LanDiscovery {

    public static final int UDP_PORT = Integer.getInteger("gosim.discoveryPort", 47654);
    private static final String MAGIC = "GOSIM1";

    private LanDiscovery() {
    }

    /** 房主侧的应答器；同一台机器只允许一个（UDP 端口唯一），绑定失败即静默放弃发现功能。 */
    public static final class Advertiser implements AutoCloseable {

        private final Supplier<RoomInfo> info;
        private final DatagramSocket socket;
        private final Thread thread;
        private volatile boolean running = true;

        public Advertiser(Supplier<RoomInfo> info) {
            this.info = info;
            DatagramSocket s = null;
            try {
                s = new DatagramSocket(null);
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(UDP_PORT));
                s.setSoTimeout(500);
            } catch (SocketException e) {
                if (s != null) {
                    s.close();
                }
                s = null;
            }
            this.socket = s;
            this.thread = s == null ? null : new Thread(this::loop, "gosim-discovery");
            if (thread != null) {
                thread.setDaemon(true);
                thread.start();
            }
        }

        public boolean active() {
            return socket != null;
        }

        private void loop() {
            byte[] buf = new byte[256];
            while (running) {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    continue;
                } catch (IOException e) {
                    break;
                }
                String text = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                String[] parts = text.split("\t");
                if (parts.length < 2 || !MAGIC.equals(parts[0]) || !"DISCOVER".equals(parts[1])) {
                    continue;
                }
                String wanted = parts.length > 2 ? RoomCode.normalize(parts[2]) : "";
                RoomInfo room = info.get();
                if (room == null) {
                    continue;
                }
                if (!wanted.isEmpty() && !"*".equals(wanted) && !wanted.equals(room.code())) {
                    continue;
                }
                String reply = replyOf(room);
                byte[] out = reply.getBytes(StandardCharsets.UTF_8);
                try {
                    socket.send(new DatagramPacket(out, out.length, packet.getAddress(), packet.getPort()));
                } catch (IOException ignored) {
                    // 单个应答失败不影响后续请求
                }
            }
        }

        private static String replyOf(RoomInfo room) {
            return String.join("\t", MAGIC, "ROOM", room.code(), room.gameKey(),
                    Integer.toString(room.port()), Integer.toString(room.players()),
                    Integer.toString(room.maxSeats()), room.locked() ? "1" : "0");
        }

        @Override
        public void close() {
            running = false;
            if (socket != null) {
                socket.close();
            }
            if (thread != null) {
                thread.interrupt();
            }
        }
    }

    /**
     * 按房间号查找；{@code code} 传空串表示「任意一个房间」。
     * 同时向广播地址与本机回环地址发请求，因此单机自测也能找到。
     */
    public static Optional<RoomInfo> lookup(String code, int timeoutMs) {
        String wanted = RoomCode.normalize(code);
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            socket.setSoTimeout(150);
            byte[] request = String.join("\t", MAGIC, "DISCOVER", wanted.isEmpty() ? "*" : wanted)
                    .getBytes(StandardCharsets.UTF_8);
            for (InetAddress target : new InetAddress[]{
                    InetAddress.getByName("255.255.255.255"),
                    InetAddress.getByName("127.0.0.1")}) {
                try {
                    socket.send(new DatagramPacket(request, request.length, target, UDP_PORT));
                } catch (IOException ignored) {
                    // 某个地址不可达时继续尝试下一个
                }
            }
            long deadline = System.currentTimeMillis() + Math.max(200, timeoutMs);
            byte[] buf = new byte[512];
            while (System.currentTimeMillis() < deadline) {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                String text = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                RoomInfo info = parseReply(text, packet.getAddress());
                if (info != null && (wanted.isEmpty() || wanted.equals(info.code()))) {
                    return Optional.of(info);
                }
            }
        } catch (IOException e) {
            return Optional.empty();
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
        return Optional.empty();
    }

    private static RoomInfo parseReply(String text, InetAddress from) {
        String[] p = text.split("\t");
        if (p.length < 8 || !MAGIC.equals(p[0]) || !"ROOM".equals(p[1])) {
            return null;
        }
        try {
            return new RoomInfo(p[2], p[3], from.getHostAddress(), Integer.parseInt(p[4]),
                    Integer.parseInt(p[5]), Integer.parseInt(p[6]), "1".equals(p[7]));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
