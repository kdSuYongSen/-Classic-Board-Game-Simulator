package com.example.gosim.mahjong;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 麻将引擎：胡牌判定、牌数守恒、AI 对局能收局。 */
class MahjongGameTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static Tile wan(int rank) {
        return new Tile(Tile.Suit.WAN, rank);
    }

    private static Tile tong(int rank) {
        return new Tile(Tile.Suit.TONG, rank);
    }

    private static Tile tiao(int rank) {
        return new Tile(Tile.Suit.TIAO, rank);
    }

    private static Tile honor(Tile.Suit suit) {
        return new Tile(suit, 1);
    }

    @Test
    void dealsCorrectHandSizes() {
        MahjongGame g = new MahjongGame(1L);
        assertEquals(14, g.player(g.dealer()).handSize());
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            if (seat != g.dealer()) {
                assertEquals(13, g.player(seat).handSize());
            }
        }
        assertEquals(Tile.TILES_IN_SET - 53, g.wallCount());
        assertEquals(Tile.TILES_IN_SET, totalTiles(g));
    }

    @Test
    void recognizesStandardHand() {
        List<Tile> hand = List.of(
                wan(1), wan(2), wan(3),
                wan(4), wan(5), wan(6),
                tong(1), tong(2), tong(3),
                tiao(7), tiao(8), tiao(9),
                honor(Tile.Suit.EAST), honor(Tile.Suit.EAST));
        assertTrue(MahjongHand.isWinning(hand, 0));
    }

    @Test
    void recognizesSevenPairs() {
        List<Tile> hand = List.of(
                wan(1), wan(1), wan(3), wan(3), wan(5), wan(5),
                tong(2), tong(2), tong(4), tong(4),
                tiao(6), tiao(6), honor(Tile.Suit.RED), honor(Tile.Suit.RED));
        assertTrue(MahjongHand.isSevenPairs(hand));
        assertTrue(MahjongHand.isWinning(hand, 0));
    }

    @Test
    void recognizesThirteenOrphans() {
        List<Tile> hand = List.of(
                wan(1), wan(9), tong(1), tong(9), tiao(1), tiao(9),
                honor(Tile.Suit.EAST), honor(Tile.Suit.SOUTH), honor(Tile.Suit.WEST),
                honor(Tile.Suit.NORTH), honor(Tile.Suit.RED), honor(Tile.Suit.GREEN),
                honor(Tile.Suit.WHITE), honor(Tile.Suit.WHITE));
        assertTrue(MahjongHand.isThirteenOrphans(hand));
        assertTrue(MahjongHand.isWinning(hand, 0));
    }

    @Test
    void rejectsIncompleteHand() {
        List<Tile> hand = List.of(
                wan(1), wan(2), wan(4),
                wan(4), wan(5), wan(6),
                tong(1), tong(2), tong(3),
                tiao(7), tiao(8), tiao(9),
                honor(Tile.Suit.EAST), honor(Tile.Suit.EAST));
        assertFalse(MahjongHand.isWinning(hand, 0), "1-2-4 凑不成顺子");
    }

    @Test
    void winsWithMelds() {
        // 碰了一个东，手里剩 11 张：3 个面子 + 将
        List<Tile> hand = List.of(
                wan(1), wan(2), wan(3),
                wan(4), wan(5), wan(6),
                tong(1), tong(2), tong(3),
                tiao(5), tiao(5));
        assertTrue(MahjongHand.isWinning(hand, 1));
        assertFalse(MahjongHand.isWinning(hand, 2), "副露数决定手牌应有张数");
    }

    @Test
    void waitsFindTheWinningTile() {
        List<Tile> hand = List.of(
                wan(1), wan(2), wan(3),
                wan(4), wan(5), wan(6),
                tong(1), tong(2), tong(3),
                tiao(9), tiao(9), honor(Tile.Suit.EAST), honor(Tile.Suit.EAST));
        List<Tile> waits = MahjongHand.waits(hand, 0);
        // 双碰听：摸到 9 条或东都能胡
        assertEquals(2, waits.size(), "双碰听应有两张");
        assertTrue(waits.contains(tiao(9)));
        assertTrue(waits.contains(honor(Tile.Suit.EAST)));
    }

    @Test
    void aiGamesFinishAndKeepTileCount() {
        for (int seed = 0; seed < 30; seed++) {
            MahjongGame g = new MahjongGame(seed);
            int guard = 0;
            while (!g.isFinished() && guard++ < 600) {
                if (g.claimWindowOpen()) {
                    autoClaim(g);
                } else if (g.canHumanDiscard()) {
                    if (g.canHumanSelfDraw()) {
                        g.humanSelfDrawWin();
                    } else {
                        g.discard(0);
                    }
                } else if (!MahjongAi.step(g)) {
                    break;
                }
                assertEquals(Tile.TILES_IN_SET, totalTiles(g),
                        "牌数必须守恒（seed=" + seed + ", step=" + guard + "）");
            }
            assertTrue(g.isFinished(), "第 " + seed + " 局应在限定步数内结束");
        }
    }

    @Test
    void winnerTakesThePoints() {
        // 用一局真实对局跑到结束，检查得分守恒
        for (int seed = 0; seed < 20; seed++) {
            MahjongGame g = new MahjongGame(seed);
            int guard = 0;
            while (!g.isFinished() && guard++ < 600) {
                if (g.claimWindowOpen()) {
                    autoClaim(g);
                } else if (g.canHumanDiscard()) {
                    g.discard(0);
                } else if (!MahjongAi.step(g)) {
                    break;
                }
            }
            int sum = 0;
            for (int i = 0; i < MahjongGame.SEATS; i++) {
                sum += g.player(i).score();
            }
            assertEquals(0, sum, "四家累计分之和应为 0");
        }
    }

    private static int totalTiles(MahjongGame g) {
        int n = g.wallCount();
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            MahjongGame.Player p = g.player(seat);
            n += p.handSize();
            for (Meld meld : p.melds()) {
                n += meld.tiles().size();
            }
            n += p.discards().size();
        }
        return n;
    }

    @Test
    void tileKindsRoundTrip() {
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            assertEquals(kind, Tile.ofKind(kind).kind());
        }
        assertEquals(34, Tile.KINDS);
    }

    /** 测试里的「自动抢牌」：每家按固定速度提交，没人抢就关窗。 */
    private static void autoClaim(MahjongGame g) {
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            MahjongGame.Claim claim = MahjongAi.bestClaim(g, seat);
            if (claim != null) {
                g.submitClaim(seat, claim, 200 + seat * 10);
            }
        }
        if (g.claimWindowOpen()) {
            g.closeClaimWindow();
        }
    }

    @Test
    void slowerClaimLosesEvenIfSubmittedFirst() {
        MahjongGame g = new MahjongGame(1L);
        // 座位 0 打出 5 万，座位 1、2 各有一对 5 万都能碰
        setHand(g, 0, List.of(wan(5), tong(1)));
        setHand(g, 1, List.of(wan(5), wan(5)));
        setHand(g, 2, List.of(wan(5), wan(5)));
        setHand(g, 3, List.of(tiao(1)));

        g.discard(0, 0);
        assertTrue(g.claimWindowOpen(), "出牌后应打开抢牌窗口");
        MahjongGame.Claim first = MahjongAi.bestClaim(g, 1);
        MahjongGame.Claim second = MahjongAi.bestClaim(g, 2);
        assertNotNull(first);
        assertNotNull(second);

        // 座位 1 先提交但很慢（520ms）；座位 2 后提交但更快（180ms）
        g.submitClaim(1, first, 520);
        assertTrue(g.claimWindowOpen(), "先提交不关窗：要等所有人表态后按手速判定");
        g.submitClaim(2, second, 180);

        assertFalse(g.claimWindowOpen());
        assertEquals(2, g.current(), "手快的座位 2 拿到牌并接着打");
        assertEquals(1, g.player(2).melds().size(), "座位 2 碰成功");
        assertTrue(g.player(1).melds().isEmpty(), "手慢的座位 1 不能碰");
        assertEquals(180, g.lastReactionMs(2));
        assertEquals(520, g.lastReactionMs(1));
    }

    @Test
    void fasterClaimWinsEvenWhenSubmittedLast() {
        MahjongGame g = new MahjongGame(1L);
        setHand(g, 0, List.of(wan(5), tong(1)));
        setHand(g, 1, List.of(wan(5), wan(5)));
        setHand(g, 2, List.of(wan(5), wan(5)));
        setHand(g, 3, List.of(tiao(1)));
        g.discard(0, 0);

        g.submitClaim(2, MahjongAi.bestClaim(g, 2), 430);
        g.submitClaim(1, MahjongAi.bestClaim(g, 1), 90);

        assertEquals(1, g.current(), "反应更快的座位 1 后提交也能赢");
        assertEquals(1, g.player(1).melds().size());
        assertTrue(g.player(2).melds().isEmpty());
    }

    @Test
    void claimWindowTimeoutPassesToNextSeat() {
        MahjongGame g = new MahjongGame(1L);
        setHand(g, 0, List.of(wan(5), tong(1)));
        setHand(g, 1, List.of(wan(5), wan(5)));
        g.discard(0, 0);
        assertTrue(g.claimWindowOpen());
        int wallBefore = g.wallCount();

        g.closeClaimWindow();

        assertFalse(g.claimWindowOpen());
        assertEquals(1, g.current(), "没人抢就轮到下家");
        assertEquals(wallBefore - 1, g.wallCount(), "下家摸一张");
    }

    @Test
    void timeoutStillAppliesTheSubmittedClaim() {
        MahjongGame g = new MahjongGame(1L);
        setHand(g, 0, List.of(wan(5), tong(1)));
        setHand(g, 1, List.of(wan(5), wan(5)));
        setHand(g, 2, List.of(wan(5), wan(5)));
        setHand(g, 3, List.of(tiao(1)));
        g.discard(0, 0);

        // 座位 2 还没表态，所以窗口先不结算
        g.submitClaim(1, MahjongAi.bestClaim(g, 1), 640);
        assertTrue(g.claimWindowOpen(), "还有人没表态，窗口应继续开");

        g.closeClaimWindow();

        assertEquals(1, g.current(), "到点时按已提交的响应结算");
        assertEquals(1, g.player(1).melds().size());
        assertTrue(g.player(2).melds().isEmpty(), "没提交的座位 2 拿不到牌");
    }

    @Test
    void passedSeatCannotClaimAnymore() {
        MahjongGame g = new MahjongGame(1L);
        setHand(g, 0, List.of(wan(5), tong(1)));
        setHand(g, 1, List.of(wan(5), wan(5)));
        g.discard(0, 0);
        MahjongGame.Claim claim = MahjongAi.bestClaim(g, 1);
        assertNotNull(claim);

        g.passClaim(1);

        assertTrue(g.hasPassed(1));
        g.submitClaim(1, claim, 10);
        assertTrue(g.player(1).melds().isEmpty(), "放弃后不能碰");
        assertFalse(g.claimWindowOpen(), "所有人都表态后窗口关闭");
    }

    @Test
    void passingLeavesOtherClaimantsAlive() {
        MahjongGame g = new MahjongGame(1L);
        setHand(g, 0, List.of(wan(5), tong(1)));
        setHand(g, 1, List.of(wan(5), wan(5)));
        setHand(g, 2, List.of(wan(5), wan(5)));
        setHand(g, 3, List.of(tiao(1)));
        g.discard(0, 0);

        g.passClaim(2);

        assertTrue(g.claimWindowOpen(), "座位 2 放弃不影响座位 1 继续抢");
        g.submitClaim(1, MahjongAi.bestClaim(g, 1), 300);

        assertFalse(g.claimWindowOpen());
        assertEquals(1, g.player(1).melds().size());
        assertTrue(g.player(2).melds().isEmpty());
    }

    @SuppressWarnings("unchecked")
    private static void setHand(MahjongGame g, int seat, List<Tile> hand) {
        try {
            java.lang.reflect.Field field = MahjongGame.class.getDeclaredField("players");
            field.setAccessible(true);
            List<MahjongGame.Player> players = (List<MahjongGame.Player>) field.get(g);
            MahjongGame.Player old = players.get(seat);
            java.lang.reflect.Field handField = MahjongGame.Player.class.getDeclaredField("hand");
            handField.setAccessible(true);
            List<Tile> target = (List<Tile>) handField.get(old);
            target.clear();
            target.addAll(hand);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

}
