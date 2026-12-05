package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SidePotTest {

    /** 这些用例断言中文文案，先把语言固定为简中，避免受用户偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void blindsCreateTwoLayers() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        // 盲注：小盲5、大盲10、第三人0 → 两层
        List<TexasHoldemGame.SidePot> pots = g.buildPots();
        assertEquals(2, pots.size());
        assertEquals(10, pots.get(0).amount(), "第一层=5×2");
        assertEquals(5, pots.get(1).amount(), "第二层=(10-5)×1");
        assertEquals(15, pots.stream().mapToInt(TexasHoldemGame.SidePot::amount).sum(), "总池=盲注和");
    }

    @Test
    void foldContributionStaysInPotButFoldedPlayerNotEligible() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        // 找到玩家行动时弃牌
        int guard = 0;
        while (!g.isPlayerTurn() && g.street() != TexasHoldemGame.Street.SHOWDOWN && guard++ < 10) {
            g.aiAct(g.turn());
        }
        if (g.isPlayerTurn()) {
            g.act(0, TexasHoldemGame.Action.FOLD, 0);
            if (g.street() != TexasHoldemGame.Street.SHOWDOWN) {
                for (TexasHoldemGame.SidePot p : g.buildPots()) {
                    assertFalse(p.eligible().contains(0), "弃牌者不应竞争任何池");
                }
            }
        }
    }

    @Test
    void sidePotsBuildCorrectlyWithDifferentCommitments() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        // 通过反射注入不同投入来精确测试分层算法（构建确定场景）
        setCommitted(g, new int[]{50, 100, 100});
        List<TexasHoldemGame.SidePot> pots = g.buildPots();
        assertEquals(2, pots.size(), "50/100/100 应产生主池+边池");
        assertEquals(150, pots.get(0).amount(), "主池=50×3");
        assertEquals(3, pots.get(0).eligible().size());
        assertEquals(100, pots.get(1).amount(), "边池=(100-50)×2");
        assertEquals(List.of(1, 2), pots.get(1).eligible(), "边池只有投入100的两人有份");
    }

    @Test
    void sidePotWithFoldedPlayer() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        setCommitted(g, new int[]{20, 100, 100});
        // 座位0弃牌
        setFolded(g, 0);
        List<TexasHoldemGame.SidePot> pots = g.buildPots();
        assertEquals(2, pots.size());
        assertEquals(60, pots.get(0).amount(), "主池=20×3（含弃牌者的20）");
        assertEquals(List.of(1, 2), pots.get(0).eligible(), "弃牌者不竞争主池");
        assertEquals(160, pots.get(1).amount(), "边池=(100-20)×2");
    }

    @Test
    void threeLevelSidePots() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        setCommitted(g, new int[]{30, 60, 100});
        List<TexasHoldemGame.SidePot> pots = g.buildPots();
        assertEquals(3, pots.size(), "三档投入产生三层池");
        assertEquals(90, pots.get(0).amount());   // 30×3
        assertEquals(60, pots.get(1).amount());   // (60-30)×2
        assertEquals(40, pots.get(2).amount());   // (100-60)×1
        assertEquals(List.of(2), pots.get(2).eligible(), "最高层边池只有投入最多者");
    }


    @Test
    void showdownSplitsMultiplePots() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        setCommitted(g, new int[]{30, 60, 100});
        // 设置确定的公共牌与各手牌，让玩家0有最强牌
        // 公共牌分散无顺子：玩家0 JJ 最大
        setCommunity(g, java.util.List.of(
                c(Suit.SPADES, Rank.ACE), c(Suit.HEARTS, Rank.KING), c(Suit.CLUBS, Rank.QUEEN),
                c(Suit.DIAMONDS, Rank.NINE), c(Suit.SPADES, Rank.EIGHT)));
        setHole(g, 0, java.util.List.of(c(Suit.SPADES, Rank.JACK), c(Suit.HEARTS, Rank.JACK)));
        setHole(g, 1, java.util.List.of(c(Suit.CLUBS, Rank.SEVEN), c(Suit.DIAMONDS, Rank.SEVEN)));
        setHole(g, 2, java.util.List.of(c(Suit.CLUBS, Rank.FIVE), c(Suit.DIAMONDS, Rank.FOUR)));
        int before0 = g.seat(0).chips();
        TexasHoldemGame.ShowdownResult r = g.showdown();
        assertNotNull(r);
        assertEquals(0, r.winner(), "玩家0牌最强应赢主池");
        assertTrue(g.seat(0).chips() > before0, "玩家0应赢得筹码");
        assertTrue(r.description().contains("池"), "应包含分池明细");
    }

    private static void setCommunity(TexasHoldemGame g, java.util.List<Card> cards) {
        try {
            java.lang.reflect.Field f = TexasHoldemGame.class.getDeclaredField("community");
            f.setAccessible(true);
            f.set(g, new java.util.ArrayList<>(cards));
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    @SuppressWarnings("unchecked")
    private static void setHole(TexasHoldemGame g, int idx, java.util.List<Card> cards) {
        try {
            java.lang.reflect.Field f = TexasHoldemGame.class.getDeclaredField("seats");
            f.setAccessible(true);
            java.util.List<TexasHoldemGame.Seat> seats =
                    (java.util.List<TexasHoldemGame.Seat>) f.get(g);
            seats.set(idx, new TexasHoldemGame.Seat(seats.get(idx).name(),
                    new java.util.ArrayList<>(cards), seats.get(idx).chips(),
                    seats.get(idx).folded(), seats.get(idx).allIn()));
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private Card c(Suit s, Rank r) { return new Card(s, r); }

    /** 通过反射设置本局累计投入（测试专用）。 */
    private static void setCommitted(TexasHoldemGame g, int[] values) {
        try {
            java.lang.reflect.Field f = TexasHoldemGame.class.getDeclaredField("totalCommitted");
            f.setAccessible(true);
            f.set(g, values.clone());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void setFolded(TexasHoldemGame g, int idx) {
        try {
            java.lang.reflect.Field f = TexasHoldemGame.class.getDeclaredField("seats");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<TexasHoldemGame.Seat> seats =
                    (java.util.List<TexasHoldemGame.Seat>) f.get(g);
            seats.set(idx, seats.get(idx).withFolded(true));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
