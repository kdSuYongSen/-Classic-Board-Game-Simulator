package com.example.gosim.net;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;

/**
 * 房间客户端（客人进程内运行）。
 * <p>连接时同步完成握手：明文交换临时公钥 → 双方各自派生出 AES-256 会话密钥 →
 * 之后的座位号、棋谱、聊天、心跳全部走加密帧。界面只需关心回调。</p>
 */
public final class RoomClient implements AutoCloseable {

    /** 客人的房间快照（握手结果）。 */
    public record Welcome(int seat, String session, String code, String gameKey, int maxSeats,
                          int spectatorSlots, String password,
                          List<String> history, List<ChatEntry> chat) {

        /** 座位号在玩家座位之后，说明这局只能看。 */
        public boolean spectator() {
            return seat >= maxSeats;
        }
    }

    public interface Listener {
        void onMove(int seat, String payload);

        void onPasswordChanged(String password);

        void onSeats(int connected, int maxSeats, String names);

        /** 带观战人数的版本：默认只把玩家数转给老回调。 */
        default void onSeatsDetail(int players, int maxPlayers, int spectators,
                                   int maxSpectators, String names) {
            onSeats(players, maxPlayers, names);
        }

        void onClosed(String reason);

        /** 收到一条聊天（房主或自己发的都会回来，界面只在这里追加）。 */
        default void onChat(int seat, String session, String name, String text) {
        }

        /** 收到房主广播的权威状态快照。 */
        default void onState(String snapshot) {
        }
    }

    private final Socket socket;
    private final BufferedReader in;
    private final BufferedWriter out;
    private final SecureChannel channel;
    private final Welcome welcome;
    private final Thread reader;
    private final Thread pinger;
    private volatile Listener listener;
    private volatile boolean running = true;

    private RoomClient(Socket socket, BufferedReader in, BufferedWriter out,
                       SecureChannel channel, Welcome welcome) {
        this.socket = socket;
        this.in = in;
        this.out = out;
        this.channel = channel;
        this.welcome = welcome;
        this.reader = new Thread(this::readLoop, "gosim-client");
        this.reader.setDaemon(true);
        this.pinger = new Thread(this::pingLoop, "gosim-ping");
        this.pinger.setDaemon(true);
    }

    /**
     * 连接到房主并完成握手。失败抛 {@link RoomException}，界面按 reason 显示提示。
     */
    public static RoomClient connect(String host, int port, String password, String nickname,
                                     int timeoutMs) throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), Math.max(500, timeoutMs));
            socket.setSoTimeout(Math.max(1000, timeoutMs));
            socket.setTcpNoDelay(true);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            // ---- 明文阶段：只交换临时公钥与随机数 ----
            KeyPair clientPair = Crypto.keyPair();
            String clientKeyText = Crypto.encodeKey(clientPair.getPublic());
            String clientNonceText = Crypto.encode(Crypto.nonce());
            writePlain(out, NetMessage.of("HELLO", RoomServer.PROTOCOL,
                    password == null ? "" : password,
                    nickname == null || nickname.isBlank() ? "Guest" : nickname,
                    clientKeyText, clientNonceText));

            SecureChannel channel = null;
            int seat = -1;
            String session = "";
            String code = "";
            String gameKey = "";
            int maxSeats = 2;
            int spectatorSlots = 0;
            String roomPassword = "";
            List<String> history = new ArrayList<>();
            List<ChatEntry> chat = new ArrayList<>();
            boolean synced = false;

            while (!synced) {
                String line = in.readLine();
                if (line == null) {
                    throw new RoomException(RoomException.Reason.CLOSED, "connection closed");
                }
                // WELCOME 之前是明文，之后必须能解密——解不开说明链路被改过
                String plain = line;
                if (channel != null) {
                    try {
                        plain = channel.open(line);
                    } catch (IllegalArgumentException tampered) {
                        throw new RoomException(RoomException.Reason.REJECTED, "bad encrypted frame");
                    }
                }
                NetMessage msg = NetMessage.decode(plain);
                if (msg == null) {
                    continue;
                }
                switch (msg.type()) {
                    case "WELCOME" -> {
                        PublicKey serverKey = Crypto.decodeKey(msg.arg(0));
                        String serverNonceText = msg.arg(1);
                        byte[] transcript = (clientKeyText + "|" + msg.arg(0) + "|"
                                + clientNonceText + "|" + serverNonceText)
                                .getBytes(StandardCharsets.UTF_8);
                        channel = new SecureChannel(Crypto.derive(clientPair.getPrivate(), serverKey,
                                password == null ? "" : password, transcript));
                    }
                    case "SESSION" -> {
                        seat = msg.intArg(0, -1);
                        session = msg.arg(1);
                        code = msg.arg(2);
                        gameKey = msg.arg(3);
                        maxSeats = msg.intArg(4, 2);
                        roomPassword = msg.arg(5);
                        spectatorSlots = msg.intArg(6, 0);
                    }
                    case "MOVE" -> history.add(msg.arg(1));
                    case "CHAT" -> chat.add(new ChatEntry(msg.arg(0), msg.intArg(1, 0),
                            msg.arg(2), msg.arg(3)));
                    case "SYNCEND" -> synced = true;
                    case "REJECT" -> throw reject(msg.arg(0));
                    default -> {
                        // 握手阶段其它消息忽略
                    }
                }
            }
            if (seat < 0 || channel == null) {
                throw new RoomException(RoomException.Reason.REJECTED, "no seat assigned");
            }
            socket.setSoTimeout(60_000);
            return new RoomClient(socket, in, out, channel,
                    new Welcome(seat, session, code, gameKey, maxSeats, spectatorSlots,
                            roomPassword, List.copyOf(history), List.copyOf(chat)));
        } catch (RoomException e) {
            closeQuietly(socket);
            throw e;
        } catch (SocketTimeoutException e) {
            closeQuietly(socket);
            throw new RoomException(RoomException.Reason.TIMEOUT, "connect timeout", e);
        } catch (IOException e) {
            closeQuietly(socket);
            throw new RoomException(RoomException.Reason.IO, e.getMessage(), e);
        } catch (RuntimeException e) {
            // 加密不可用之类的环境问题会以 IllegalStateException 冒上来。
            // 不接住的话这条连接线程会带着堆栈直接死掉，玩家只看到「一直在连」。
            closeQuietly(socket);
            throw new RoomException(RoomException.Reason.REJECTED, e.getMessage(), e);
        }
    }

    private static RoomException reject(String code) {
        return switch (code) {
            case "BAD_PASSWORD" -> new RoomException(RoomException.Reason.BAD_PASSWORD, code);
            case "FULL" -> new RoomException(RoomException.Reason.FULL, code);
            case "PROTOCOL" -> new RoomException(RoomException.Reason.REJECTED, code);
            default -> new RoomException(RoomException.Reason.REJECTED, code);
        };
    }

    public Welcome welcome() {
        return welcome;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** 握手完成后启动后台读取与心跳。 */
    public void start() {
        reader.start();
        pinger.start();
    }

    public void sendMove(String payload) {
        send(NetMessage.of("MOVE", payload));
    }

    /** 上行一个动作意图给房主裁决。 */
    public void sendAction(String action) {
        if (action != null && !action.isBlank()) {
            send(NetMessage.of("ACT", action));
        }
    }

    /** 上行一条聊天；空内容不发。 */
    public void sendChat(String text) {
        String clean = ChatText.sanitize(text);
        if (!clean.isEmpty()) {
            send(NetMessage.of("CHAT", clean));
        }
    }

    private void readLoop() {
        String reason = "CLOSED";
        try {
            while (running) {
                String line = in.readLine();
                if (line == null) {
                    break;
                }
                String plain;
                try {
                    plain = channel.open(line);
                } catch (IllegalArgumentException tampered) {
                    reason = "TAMPERED";
                    break;
                }
                NetMessage msg = NetMessage.decode(plain);
                if (msg == null) {
                    continue;
                }
                switch (msg.type()) {
                    case "MOVE" -> {
                        Listener l = listener;
                        if (l != null) {
                            try {
                                l.onMove(msg.intArg(0, 0), msg.arg(1));
                            } catch (RuntimeException badMove) {
                                // 一手动作把本地引擎搞崩，不该让整条连接陪葬
                            }
                        }
                    }
                    case "CHAT" -> {
                        Listener l = listener;
                        if (l != null) {
                            l.onChat(msg.intArg(1, 0), msg.arg(0), msg.arg(2), msg.arg(3));
                        }
                    }
                    case "STATE" -> {
                        Listener l = listener;
                        if (l != null) {
                            try {
                                l.onState(msg.arg(0));
                            } catch (RuntimeException badState) {
                                // 快照解析失败（版本不一致/字段缺失）：丢弃这一份，等下一份
                            }
                        }
                    }
                    case "KEY" -> {
                        Listener l = listener;
                        if (l != null) {
                            l.onPasswordChanged(msg.arg(0));
                        }
                    }
                    case "SEATS" -> {
                        Listener l = listener;
                        if (l != null) {
                            l.onSeatsDetail(msg.intArg(0, 0), msg.intArg(1, 0),
                                    msg.intArg(3, 0), msg.intArg(4, 0), msg.arg(2));
                        }
                    }
                    case "BYE" -> {
                        reason = msg.arg(0);
                        running = false;
                    }
                    case "REJECT" -> {
                        reason = msg.arg(0);
                        running = false;
                    }
                    default -> {
                        // PONG 之类无需处理
                    }
                }
            }
        } catch (IOException e) {
            reason = "IO";
        } finally {
            running = false;
            Listener l = listener;
            if (l != null) {
                l.onClosed(reason);
            }
        }
    }

    private void pingLoop() {
        while (running) {
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                return;
            }
            if (!running) {
                return;
            }
            send(NetMessage.of("PING"));
        }
    }

    /** 加密发送：握手完成后所有上行消息都走这里。 */
    private void send(NetMessage message) {
        try {
            String frame = channel.seal(message.encode());
            synchronized (out) {
                out.write(frame);
                out.write('\n');
                out.flush();
            }
        } catch (IOException ignored) {
            // 连接已断，读取线程会感知并回调
        }
    }

    /** 握手前唯一的明文发送：HELLO。 */
    private static void writePlain(BufferedWriter out, NetMessage message) throws IOException {
        synchronized (out) {
            out.write(message.encode());
            out.write('\n');
            out.flush();
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // 无需处理
        }
    }

    @Override
    public void close() {
        running = false;
        try {
            send(NetMessage.of("BYE", "CLIENT_LEFT"));
        } catch (RuntimeException ignored) {
            // 加密通道已不可用
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // 已关闭
        }
        reader.interrupt();
        pinger.interrupt();
    }
}
