package com.example.gosim.net;

import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import java.util.Optional;

/**
 * 一局联机对局的门面：房主侧持 {@link RoomServer}，客人侧持 {@link RoomClient}，
 * 界面只跟这个类打交道（发棋、改密码、看人数、收推送）。
 * <p>回调在后台网络线程上触发，界面层负责切回事件线程。</p>
 */
public final class MultiplayerSession implements AutoCloseable {

    /** 玩家座位上限：最多 12 人（麻将 3 桌）。 */
    public static final int MAX_PLAYERS = 12;
    /** 观战位上限：6 个。 */
    public static final int MAX_SPECTATORS = 6;

    public enum Role {
        HOST, GUEST
    }

    /** 房间事件。 */
    public interface Listener {
        /** 收到对方的一手棋（payload 与本地发送格式一致）。 */
        void onRemoteMove(String payload);

        /** 人数变化。 */
        void onPeersChanged(int connected, int maxSeats);

        /** 房间密码被修改。 */
        void onPasswordChanged(String password);

        /** 连接断开；reason 为协议里的原因码。 */
        void onClosed(String reason);

        /**
         * 收到一条聊天，包括自己发出去的那条。
         * <p>界面只在回调里追加：不本地先加，避免自己发的消息出现两次或顺序错乱。</p>
         */
        default void onChat(int seat, String session, String name, String text) {
        }

        /** 客人发来的动作意图（房主侧）。 */
        default void onAction(int seat, String action) {
        }

        /** 房主广播的权威状态快照（客人侧）。 */
        default void onState(String snapshot) {
        }
    }

    private static final int DEFAULT_ROOM_PORT = Integer.getInteger("gosim.roomPort", 47655);

    private final Role role;
    private final RoomServer server;
    private final RoomClient client;
    private final int seat;
    private final String code;
    private final String gameKey;
    private final int maxSeats;
    private final int spectatorSlots;
    private final List<String> history;
    private final List<ChatEntry> initialChat;
    private final String welcomeSessionId;
    private volatile String password;
    private volatile Listener listener;
    private volatile boolean closedByUser;
    /** 客人侧从 SEATS 消息里记下的人数。 */
    private volatile int players = 2;
    private volatile int spectators;
    private volatile String names = "";

    private MultiplayerSession(Role role, RoomServer server, RoomClient client, int seat,
                               String code, String gameKey, int maxSeats, int spectatorSlots,
                               String password, List<String> history, List<ChatEntry> initialChat,
                               String welcomeSessionId) {
        this.role = role;
        this.server = server;
        this.client = client;
        this.seat = seat;
        this.code = code;
        this.gameKey = gameKey;
        this.maxSeats = maxSeats;
        this.spectatorSlots = Math.max(0, spectatorSlots);
        this.password = password == null ? "" : password;
        this.history = List.copyOf(history);
        this.initialChat = List.copyOf(initialChat);
        this.welcomeSessionId = welcomeSessionId;
    }

    /** 建房：返回时服务端已开始监听，房间号/端口可直接报给客人。 */
    public static MultiplayerSession host(String gameKey, String password, int maxSeats,
                                          String hostName, List<String> initialMoves,
                                          Listener listener) throws IOException {
        return host(gameKey, password, maxSeats, 0, hostName, initialMoves, listener);
    }

    /** 带观战位的建房：观战座位号紧跟在玩家座位之后。 */
    public static MultiplayerSession host(String gameKey, String password, int maxSeats,
                                          int spectatorSlots, String hostName,
                                          List<String> initialMoves,
                                          Listener listener) throws IOException {
        RoomServer server = new RoomServer(gameKey, maxSeats, spectatorSlots, password, hostName,
                initialMoves);
        MultiplayerSession session = new MultiplayerSession(Role.HOST, server, null, 0,
                server.roomCode(), gameKey, server.maxSeats(), server.maxSpectators(),
                server.password(), initialMoves == null ? List.of() : initialMoves, List.of(),
                server.hostSession());
        session.listener = listener;
        server.setListener(new RoomServer.Listener() {
            @Override
            public void onPeerJoined(int seat, String name) {
                session.firePeers();
            }

            @Override
            public void onPeerLeft(int seat, String name) {
                session.firePeers();
            }

            @Override
            public void onMove(int seat, String payload) {
                Listener l = session.listener;
                if (l != null) {
                    l.onRemoteMove(payload);
                }
            }

            @Override
            public void onPasswordChanged(String next) {
                session.password = next;
                Listener l = session.listener;
                if (l != null) {
                    l.onPasswordChanged(next);
                }
            }

            @Override
            public void onChat(int seat, String peerSession, String name, String text) {
                Listener l = session.listener;
                if (l != null) {
                    l.onChat(seat, peerSession, name, text);
                }
            }

            @Override
            public void onAction(int seat, String action) {
                Listener l = session.listener;
                if (l != null) {
                    l.onAction(seat, action);
                }
            }
        });
        server.start();
        return session;
    }

    /**
     * 加入房间：target 可以是房间号（走局域网发现）或 {@code IP} / {@code IP:端口}。
     */
    public static MultiplayerSession join(String target, String password, String nickname,
                                          int timeoutMs, Listener listener) throws IOException {
        Target resolved = resolve(target, timeoutMs);
        RoomClient client = RoomClient.connect(resolved.host, resolved.port, password, nickname, timeoutMs);
        RoomClient.Welcome welcome = client.welcome();
        MultiplayerSession session = new MultiplayerSession(Role.GUEST, null, client, welcome.seat(),
                welcome.code(), welcome.gameKey(), welcome.maxSeats(), welcome.spectatorSlots(),
                welcome.password(), welcome.history(), welcome.chat(), welcome.session());
        session.listener = listener;
        client.setListener(new RoomClient.Listener() {
            @Override
            public void onMove(int seat, String payload) {
                Listener l = session.listener;
                if (l != null) {
                    l.onRemoteMove(payload);
                }
            }

            @Override
            public void onPasswordChanged(String next) {
                session.password = next;
                Listener l = session.listener;
                if (l != null) {
                    l.onPasswordChanged(next);
                }
            }

            @Override
            public void onSeats(int connected, int maxSeats, String names) {
                session.firePeers();
            }

            @Override
            public void onSeatsDetail(int players, int maxPlayers, int spectators,
                                      int maxSpectators, String names) {
                session.players = players;
                session.spectators = spectators;
                session.names = names;
                session.firePeers();
            }

            @Override
            public void onClosed(String reason) {
                if (session.closedByUser) {
                    return;
                }
                Listener l = session.listener;
                if (l != null) {
                    l.onClosed(reason);
                }
            }

            @Override
            public void onChat(int seat, String peerSession, String name, String text) {
                Listener l = session.listener;
                if (l != null) {
                    l.onChat(seat, peerSession, name, text);
                }
            }

            @Override
            public void onState(String snapshot) {
                // 房主广播的权威状态：原样转给界面
                Listener l = session.listener;
                if (l != null) {
                    l.onState(snapshot);
                }
            }

        });
        client.start();
        return session;
    }

    /** 目标解析结果。 */
    private record Target(String host, int port) {
    }

    /**
     * 支持三种写法：
     * <ul>
     *   <li>{@code 192.168.1.7:47655} —— 直连</li>
     *   <li>{@code 192.168.1.7} —— 直连，使用默认端口</li>
     *   <li>{@code ABC123} —— 局域网广播查找</li>
     * </ul>
     */
    static Target resolve(String target, int timeoutMs) throws RoomException {
        if (target == null || target.isBlank()) {
            throw new RoomException(RoomException.Reason.NOT_FOUND, "empty target");
        }
        String t = target.trim();
        if (t.contains(":") && !t.startsWith("[")) {
            int idx = t.lastIndexOf(':');
            String host = t.substring(0, idx).trim();
            int port;
            try {
                port = Integer.parseInt(t.substring(idx + 1).trim());
            } catch (NumberFormatException e) {
                throw new RoomException(RoomException.Reason.NOT_FOUND, "bad port");
            }
            if (host.isEmpty() || port <= 0 || port > 65535) {
                throw new RoomException(RoomException.Reason.NOT_FOUND, "bad target");
            }
            return new Target(host, port);
        }
        if (t.contains(".") || "localhost".equalsIgnoreCase(t)) {
            return new Target(t, DEFAULT_ROOM_PORT);
        }
        if (!RoomCode.looksLikeCode(t)) {
            throw new RoomException(RoomException.Reason.NOT_FOUND, "bad code");
        }
        Optional<RoomInfo> found = LanDiscovery.lookup(t, Math.max(400, timeoutMs / 2));
        if (found.isEmpty()) {
            throw new RoomException(RoomException.Reason.NOT_FOUND, RoomCode.normalize(t));
        }
        RoomInfo info = found.get();
        return new Target(info.host(), info.port());
    }

    private void firePeers() {
        Listener l = listener;
        if (l != null) {
            l.onPeersChanged(playerCount(), maxSeats);
        }
    }

    public Role role() {
        return role;
    }

    public int seat() {
        return seat;
    }

    public String code() {
        return code;
    }

    public String gameKey() {
        return gameKey;
    }

    public int maxSeats() {
        return maxSeats;
    }

    public String password() {
        return password;
    }

    public int port() {
        return server != null ? server.port() : -1;
    }

    /** 房主地址，用于界面显示「IP:端口」。 */
    public String address() {
        try {
            return InetAddress.getLocalHost().getHostAddress() + ":" + port();
        } catch (IOException e) {
            return "127.0.0.1:" + port();
        }
    }

    public int playerCount() {
        return server != null ? server.playerCount() : players;
    }

    /** 当前观战人数。 */
    public int spectatorCount() {
        return server != null ? server.spectatorCount() : spectators;
    }

    /** 观战位上限。 */
    public int maxSpectators() {
        return spectatorSlots;
    }

    /** 本机是不是观战身份（座位号落在玩家座位之后）。 */
    public boolean isSpectator() {
        return seat >= maxSeats;
    }

    /** 当前在座的玩家房间座位号（房主 0 号总在，客人侧只能拿到自己）。 */
    public List<Integer> playerSeats() {
        return server != null ? server.playerSeats() : List.of(0, seat);
    }

    /** 当前在座的观战房间座位号。 */
    public List<Integer> spectatorSeats() {
        return server != null ? server.spectatorSeats() : List.of();
    }

    /**
     * 遍历房主侧的所有客人连接：{@code (座位, 是否观战)}。
     * <p>多桌麻将按桌推快照时用；客人侧没有这个能力，直接不执行。</p>
     */
    public void forEachPeer(java.util.function.BiConsumer<Integer, Boolean> visitor) {
        if (server == null || visitor == null) {
            return;
        }
        for (int seat : server.playerSeats()) {
            if (seat != 0) {
                visitor.accept(seat, false);
            }
        }
        for (int seat : server.spectatorSeats()) {
            visitor.accept(seat, true);
        }
    }

    public boolean discoveryActive() {
        return server != null && server.discoveryActive();
    }

    /** 握手时房主补发的历史棋谱（客人侧用于复盘到当前局面）。 */
    public List<String> history() {
        return history;
    }

    /**
     * 房间里的聊天记录。
     * <p>房主读服务端的实时缓存，客人读握手时拿到的快照——用于进房后接上前面的对话。</p>
     */
    public List<ChatEntry> chatHistory() {
        return server != null ? server.chatHistory() : initialChat;
    }

    /**
     * 本机这条连接的会话 ID。
     * <p>聊天记录用它判断「哪条是我说的」：座位会被后来的人复用，会话 ID 不会。</p>
     */
    public String sessionId() {
        return server != null ? server.hostSession() : welcomeSessionId;
    }

    /** 本地走一手：房主计入历史并广播，客人直接上行。 */
    public void sendMove(String payload) {
        if (payload == null || payload.isBlank()) {
            return;
        }
        if (server != null) {
            server.recordMove(payload);
        } else if (client != null) {
            client.sendMove(payload);
        }
    }

    /**
     * 发送一个动作意图（客人侧上行）。
     * <p>房主是权威：动作先送到房主裁决，裁决结果由房主广播状态。</p>
     */
    public void sendAction(String action) {
        if (action == null || action.isBlank()) {
            return;
        }
        if (client != null) {
            client.sendAction(action);
        }
    }

    /** 广播权威状态快照（房主侧下行）。 */
    public void sendState(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        if (server != null) {
            server.broadcastState(snapshot);
        }
    }

    /** 只给某个座位发一份快照（多桌麻将按桌、按视角裁剪时用）。 */
    public void sendStateTo(int seat, String snapshot) {
        if (snapshot == null || snapshot.isBlank() || server == null) {
            return;
        }
        server.sendTo(seat, NetMessage.of("STATE", snapshot));
    }

    /** 发送一条聊天；内容为空或超长会被清洗/截断。 */
    public void sendChat(String text) {
        String clean = ChatText.sanitize(text);
        if (clean.isEmpty()) {
            return;
        }
        if (server != null) {
            server.recordChat(clean);
        } else if (client != null) {
            client.sendChat(clean);
        }
    }

    /** 房主改密码；客人调用无效（服务端会拒绝）。 */
    public void changePassword(String next) {
        if (server != null) {
            server.setPassword(next);
        }
    }

    @Override
    public void close() {
        closedByUser = true;
        if (server != null) {
            server.close();
        }
        if (client != null) {
            client.close();
        }
    }
}
