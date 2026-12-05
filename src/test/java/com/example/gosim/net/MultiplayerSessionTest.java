package com.example.gosim.net;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MultiplayerSessionTest {

    private static final String GAME = "board|GOMOKU|9";

    @BeforeAll
    static void ephemeralPorts() {
        // 让房间服务端绑随机端口，避免测试与本机正在运行的程序抢 47655
        System.setProperty("gosim.roomPort", "0");
    }

    /** 只关心部分事件的监听器。 */
    private static final class Recorder implements MultiplayerSession.Listener {
        final List<String> moves = new CopyOnWriteArrayList<>();
        final CountDownLatch moveLatch = new CountDownLatch(1);
        volatile String password;
        final CountDownLatch passwordLatch = new CountDownLatch(1);
        volatile String closedReason;
        final CountDownLatch closedLatch = new CountDownLatch(1);
        final List<String> chats = new CopyOnWriteArrayList<>();
        final CountDownLatch chatLatch = new CountDownLatch(1);
        volatile int peers = -1;

        @Override
        public void onRemoteMove(String payload) {
            moves.add(payload);
            moveLatch.countDown();
        }

        @Override
        public void onPeersChanged(int connected, int maxSeats) {
            peers = connected;
        }

        @Override
        public void onPasswordChanged(String next) {
            password = next;
            passwordLatch.countDown();
        }

        @Override
        public void onClosed(String reason) {
            closedReason = reason;
            closedLatch.countDown();
        }

        @Override
        public void onChat(int seat, String session, String name, String text) {
            chats.add(seat + ":" + name + ":" + text);
            chatLatch.countDown();
        }
    }

    @Test
    void guestJoinsAndReceivesHistory() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "1234", 2, "Host",
                List.of("board|3|3"), new Recorder())) {
            try (MultiplayerSession guest = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "1234", "Guest", 3000, new Recorder())) {

                assertEquals(1, guest.seat());
                assertEquals(0, host.seat());
                assertEquals(host.code(), guest.code());
                assertEquals(GAME, guest.gameKey());
                assertEquals(List.of("board|3|3"), guest.history());
                assertEquals("1234", guest.password());
                assertEquals(2, host.playerCount());
            }
        }
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "1234", 2, "Host",
                List.of(), new Recorder())) {
            RoomException error = assertThrows(RoomException.class, () -> MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "0000", "Guest", 3000, new Recorder()));
            assertEquals(RoomException.Reason.BAD_PASSWORD, error.reason());
        }
    }

    @Test
    void fullRoomIsRejected() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), new Recorder());
             MultiplayerSession first = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "A", 3000, new Recorder())) {

            RoomException error = assertThrows(RoomException.class, () -> MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "B", 3000, new Recorder()));
            assertEquals(RoomException.Reason.FULL, error.reason());
            assertNotNull(first);
        }
    }

    @Test
    void movesRelayInBothDirections() throws Exception {
        Recorder hostEvents = new Recorder();
        Recorder guestEvents = new Recorder();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), hostEvents);
             MultiplayerSession guest = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "Guest", 3000, guestEvents)) {

            host.sendMove("board|7|7");
            assertTrue(guestEvents.moveLatch.await(3, TimeUnit.SECONDS), "guest should receive the host move");
            assertEquals("board|7|7", guestEvents.moves.get(0));

            guest.sendMove("board|8|8");
            long deadline = System.currentTimeMillis() + 3000;
            while (hostEvents.moves.isEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            assertEquals(List.of("board|8|8"), hostEvents.moves);
        }
    }

    @Test
    void ticTacToeAndCheckersKeysTravelWithTheRoom() throws Exception {
        Recorder hostEvents = new Recorder();
        Recorder guestEvents = new Recorder();
        try (MultiplayerSession host = MultiplayerSession.host(GameKeys.ticTacToe(), "", 2, "Host",
                java.util.List.of(), hostEvents);
             MultiplayerSession guest = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "Guest", 3000, guestEvents)) {

            assertEquals(GameKeys.ticTacToe(), guest.gameKey());
            assertTrue(GameKeys.isTicTacToe(guest.gameKey()));

            guest.sendMove(GamePayload.encodeTicTacToe(4));
            assertTrue(hostEvents.moveLatch.await(3, TimeUnit.SECONDS), "房主应收到客人的落子");
            assertEquals("ttt|4", hostEvents.moves.get(0));
            assertEquals(4, GamePayload.ticTacToeCell(hostEvents.moves.get(0)));
        }

        try (MultiplayerSession host = MultiplayerSession.host(
                GameKeys.checkers(com.example.gosim.checkers.CheckersVariant.INTERNATIONAL), "", 2,
                "Host", java.util.List.of(), new Recorder());
             MultiplayerSession guest = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "Guest", 3000, new Recorder())) {

            assertTrue(GameKeys.isCheckers(guest.gameKey()));
            assertEquals(com.example.gosim.checkers.CheckersVariant.INTERNATIONAL,
                    GameKeys.checkersVariant(guest.gameKey()));
        }
    }

    @Test
    void chatReachesBothSidesAndEchoesToTheSender() throws Exception {
        Recorder hostEvents = new Recorder();
        Recorder guestEvents = new Recorder();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), hostEvents);
             MultiplayerSession guest = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "Guest", 3000, guestEvents)) {

            // 换行会被压成空格，不会破坏协议
            host.sendChat("hello\nworld");
            assertTrue(guestEvents.chatLatch.await(3, TimeUnit.SECONDS), "客人应收到房主的消息");
            assertEquals(List.of("0:Host:hello world"), guestEvents.chats);
            waitFor(() -> !hostEvents.chats.isEmpty(), 3000);
            assertEquals(List.of("0:Host:hello world"), hostEvents.chats, "房主自己也应收到回显");

            guest.sendChat("hi");
            waitFor(() -> hostEvents.chats.size() >= 2, 3000);
            assertEquals("1:Guest:hi", hostEvents.chats.get(1));
            waitFor(() -> guestEvents.chats.size() >= 2, 3000);
            assertEquals("1:Guest:hi", guestEvents.chats.get(1), "客人也应看到自己的消息");
        }
    }

    @Test
    void lateJoinerReceivesTheChatBacklog() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 3, "Host",
                List.of(), new Recorder());
             MultiplayerSession first = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "First", 3000, new Recorder())) {

            host.sendChat("第一句");
            first.sendChat("第二句");
            waitFor(() -> host.chatHistory().size() >= 2, 3000);

            try (MultiplayerSession late = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "Late", 3000, new Recorder())) {

                List<ChatEntry> backlog = late.chatHistory();
                assertEquals(2, backlog.size(), "中途加入应收到之前的聊天");
                assertEquals("第一句", backlog.get(0).text());
                assertEquals(0, backlog.get(0).seat());
                assertEquals("Host", backlog.get(0).name());
                assertEquals("第二句", backlog.get(1).text());
                assertEquals(1, backlog.get(1).seat(), "第二条是 1 号座位说的");
                assertEquals("First", backlog.get(1).name());
            }
        }
    }

    @Test
    void everyConnectionGetsItsOwnSessionId() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 3, "Host",
                List.of(), new Recorder());
             MultiplayerSession first = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "First", 3000, new Recorder());
             MultiplayerSession second = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "Second", 3000, new Recorder())) {

            String hostId = host.sessionId();
            String firstId = first.sessionId();
            String secondId = second.sessionId();
            assertTrue(!hostId.isBlank() && !firstId.isBlank() && !secondId.isBlank());
            assertEquals(3, java.util.Set.of(hostId, firstId, secondId).size(),
                    "三条连接不能共用同一个会话 ID");
        }
    }

    @Test
    void chatEntryKeepsTheSessionOfItsSenderEvenAfterSeatReuse() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), new Recorder())) {
            MultiplayerSession first = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "First", 3000, new Recorder());
            String firstId = first.sessionId();
            first.sendChat("我是先来的");
            waitFor(() -> host.chatHistory().size() >= 1, 3000);
            assertEquals(firstId, host.chatHistory().get(0).session(), "缓存要记住是谁说的");
            first.close();
            Thread.sleep(300);

            // 第二个客人复用 1 号座位：靠会话 ID 才能分清这句话不是他说的
            try (MultiplayerSession second = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "Second", 3000, new Recorder())) {
                assertEquals(1, second.seat(), "座位确实被复用了");
                assertNotEquals(second.sessionId(), host.chatHistory().get(0).session(),
                        "复用座位不能让历史消息变成新客人的");
            }
        }
    }

    @Test
    void oldProtocolVersionIsRejected() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), new Recorder());
             java.net.Socket socket = new java.net.Socket("127.0.0.1", host.port())) {
            socket.setSoTimeout(3000);
            java.io.BufferedWriter out = new java.io.BufferedWriter(
                    new java.io.OutputStreamWriter(socket.getOutputStream(),
                            java.nio.charset.StandardCharsets.UTF_8));
            java.io.BufferedReader in = new java.io.BufferedReader(
                    new java.io.InputStreamReader(socket.getInputStream(),
                            java.nio.charset.StandardCharsets.UTF_8));
            out.write("HELLO\t1\t\tOld\tpub\tnonce\n");
            out.flush();
            String response = in.readLine();
            assertNotNull(response);
            assertTrue(response.startsWith("REJECT\tPROTOCOL"), "旧协议应被明确拒绝，实际 " + response);
        }
    }

    @Test
    void emptyChatIsNotSentAtAll() throws Exception {
        Recorder hostEvents = new Recorder();
        Recorder guestEvents = new Recorder();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), hostEvents);
             MultiplayerSession guest = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "", "Guest", 3000, guestEvents)) {

            host.sendChat("   ");
            guest.sendChat("");
            Thread.sleep(300);
            assertTrue(hostEvents.chats.isEmpty());
            assertTrue(guestEvents.chats.isEmpty());
        }
    }

    @Test
    void passwordChangeReachesGuest() throws Exception {
        Recorder guestEvents = new Recorder();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "old", 2, "Host",
                List.of(), new Recorder());
             MultiplayerSession guest = MultiplayerSession.join(
                     "127.0.0.1:" + host.port(), "old", "Guest", 3000, guestEvents)) {

            host.changePassword("new-pass");
            assertTrue(guestEvents.passwordLatch.await(3, TimeUnit.SECONDS));
            assertEquals("new-pass", guestEvents.password);
            assertEquals("new-pass", guest.password());
        }
    }

    @Test
    void hostCloseNotifiesGuest() throws Exception {
        Recorder guestEvents = new Recorder();
        MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host", List.of(), new Recorder());
        MultiplayerSession guest = MultiplayerSession.join(
                "127.0.0.1:" + host.port(), "", "Guest", 3000, guestEvents);
        try {
            host.close();
            assertTrue(guestEvents.closedLatch.await(3, TimeUnit.SECONDS), "guest should be told the room closed");
            // BYE 与 TCP 关闭存在天然竞态：机器繁忙时 RST 可能把 BYE 冲掉，客人只看到 EOF（CLOSED）。
            // 这里只要求「客人确实收到了关闭通知」，原因码两种都合法。
            assertTrue("HOST_CLOSED".equals(guestEvents.closedReason)
                            || "CLOSED".equals(guestEvents.closedReason),
                    "房主关房应通知客人，实际原因：" + guestEvents.closedReason);
        } finally {
            guest.close();
        }
    }

    @Test
    void rejoinUsesTheNewPasswordAndSeesFullHistory() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "first", 3, "Host",
                List.of("board|1|1"), new Recorder())) {
            MultiplayerSession guest = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "first", "G", 3000, new Recorder());
            guest.sendMove("board|2|2");
            Thread.sleep(200);
            guest.close();
            Thread.sleep(200);

            host.changePassword("second");
            try (MultiplayerSession again = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "second", "G2", 3000, new Recorder())) {
                assertEquals("second", again.password());
                assertEquals(List.of("board|1|1", "board|2|2"), again.history());
            }
        }
    }

    @Test
    void discoveryFindsTheRoomByCode() throws Exception {
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, "Host",
                List.of(), new Recorder())) {
            assumeTrue(host.discoveryActive(), "UDP 广播不可用，跳过发现测试");
            Optional<RoomInfo> found = LanDiscovery.lookup(host.code(), 1500);
            assertTrue(found.isPresent(), "should discover " + host.code());
            assertEquals(host.port(), found.get().port());
            assertEquals(host.code(), found.get().code());
            assertEquals(GAME, found.get().gameKey());
        }
    }

    private static void waitFor(java.util.function.BooleanSupplier condition, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
    }

    @Test
    void resolveRejectsEmptyTarget() {
        RoomException error = assertThrows(RoomException.class,
                () -> MultiplayerSession.resolve("  ", 500));
        assertEquals(RoomException.Reason.NOT_FOUND, error.reason());
    }
}
