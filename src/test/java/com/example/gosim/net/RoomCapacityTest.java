package com.example.gosim.net;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 房间容量：玩家座位 2~12 个、观战位 6 个，观战座位号排在玩家之后。
 */
class RoomCapacityTest {

    private static final String GAME = "mahjong";

    @BeforeAll
    static void ephemeralPorts() {
        System.setProperty("gosim.roomPort", "0");
    }

    private static MultiplayerSession.Listener quiet() {
        return new MultiplayerSession.Listener() {
            @Override
            public void onRemoteMove(String payload) {
            }

            @Override
            public void onPeersChanged(int connected, int maxSeats) {
            }

            @Override
            public void onPasswordChanged(String password) {
            }

            @Override
            public void onClosed(String reason) {
            }
        };
    }

    @Test
    void playerSeatsComeBeforeSpectatorSeats() throws Exception {
        List<MultiplayerSession> sessions = new ArrayList<>();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, 1, "Host",
                List.of(), quiet())) {
            sessions.add(host);
            MultiplayerSession player = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "P1", 3000, quiet());
            sessions.add(player);
            MultiplayerSession viewer = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "V1", 3000, quiet());
            sessions.add(viewer);

            assertEquals(1, player.seat());
            assertFalse(player.isSpectator());
            assertEquals(2, viewer.seat(), "玩家位坐满后才是观战位");
            assertTrue(viewer.isSpectator());
            assertEquals(2, host.playerCount());
            assertEquals(1, host.spectatorCount());
            assertEquals(1, host.maxSpectators());

            RoomException error = assertThrows(RoomException.class, () -> MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "V2", 3000, quiet()));
            assertEquals(RoomException.Reason.FULL, error.reason(), "玩家位 + 观战位都满了");
        } finally {
            for (MultiplayerSession session : sessions) {
                session.close();
            }
        }
    }

    @Test
    void fourPlayersAndTwoViewersGetConsecutiveSeats() throws Exception {
        List<MultiplayerSession> sessions = new ArrayList<>();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 4, 2, "Host",
                List.of(), quiet())) {
            sessions.add(host);
            for (int i = 1; i <= 3; i++) {
                sessions.add(MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                        "P" + i, 3000, quiet()));
            }
            MultiplayerSession viewerA = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "VA", 3000, quiet());
            MultiplayerSession viewerB = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "VB", 3000, quiet());
            sessions.add(viewerA);
            sessions.add(viewerB);

            assertEquals(4, host.playerCount());
            assertEquals(2, host.spectatorCount());
            assertEquals(List.of(0, 1, 2, 3), host.playerSeats());
            assertEquals(List.of(4, 5), host.spectatorSeats());
            assertEquals(4, viewerA.seat());
            assertEquals(5, viewerB.seat());
            assertTrue(viewerA.isSpectator());
            assertTrue(viewerB.isSpectator());
            assertEquals(4, viewerA.maxSeats());
            assertEquals(2, viewerA.maxSpectators());
        } finally {
            for (MultiplayerSession session : sessions) {
                session.close();
            }
        }
    }

    @Test
    void spectatorActionsNeverReachTheHost() throws Exception {
        List<String> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        List<String> moves = new java.util.concurrent.CopyOnWriteArrayList<>();
        MultiplayerSession.Listener recorder = new MultiplayerSession.Listener() {
            @Override
            public void onRemoteMove(String payload) {
                moves.add(payload);
            }

            @Override
            public void onPeersChanged(int connected, int maxSeats) {
            }

            @Override
            public void onPasswordChanged(String password) {
            }

            @Override
            public void onClosed(String reason) {
            }

            @Override
            public void onAction(int seat, String action) {
                seen.add(action);
            }
        };

        List<MultiplayerSession> sessions = new ArrayList<>();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, 1, "Host",
                List.of(), recorder)) {
            sessions.add(host);
            sessions.add(MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "P1", 3000, quiet()));
            MultiplayerSession viewer = MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "V1", 3000, quiet());
            sessions.add(viewer);

            viewer.sendMove("board|1|1");
            viewer.sendAction("discard|0");
            viewer.sendAction("roll");
            viewer.sendAction("watch|1|2");
            viewer.sendAction("sync");

            long deadline = System.currentTimeMillis() + 2000;
            while (seen.size() < 2 && System.currentTimeMillis() < deadline) {
                Thread.sleep(50);
            }
            assertTrue(moves.isEmpty(), "观战的走子不能落到房主");
            assertFalse(seen.contains("discard|0"), "观战不能出牌");
            assertFalse(seen.contains("roll"), "观战不能掷骰");
            assertTrue(seen.contains("watch|1|2"), "换桌换视角是观战唯一允许的动作");
            assertTrue(seen.contains("sync"), "观战可以要一份当前画面");
        } finally {
            for (MultiplayerSession session : sessions) {
                session.close();
            }
        }
    }

    @Test
    void boardRoomAlsoGetsSixSpectatorSeats() throws Exception {
        List<MultiplayerSession> sessions = new ArrayList<>();
        try (MultiplayerSession host = MultiplayerSession.host("board|GOMOKU|9", "", 2, 6,
                "Host", List.of(), quiet())) {
            sessions.add(host);
            sessions.add(MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "P1", 3000, quiet()));
            MultiplayerSession viewer = MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "V1", 3000, quiet());
            sessions.add(viewer);

            assertTrue(viewer.isSpectator());
            assertEquals(2, viewer.seat(), "两人对局坐满后进观战位");
            assertEquals(1, host.spectatorCount(), "观战者单独计数");
            assertEquals(2, host.playerCount(), "观战不占玩家位");
            assertEquals(6, host.maxSpectators(), "所有玩法都有 6 个观战位");
        } finally {
            for (MultiplayerSession session : sessions) {
                session.close();
            }
        }
    }

    @Test
    void spectatorsReceiveMovesAndStateBroadcasts() throws Exception {
        java.util.concurrent.CountDownLatch hostMove = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch hostState = new java.util.concurrent.CountDownLatch(1);
        MultiplayerSession.Listener recorder = new MultiplayerSession.Listener() {
            @Override
            public void onRemoteMove(String payload) {
                hostMove.countDown();
            }

            @Override
            public void onPeersChanged(int connected, int maxSeats) {
            }

            @Override
            public void onPasswordChanged(String password) {
            }

            @Override
            public void onClosed(String reason) {
            }

            @Override
            public void onState(String snapshot) {
                hostState.countDown();
            }
        };

        List<MultiplayerSession> sessions = new ArrayList<>();
        try (MultiplayerSession host = MultiplayerSession.host("board|GOMOKU|9", "", 2, 6,
                "Host", List.of(), quiet())) {
            sessions.add(host);
            sessions.add(MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "P1", 3000, quiet()));
            MultiplayerSession viewer = MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "V1", 3000, recorder);
            sessions.add(viewer);

            host.sendMove("board|1|1");
            host.sendState("STATE-1");

            assertTrue(hostMove.await(3, TimeUnit.SECONDS), "观战应收到走子广播");
            assertTrue(hostState.await(3, TimeUnit.SECONDS), "观战应收到权威状态广播");
        } finally {
            for (MultiplayerSession session : sessions) {
                session.close();
            }
        }
    }

    @Test
    void spectatorCountsReachGuestsThroughSeatsMessage() throws Exception {
        List<MultiplayerSession> sessions = new ArrayList<>();
        try (MultiplayerSession host = MultiplayerSession.host(GAME, "", 2, 6, "Host",
                List.of(), quiet())) {
            sessions.add(host);
            MultiplayerSession guest = MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "P1", 3000, quiet());
            sessions.add(guest);
            MultiplayerSession viewer = MultiplayerSession.join("127.0.0.1:" + host.port(), "",
                    "V1", 3000, quiet());
            sessions.add(viewer);

            long deadline = System.currentTimeMillis() + 3000;
            while (guest.spectatorCount() != 1 && System.currentTimeMillis() < deadline) {
                Thread.sleep(50);
            }
            assertEquals(2, guest.playerCount(), "客人应收到最新玩家数");
            assertEquals(1, guest.spectatorCount(), "客人应收到观战人数");
            assertEquals(6, guest.maxSpectators());
        } finally {
            for (MultiplayerSession session : sessions) {
                session.close();
            }
        }
    }
}
