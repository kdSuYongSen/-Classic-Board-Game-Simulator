package com.example.gosim.mahjong;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 麻将联机：房主裁决、客人只能提交意图；隐藏信息按观众视角裁剪。
 */
class MahjongAuthorityTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static void link(MahjongAuthority host, MahjongAuthority guest) {
        host.setBroadcaster(snapshot -> guest.applySnapshot(snapshot));
        guest.setOutbound(action -> host.applyRemoteAction(action));
    }

    @Test
    void guestSeesOwnHandButNotOthers() {
        MahjongAuthority host = new MahjongAuthority(true, 1234L);
        MahjongAuthority guest = new MahjongAuthority(false, 1234L);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        assertEquals(14, host.game().player(0).handSize());
        assertEquals(14, guest.game().player(0).handSize(), "别家手牌只保留张数");
        assertEquals(host.game().player(1).hand(), guest.game().player(1).hand(),
                "自己的手牌是真实牌面");

        for (Tile tile : guest.game().player(0).hand()) {
            assertEquals(Tile.ofKind(0), tile, "别人的手牌必须是占位牌");
        }
        assertEquals(host.game().wallCount(), guest.game().wallCount(), "牌墙张数可见");
        for (Tile tile : guest.game().wall()) {
            assertEquals(Tile.ofKind(0), tile, "牌墙牌面不能过网");
        }
    }

    @Test
    void guestCannotDiscardOutOfTurn() {
        MahjongAuthority host = new MahjongAuthority(true, 99L);
        MahjongAuthority guest = new MahjongAuthority(false, 99L);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 庄家是房主，客人抢跑应被忽略
        int before = host.game().player(1).discards().size();
        host.applyRemoteAction("discard|0");
        assertEquals(before, host.game().player(1).discards().size(), "没轮到客人，意图应被拒绝");
        assertEquals(0, host.game().current());
    }

    @Test
    void guestDiscardAppliesOnHostAndComesBack() {
        MahjongAuthority host = new MahjongAuthority(true, 5L);
        MahjongAuthority guest = new MahjongAuthority(false, 5L);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 房主先打一张；若开窗就关掉，然后把轮次推到客人
        host.perform("discard|0");
        if (host.game().claimWindowOpen()) {
            host.game().closeClaimWindow();
            host.publish();
        }
        int guard = 0;
        while (host.game().current() != MahjongAuthority.GUEST_SEAT
                && !host.game().isFinished() && guard++ < 40) {
            if (host.game().claimWindowOpen()) {
                host.game().closeClaimWindow();
            } else if (!MahjongAi.step(host.game())) {
                break;
            }
            host.publish();
        }
        assertFalse(host.game().isFinished());
        assertEquals(MahjongAuthority.GUEST_SEAT, host.game().current(), "应轮到客人");

        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);
        int handBefore = host.game().player(1).handSize();

        host.applyRemoteAction("discard|0");

        assertEquals(handBefore - 1, host.game().player(1).handSize(), "客人打出的牌要落到房主牌局");
        assertEquals(1, host.game().player(1).discards().size());
    }

    @Test
    void guestClaimIsJudgedByTheHost() throws Exception {
        MahjongAuthority host = new MahjongAuthority(true, 7L);
        MahjongAuthority guest = new MahjongAuthority(false, 7L);
        link(host, guest);

        // 构造：房主打出 5 万，客人手里一对 5 万可以碰
        setHand(host.game(), 0, List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.TONG, 1)));
        setHand(host.game(), 1, List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.WAN, 5)));
        guest.applySnapshot(host.applyRemoteAction("sync"));

        host.perform("discard|0");
        assertTrue(host.game().claimWindowOpen(), "出牌后应开抢牌窗口");
        assertFalse(host.game().claimsFor(1).isEmpty(), "客人应该能碰");

        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);
        assertTrue(guest.game().claimWindowOpen());
        assertEquals(1, guest.game().claimsFor(1).size(), "客人只看到自己的候选");

        // 客人带反应时间提交，房主按速度判定并执行
        guest.perform("claim|0|240");

        assertFalse(host.game().claimWindowOpen(), "只有客人能抢，提交后立即结算");
        assertEquals(1, host.game().player(1).melds().size(), "碰成功");
        assertEquals(1, host.game().current(), "客人接着打牌");
        assertEquals(240, host.game().lastReactionMs(1), "房主要记住客人上报的手速");
    }

    @Test
    void guestCannotSeeOthersClaims() throws Exception {
        MahjongAuthority host = new MahjongAuthority(true, 11L);
        MahjongAuthority guest = new MahjongAuthority(false, 11L);
        link(host, guest);
        // 三个座位都能碰：房主打出 5 万，1/2/3 各有一对
        setHand(host.game(), 0, List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.TONG, 1)));
        for (int seat = 1; seat < 4; seat++) {
            setHand(host.game(), seat,
                    List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.WAN, 5)));
        }
        host.perform("discard|0");
        assertTrue(host.game().pendingClaims().size() >= 3, "三家都能碰");

        guest.applySnapshot(host.applyRemoteAction("sync"));

        for (MahjongGame.Claim claim : guest.game().pendingClaims()) {
            assertEquals(1, claim.seat(), "客人的快照里只能有自己的候选");
        }
    }

    @Test
    void onlyHostCanStartNewRound() {
        MahjongAuthority host = new MahjongAuthority(true, 21L);
        MahjongAuthority guest = new MahjongAuthority(false, 21L);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));
        host.perform("discard|0");
        int moves = host.game().player(0).discards().size();

        host.applyRemoteAction("newround");

        assertEquals(moves, host.game().player(0).discards().size(), "客人不能洗掉房主的牌局");
        assertNotEquals(0, host.game().wallCount(), "牌墙没被重置");

        host.perform("newround");
        assertEquals(0, host.game().player(0).discards().size(), "房主可以开新局");
    }

    @SuppressWarnings("unchecked")
    private static void setHand(MahjongGame game, int seat, List<Tile> hand) throws Exception {
        java.lang.reflect.Field playersField = MahjongGame.class.getDeclaredField("players");
        playersField.setAccessible(true);
        List<MahjongGame.Player> players =
                (List<MahjongGame.Player>) playersField.get(game);
        java.lang.reflect.Field handField = MahjongGame.Player.class.getDeclaredField("hand");
        handField.setAccessible(true);
        List<Tile> target = (List<Tile>) handField.get(players.get(seat));
        target.clear();
        target.addAll(hand);
    }

    @Test
    void guestSnapshotHidesWhatOtherSeatsSubmitted() throws Exception {
        MahjongAuthority host = new MahjongAuthority(true, 23L);
        MahjongAuthority guest = new MahjongAuthority(false, 23L);
        link(host, guest);
        setHand(host.game(), 0, List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.TONG, 1)));
        setHand(host.game(), 1, List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.WAN, 5)));
        setHand(host.game(), 2, List.of(new Tile(Tile.Suit.WAN, 5), new Tile(Tile.Suit.WAN, 5)));
        setHand(host.game(), 3, List.of(new Tile(Tile.Suit.TIAO, 1)));
        host.perform("discard|0");

        // 座位 2（AI）已经出手，客人还没表态
        host.game().submitClaim(2, MahjongAi.bestClaim(host.game(), 2), 120);
        assertTrue(host.game().claimWindowOpen(), "客人还没表态，窗口应继续开");

        guest.applySnapshot(host.applyRemoteAction("sync"));

        Object[] offers = (Object[]) field(guest.game(), "claimOffers");
        int[] times = (int[]) field(guest.game(), "claimReactionMs");
        boolean[] flags = (boolean[]) field(guest.game(), "claimResponded");
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            if (seat == MahjongAuthority.GUEST_SEAT) {
                continue;
            }
            assertNull(offers[seat], "客人的快照里不能出现座位 " + seat + " 提交的响应");
            assertEquals(0, times[seat], "客人的快照里不能出现座位 " + seat + " 的反应时间");
            assertFalse(flags[seat], "客人的快照里不能出现座位 " + seat + " 已表态");
        }
    }

    private static Object field(Object target, String name) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

}
