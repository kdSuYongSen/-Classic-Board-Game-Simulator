package com.example.gosim.mahjong;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.net.MultiplayerSession;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真机联机链路：客人点击「碰」的意图要经 TCP 到房主、由房主按手速判定，
 * 再把结果广播回客人。这里用真实的 {@link MultiplayerSession}（TCP + 加密）跑一遍，
 * 确认客人确实抢得到牌，而不是只在权威层的单元测试里成立。
 */
class MahjongOnlineTest {

    private static final String KEY = "mahjong";

    @BeforeAll
    static void setUp() {
        I18n.forceLangForTests(Lang.ZH_CN);
        System.setProperty("gosim.roomPort", "0");
    }

    @AfterAll
    static void tearDown() {
        System.clearProperty("gosim.roomPort");
    }

    @Test
    void guestCanClaimOverTheWire() throws Exception {
        MahjongAuthority hostGame = new MahjongAuthority(true, 4242L);
        setHand(hostGame.game(), 0, List.of(wan(5), tong(1)));
        setHand(hostGame.game(), 1, List.of(wan(5), wan(5)));
        setHand(hostGame.game(), 2, List.of(tiao(1)));
        setHand(hostGame.game(), 3, List.of(tiao(2)));

        MahjongAuthority guestView = new MahjongAuthority(false, 1L);
        CountDownLatch windowSeen = new CountDownLatch(1);
        CountDownLatch claimDone = new CountDownLatch(1);
        AtomicReference<String> lastState = new AtomicReference<>();

        MultiplayerSession.Listener hostListener = new MultiplayerSession.Listener() {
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

            @Override
            public void onAction(int seat, String action) {
                String snapshot = hostGame.applyRemoteAction(action);
                lastState.set(snapshot);
                // 与 MainFrame 的 onAction 一样：裁决后把新状态发回去
                sessionHolder.get().sendState(snapshot);
                if (hostGame.game().player(MahjongAuthority.GUEST_SEAT).melds().size() > 0) {
                    claimDone.countDown();
                }
            }
        };

        try (MultiplayerSession host = MultiplayerSession.host(KEY, "", 2, "Host",
                List.of(), hostListener)) {
            sessionHolder.set(host);
            MultiplayerSession.Listener guestListener = new MultiplayerSession.Listener() {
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

                @Override
                public void onState(String snapshot) {
                    guestView.applySnapshot(snapshot);
                    if (guestView.game().claimWindowOpen()
                            && !guestView.game().claimsFor(MahjongAuthority.GUEST_SEAT).isEmpty()) {
                        windowSeen.countDown();
                    }
                    if (!guestView.game().player(MahjongAuthority.GUEST_SEAT).melds().isEmpty()) {
                        claimDone.countDown();
                    }
                }
            };
            try (MultiplayerSession guest = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "Guest", 3000, guestListener)) {

                // 房主出牌，把「可碰」的局面送到客人那边
                hostGame.perform("discard|0");
                host.sendState(hostGame.snapshotForGuest());

                assertTrue(windowSeen.await(3, TimeUnit.SECONDS),
                        "客人应收到抢牌窗口与自己的候选");
                assertEquals(1, guestView.game().claimsFor(MahjongAuthority.GUEST_SEAT).size());
                assertFalse(guestView.game().claimsFor(0).size() > 0, "客人看不到房主的候选");

                // 客人点击「碰 5万」，带上 180ms 的反应时间
                guest.sendAction("claim|0|180");

                assertTrue(claimDone.await(3, TimeUnit.SECONDS),
                        "客人的抢牌意图应送到房主并执行");
                assertEquals(1, hostGame.game().player(MahjongAuthority.GUEST_SEAT).melds().size());
                assertEquals(180, hostGame.game().lastReactionMs(MahjongAuthority.GUEST_SEAT),
                        "房主要记录客人上报的手速");
                assertEquals(MahjongAuthority.GUEST_SEAT, hostGame.game().current(),
                        "抢到牌的客人接着打");
            }
        } finally {
            sessionHolder.set(null);
        }
    }

    @Test
    void guestCannotClaimAfterPassing() throws Exception {
        MahjongAuthority hostGame = new MahjongAuthority(true, 77L);
        setHand(hostGame.game(), 0, List.of(wan(5), tong(1)));
        setHand(hostGame.game(), 1, List.of(wan(5), wan(5)));
        setHand(hostGame.game(), 2, List.of(tiao(1)));
        setHand(hostGame.game(), 3, List.of(tiao(2)));

        MultiplayerSession.Listener hostListener = new MultiplayerSession.Listener() {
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

            @Override
            public void onAction(int seat, String action) {
                sessionHolder.get().sendState(hostGame.applyRemoteAction(action));
            }
        };

        try (MultiplayerSession host = MultiplayerSession.host(KEY, "", 2, "Host",
                List.of(), hostListener)) {
            sessionHolder.set(host);
            try (MultiplayerSession guest = MultiplayerSession.join(
                    "127.0.0.1:" + host.port(), "", "Guest", 3000,
                    new MultiplayerSession.Listener() {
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
                    })) {

                hostGame.perform("discard|0");
                host.sendState(hostGame.snapshotForGuest());

                guest.sendAction("pass");
                Thread.sleep(300);
                guest.sendAction("claim|0|10");
                Thread.sleep(300);

                assertTrue(hostGame.game().player(MahjongAuthority.GUEST_SEAT).melds().isEmpty(),
                        "客人已经过了，不能再抢");
            }
        } finally {
            sessionHolder.set(null);
        }
    }

    /** onAction 回调里要能拿到 session 本身来广播，用一个线程安全的支架传进去。 */
    private static final AtomicReference<MultiplayerSession> sessionHolder = new AtomicReference<>();

    private static Tile wan(int rank) {
        return new Tile(Tile.Suit.WAN, rank);
    }

    private static Tile tong(int rank) {
        return new Tile(Tile.Suit.TONG, rank);
    }

    private static Tile tiao(int rank) {
        return new Tile(Tile.Suit.TIAO, rank);
    }

    @SuppressWarnings("unchecked")
    private static void setHand(MahjongGame game, int seat, List<Tile> hand) {
        try {
            java.lang.reflect.Field playersField = MahjongGame.class.getDeclaredField("players");
            playersField.setAccessible(true);
            List<MahjongGame.Player> players =
                    (List<MahjongGame.Player>) playersField.get(game);
            java.lang.reflect.Field handField = MahjongGame.Player.class.getDeclaredField("hand");
            handField.setAccessible(true);
            List<Tile> target = (List<Tile>) handField.get(players.get(seat));
            target.clear();
            target.addAll(hand);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
