package com.example.gosim.net;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 房间服务端（房主进程内运行）。
 * <p>房主自己占 0 号座位，直接操作本机棋盘，不走网络；客人通过 TCP 接入，
 * 服务端负责：密码校验、座位分配、把每一手棋转发给其他人、给中途加入的人补发历史棋谱。</p>
 * <p>所有回调都在网络线程上触发，界面层需自行切回事件线程（{@link MultiplayerSession} 已处理）。</p>
 */
public final class RoomServer implements AutoCloseable {

    /**
     * 协议版本；两端不一致时直接拒绝，避免字段对不上出现莫名其妙的错误。
     * <p>2：握手改为 X25519 协商 + 之后全部 AES-256-GCM 加密，并给每条连接分配会话 ID。</p>
     */
    public static final String PROTOCOL = "2";

    /** 房主侧回调。 */
    public interface Listener {
        void onPeerJoined(int seat, String name);

        void onPeerLeft(int seat, String name);

        void onMove(int seat, String payload);

        void onPasswordChanged(String password);

        /** 收到一条聊天；房主自己发的也会回调一次，界面只走这一条路径追加。 */
        default void onChat(int seat, String session, String name, String text) {
        }

        /** 客人发来一个动作意图（房主侧回调）；房主裁决后再广播状态。 */
        default void onAction(int seat, String action) {
        }
    }

    private final String gameKey;
    private final String roomCode;
    private final String hostName;
    /** 房主这条连接的会话 ID：聊天记录靠它区分「谁说的」，不再依赖座位。 */
    private final String hostSession = Crypto.encode(Crypto.random(9));
    /** 玩家座位上限（房主占 0 号）。 */
    private final int maxSeats;
    /** 观战位数量：座位号从 maxSeats 开始，最多 6 个。 */
    private final int spectatorSlots;
    private final List<String> history = new ArrayList<>();
    /** 最近若干条聊天：新客人进来时补发，能接上前面的对话。 */
    private final List<ChatEntry> chatHistory = new ArrayList<>();
    /** 聊天缓存上限：够接上前面的对话，又不至于无限增长。 */
    public static final int CHAT_HISTORY_LIMIT = 50;
    private final List<Peer> peers = new CopyOnWriteArrayList<>();

    private volatile String password;
    private volatile Listener listener;
    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private LanDiscovery.Advertiser advertiser;

    public RoomServer(String gameKey, int maxSeats, String password, String hostName, List<String> initialMoves) {
        this(gameKey, maxSeats, 0, password, hostName, initialMoves);
    }

    /**
     * @param maxSeats       玩家座位上限（房主 + 客人）
     * @param spectatorSlots 观战位数量（0~6），观战座位号紧跟在玩家座位之后
     */
    public RoomServer(String gameKey, int maxSeats, int spectatorSlots, String password,
                      String hostName, List<String> initialMoves) {
        this.gameKey = gameKey;
        this.maxSeats = Math.max(2, Math.min(12, maxSeats));
        this.spectatorSlots = Math.max(0, Math.min(MultiplayerSession.MAX_SPECTATORS, spectatorSlots));
        this.password = password == null ? "" : password;
        this.hostName = hostName == null || hostName.isBlank() ? "Host" : hostName;
        this.roomCode = RoomCode.generate();
        if (initialMoves != null) {
            history.addAll(initialMoves);
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** 绑定端口并开始接受连接；优先固定端口，被占用时退回随机端口。 */
    public void start() throws IOException {
        ServerSocket socket = null;
        int preferred = Integer.getInteger("gosim.roomPort", 47655);
        try {
            socket = new ServerSocket();
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(preferred));
        } catch (IOException busy) {
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // 关闭失败无需处理，下面会重新开一个
                }
            }
            socket = new ServerSocket();
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(0));
        }
        this.serverSocket = socket;
        this.running = true;
        this.advertiser = new LanDiscovery.Advertiser(this::roomInfo);

        acceptThread = new Thread(this::acceptLoop, "gosim-room-" + roomCode);
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public String roomCode() {
        return roomCode;
    }

    public String gameKey() {
        return gameKey;
    }

    public int port() {
        return serverSocket == null ? -1 : serverSocket.getLocalPort();
    }

    public int maxSeats() {
        return maxSeats;
    }

    public String password() {
        return password;
    }

    public int playerCount() {
        int players = 1;
        for (Peer peer : peers) {
            if (!peer.spectator) {
                players++;
            }
        }
        return players;
    }

    /** 当前观战人数。 */
    public int spectatorCount() {
        int spectators = 0;
        for (Peer peer : peers) {
            if (peer.spectator) {
                spectators++;
            }
        }
        return spectators;
    }

    public int maxPlayers() {
        return maxSeats;
    }

    public int maxSpectators() {
        return spectatorSlots;
    }

    /** 当前在座的玩家座位号（房主 0 号总在）。 */
    public List<Integer> playerSeats() {
        List<Integer> seats = new ArrayList<>();
        seats.add(0);
        for (Peer peer : peers) {
            if (!peer.spectator) {
                seats.add(peer.seat);
            }
        }
        return seats;
    }

    /** 当前在座的观战座位号。 */
    public List<Integer> spectatorSeats() {
        List<Integer> seats = new ArrayList<>();
        for (Peer peer : peers) {
            if (peer.spectator) {
                seats.add(peer.seat);
            }
        }
        return seats;
    }

    /** 给指定座位单独发一条消息（多桌麻将按桌、按座位推快照时用）。 */
    public void sendTo(int seat, NetMessage message) {
        for (Peer peer : peers) {
            if (peer.seat == seat) {
                send(peer, message);
                return;
            }
        }
    }

    public boolean discoveryActive() {
        return advertiser != null && advertiser.active();
    }

    /** 房主这条连接的会话 ID。 */
    public String hostSession() {
        return hostSession;
    }

    public RoomInfo roomInfo() {
        return new RoomInfo(roomCode, gameKey, "127.0.0.1", port(), playerCount(), maxSeats,
                password != null && !password.isEmpty());
    }

    /** 房主自己走的一手：记入历史并广播。 */
    public void recordMove(String payload) {
        if (payload == null || payload.isBlank()) {
            return;
        }
        synchronized (history) {
            history.add(payload);
        }
        broadcast(NetMessage.of("MOVE", "0", payload), -1);
    }

    /**
     * 房主发一条聊天：广播给所有客人，再回调本机界面。
     * <p>不做「本地先加、再转发」：房主与客人统一由回调追加，消息顺序才和网络一致。</p>
     */
    public void recordChat(String text) {
        String clean = ChatText.sanitize(text);
        if (clean.isEmpty()) {
            return;
        }
        rememberChat(hostSession, 0, hostName, clean);
        broadcast(NetMessage.of("CHAT", hostSession, "0", hostName, clean), -1);
        Listener l = listener;
        if (l != null) {
            l.onChat(0, hostSession, hostName, clean);
        }
    }

    /** 记入缓存并裁掉过老的，内存只保留最近一段。 */
    private void rememberChat(String session, int seat, String name, String text) {
        synchronized (chatHistory) {
            chatHistory.add(new ChatEntry(session, seat, name, text));
            while (chatHistory.size() > CHAT_HISTORY_LIMIT) {
                chatHistory.remove(0);
            }
        }
    }

    /** 当前聊天缓存快照。 */
    public List<ChatEntry> chatHistory() {
        synchronized (chatHistory) {
            return List.copyOf(chatHistory);
        }
    }

    /** 广播一份权威状态快照给所有客人（房主是唯一权威）。 */
    public void broadcastState(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        broadcast(NetMessage.of("STATE", snapshot), -1);
    }

    /** 修改房间密码并通知所有客人。 */
    public void setPassword(String next) {
        this.password = next == null ? "" : next;
        broadcast(NetMessage.of("KEY", this.password), -1);
        Listener l = listener;
        if (l != null) {
            l.onPasswordChanged(this.password);
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Thread t = new Thread(() -> handshake(socket), "gosim-peer");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                // 监听套接字被关闭（房主离开）时正常退出；其它异常也停止接受新连接
                break;
            }
        }
    }

    private void handshake(Socket socket) {
        Peer peer = null;
        try {
            socket.setSoTimeout(10_000);
            socket.setTcpNoDelay(true);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            NetMessage hello = NetMessage.decode(readLine(in));
            if (hello == null || !"HELLO".equals(hello.type())) {
                reject(out, "BAD_REQUEST");
                return;
            }
            if (!PROTOCOL.equals(hello.arg(0))) {
                reject(out, "PROTOCOL");
                return;
            }
            if (!password.equals(hello.arg(1))) {
                reject(out, "BAD_PASSWORD");
                return;
            }
            int assignedSeat = freeSeat();
            if (assignedSeat < 0) {
                reject(out, "FULL");
                return;
            }

            // ---- 密钥协商：WELCOME 之前是明文，之后这一行开始全部加密 ----
            KeyPair serverPair = Crypto.keyPair();
            PublicKey clientKey;
            byte[] clientNonce;
            try {
                clientKey = Crypto.decodeKey(hello.arg(3));
                clientNonce = Crypto.decode(hello.arg(4));
            } catch (RuntimeException badKey) {
                reject(out, "BAD_REQUEST");
                return;
            }
            byte[] serverNonce = Crypto.nonce();
            String serverKeyText = Crypto.encodeKey(serverPair.getPublic());
            String serverNonceText = Crypto.encode(serverNonce);
            sendPlain(out, NetMessage.of("WELCOME", serverKeyText, serverNonceText));

            // 握手记录参与派生：两端公钥 + 两个随机数，顺序固定
            byte[] transcript = (hello.arg(3) + "|" + serverKeyText + "|"
                    + hello.arg(4) + "|" + serverNonceText).getBytes(StandardCharsets.UTF_8);
            SecureChannel channel = new SecureChannel(
                    Crypto.derive(serverPair.getPrivate(), clientKey, password, transcript));

            int seat;
            String name = hello.arg(2);
            synchronized (peers) {
                // 并发握手时以这里的二次分配为准，避免两人抢到同一个座位
                seat = freeSeat();
                if (seat < 0) {
                    reject(out, "FULL");
                    return;
                }
                boolean spectator = seat >= maxSeats;
                if (name == null || name.isBlank()) {
                    name = spectator ? "Viewer " + seat : "Player " + seat;
                }
                peer = new Peer(seat, name, Crypto.encode(Crypto.random(9)), socket, in, out,
                        channel, spectator);
                peers.add(peer);
            }

            send(peer, NetMessage.of("SESSION", Integer.toString(seat), peer.session, roomCode, gameKey,
                    Integer.toString(maxSeats), password, Integer.toString(spectatorSlots)));
            List<String> snapshot;
            synchronized (history) {
                snapshot = List.copyOf(history);
            }
            send(peer, NetMessage.of("SYNC", gameKey, Integer.toString(snapshot.size())));
            for (String move : snapshot) {
                send(peer, NetMessage.of("MOVE", "0", move));
            }
            // 聊天记录紧挨着棋盘快照补发：客户端在握手循环里收集，
            // 等界面准备好后再回放，不会和「进房清屏」抢时序
            for (ChatEntry entry : chatHistory()) {
                send(peer, NetMessage.of("CHAT", entry.session(), Integer.toString(entry.seat()),
                        entry.name(), entry.text()));
            }
            send(peer, NetMessage.of("SYNCEND"));

            socket.setSoTimeout(45_000);
            broadcast(seatsMessage(), -1);

            Listener l = listener;
            if (l != null) {
                l.onPeerJoined(seat, name);
            }
            readLoop(peer);
        } catch (IOException e) {
            // 连接异常按断开处理，下面统一收尾
        } finally {
            if (peer != null && peers.remove(peer)) {
                peer.close();
                broadcast(seatsMessage(), -1);
                Listener l = listener;
                if (l != null) {
                    l.onPeerLeft(peer.seat, peer.name);
                }
            } else if (peer == null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // 已被拒绝的连接，关闭即可
                }
            }
        }
    }

    private void readLoop(Peer peer) {
        while (running && !peer.socket.isClosed()) {
            String line;
            try {
                line = readLine(peer.in);
            } catch (SocketTimeoutException e) {
                // 长时间没有任何消息：认为对方掉线，避免僵尸座位占着房间
                return;
            } catch (IOException e) {
                return;
            }
            if (line == null) {
                return;
            }
            NetMessage msg;
            try {
                msg = NetMessage.decode(peer.channel.open(line));
            } catch (IllegalArgumentException tampered) {
                // 解不开/序号倒退：要么链路被改，要么对面版本不对，直接断开更安全
                return;
            }
            if (msg == null) {
                continue;
            }
            switch (msg.type()) {
                case "MOVE" -> {
                    // 观战只读：不接受观战者发来的走子，否则棋盘/象棋的观战位能替玩家落子
                    if (peer.spectator) {
                        continue;
                    }
                    String payload = msg.arg(0);
                    if (payload.isBlank()) {
                        continue;
                    }
                    synchronized (history) {
                        history.add(payload);
                    }
                    broadcast(NetMessage.of("MOVE", Integer.toString(peer.seat), payload), peer.seat);
                    Listener l = listener;
                    if (l != null) {
                        try {
                            l.onMove(peer.seat, payload);
                        } catch (RuntimeException badMove) {
                            // 一手动作把引擎搞崩不该踢掉整个房间
                        }
                    }
                }
                case "CHAT" -> {
                    String text = ChatText.sanitize(msg.arg(0));
                    if (text.isEmpty()) {
                        continue;
                    }
                    rememberChat(peer.session, peer.seat, peer.name, text);
                    // 连同发送者一起广播：客人那边也由回调统一追加，不会出现「自己发的少一条」
                    broadcast(NetMessage.of("CHAT", peer.session, Integer.toString(peer.seat),
                            peer.name, text), -1);
                    Listener l = listener;
                    if (l != null) {
                        l.onChat(peer.seat, peer.session, peer.name, text);
                    }
                }
                case "ACT" -> {
                    // 客人的动作意图：交给房主裁决，房主应用后再广播状态
                    String action = msg.arg(0);
                    // 观战只读：除了要一份当前状态、或麻将换桌换视角，其它意图一律不转给房主，
                    // 否则观战位伪造一条 ACT 就能替客人出牌
                    if (peer.spectator && !"sync".equals(action) && !action.startsWith("watch|")) {
                        continue;
                    }
                    if (!action.isBlank()) {
                        Listener l = listener;
                        if (l != null) {
                            try {
                                l.onAction(peer.seat, action);
                            } catch (RuntimeException badAction) {
                                // 客人发来的动作越界/格式不对：拒绝这一条，连接继续
                            }
                        }
                    }
                }
                case "KEY" -> send(peer, NetMessage.of("REJECT", "HOST_ONLY"));
                case "PING" -> send(peer, NetMessage.of("PONG"));
                case "BYE" -> {
                    return;
                }
                default -> {
                    // 未知消息忽略，保持向前兼容
                }
            }
        }
    }

    private int freeSeat() {
        for (int seat = 1; seat < maxSeats + spectatorSlots; seat++) {
            if (!seatTaken(seat)) {
                return seat;
            }
        }
        return -1;
    }

    private boolean seatTaken(int seat) {
        for (Peer p : peers) {
            if (p.seat == seat) {
                return true;
            }
        }
        return false;
    }

    private NetMessage seatsMessage() {
        String names = hostName;
        for (Peer p : peers) {
            names += "," + p.name;
        }
        return NetMessage.of("SEATS", Integer.toString(playerCount()), Integer.toString(maxSeats),
                names, Integer.toString(spectatorCount()), Integer.toString(spectatorSlots));
    }

    private void broadcast(NetMessage message, int exceptSeat) {
        for (Peer peer : peers) {
            if (peer.seat != exceptSeat) {
                send(peer, message);
            }
        }
    }

    /** 加密发送：每条连接有自己的密钥与序号。 */
    private static void send(Peer peer, NetMessage message) {
        try {
            String frame = peer.channel.seal(message.encode());
            synchronized (peer.out) {
                peer.out.write(frame);
                peer.out.write('\n');
                peer.out.flush();
            }
        } catch (IOException ignored) {
            // 写失败的连接会在读循环里被清理
        }
    }

    /** 握手完成前的明文发送（拒绝原因、密钥交换）。 */
    private static void sendPlain(BufferedWriter out, NetMessage message) {
        try {
            synchronized (out) {
                out.write(message.encode());
                out.write('\n');
                out.flush();
            }
        } catch (IOException ignored) {
            // 写失败的连接会在读循环里被清理
        }
    }

    private static void reject(BufferedWriter out, String reason) {
        sendPlain(out, NetMessage.of("REJECT", reason));
    }

    private static String readLine(BufferedReader in) throws IOException {
        String line = in.readLine();
        return line == null ? null : line;
    }

    @Override
    public void close() {
        running = false;
        broadcast(NetMessage.of("BYE", "HOST_CLOSED"), -1);
        // 先发 FIN 再关：shutdownOutput 会把已 flush 的 BYE 送出去，
        // 直接 close 在机器忙时可能变成 RST，对方只读到 EOF、拿不到关闭原因
        for (Peer peer : peers) {
            try {
                peer.socket.shutdownOutput();
                // 开启 linger：close 会等到 BYE 真正被对方 ACK（最多 3 秒），
                // 避免机器繁忙时直接 close 把还没发完的缓冲丢掉
                peer.socket.setSoLinger(true, 3);
            } catch (IOException ignored) {
                // 已经断开
            }
        }
        try {
            Thread.sleep(80);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (Peer peer : peers) {
            try {
                // 丢掉还没读掉的上行数据：否则 close 会发 RST，把刚写出去的 BYE 一起冲掉，
                // 对方就只看到「连接断开」而不是「房主已关闭」
                peer.socket.shutdownInput();
            } catch (IOException ignored) {
                // 已经断开
            }
            peer.close();
        }
        peers.clear();
        if (advertiser != null) {
            advertiser.close();
        }
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // 关闭时的异常无关紧要
            }
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
        }
    }

    private static final class Peer {
        final int seat;
        final String name;
        final String session;
        final Socket socket;
        final BufferedReader in;
        final BufferedWriter out;
        final SecureChannel channel;
        final boolean spectator;

        Peer(int seat, String name, String session, Socket socket, BufferedReader in,
             BufferedWriter out, SecureChannel channel, boolean spectator) {
            this.seat = seat;
            this.name = name;
            this.session = session;
            this.socket = socket;
            this.in = in;
            this.out = out;
            this.channel = channel;
            this.spectator = spectator;
        }

        void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
                // 已关闭
            }
        }
    }
}
