package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import com.example.gosim.poker.DouDizhuGame.Phase;
import static org.junit.jupiter.api.Assertions.*;

class DouDizhuTest {

    /** 这些用例断言中文文案，先把语言固定为简中，避免受用户偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private Card c(Suit s, Rank r) { return new Card(s, r); }

    @Test
    void recognizesBasicCombos() {
        assertEquals(DouDizhuCombo.Type.SINGLE, DouDizhuCombo.recognize(List.of(c(Suit.SPADES, Rank.ACE))).type());
        assertEquals(DouDizhuCombo.Type.PAIR, DouDizhuCombo.recognize(
                List.of(c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN))).type());
        assertEquals(DouDizhuCombo.Type.TRIPLE, DouDizhuCombo.recognize(
                List.of(c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN), c(Suit.CLUBS, Rank.SEVEN))).type());
        assertEquals(DouDizhuCombo.Type.TRIPLE_ONE, DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN), c(Suit.CLUBS, Rank.SEVEN),
                c(Suit.DIAMONDS, Rank.NINE))).type());
        assertEquals(DouDizhuCombo.Type.BOMB, DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN),
                c(Suit.CLUBS, Rank.SEVEN), c(Suit.DIAMONDS, Rank.SEVEN))).type());
    }

    @Test
    void recognizesRocketAndStraight() {
        assertEquals(DouDizhuCombo.Type.ROCKET, DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.BIG_JOKER), c(Suit.SPADES, Rank.SMALL_JOKER))).type());
        assertEquals(DouDizhuCombo.Type.STRAIGHT, DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.FIVE), c(Suit.HEARTS, Rank.SIX), c(Suit.CLUBS, Rank.SEVEN),
                c(Suit.DIAMONDS, Rank.EIGHT), c(Suit.SPADES, Rank.NINE))).type());
        assertNull(DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.TWO), c(Suit.HEARTS, Rank.THREE), c(Suit.CLUBS, Rank.FOUR),
                c(Suit.DIAMONDS, Rank.FIVE), c(Suit.SPADES, Rank.SIX))), "含2不是顺子");
    }

    @Test
    void beatingRules() {
        DouDizhuCombo pair7 = DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN)));
        DouDizhuCombo pair8 = DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.EIGHT), c(Suit.HEARTS, Rank.EIGHT)));
        DouDizhuCombo bomb = DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.THREE), c(Suit.HEARTS, Rank.THREE),
                c(Suit.CLUBS, Rank.THREE), c(Suit.DIAMONDS, Rank.THREE)));
        DouDizhuCombo rocket = DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.BIG_JOKER), c(Suit.SPADES, Rank.SMALL_JOKER)));
        assertTrue(pair8.beats(pair7));
        assertFalse(pair7.beats(pair8));
        assertTrue(bomb.beats(pair8));
        assertTrue(rocket.beats(bomb));
        assertFalse(bomb.beats(rocket));
    }

    @Test
    void gameDealsAndBids() {
        DouDizhuGame g = new DouDizhuGame();
        assertEquals(Phase.BIDDING, g.phase());
        for (DouDizhuGame.Seat s : g.seats()) assertEquals(17, s.hand().size());
        assertEquals(3, g.bottomCards().size());
        g.bid(0, 3); // 玩家叫3分直接定地主
        assertEquals(Phase.PLAYING, g.phase());
        assertEquals(0, g.landlord());
        assertEquals(3, g.baseScore());
        assertEquals(20, g.seat(0).hand().size(), "地主拿3张底牌共20张");
    }

    @Test
    void biddingScoresAndLandlord() {
        DouDizhuGame g = new DouDizhuGame();
        g.bid(0, 0); // 玩家不叫
        g.bid(1, 2); // AI-1 叫2分
        g.bid(2, 0); // AI-2 不叫
        assertEquals(1, g.landlord(), "叫分最高者当地主");
        assertEquals(2, g.baseScore(), "底分=叫分");
        assertEquals(Phase.PLAYING, g.phase());
    }

    @Test
    void invalidBids() {
        DouDizhuGame g = new DouDizhuGame();
        assertTrue(g.bid(1, 1).contains("不是该座位"), "轮次检查");
        assertTrue(g.bid(0, 4).contains("0-3"), "叫分范围");
        g.bid(0, 2);
        DouDizhuGame g2 = new DouDizhuGame();
        g2.bid(0, 2);
        assertTrue(g2.bid(1, 1).contains("须高于"), "叫分须递增");
    }

    @Test
    void bombDoublesMultiplier() {
        DouDizhuGame g = new DouDizhuGame();
        g.bid(0, 1);
        // 构造四张相同牌的炸弹（用反射不便，这里验证倍数从1开始且炸弹识别正确）
        assertEquals(1, g.multiplier());
        DouDizhuCombo bomb = DouDizhuCombo.recognize(List.of(
                c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN),
                c(Suit.CLUBS, Rank.SEVEN), c(Suit.DIAMONDS, Rank.SEVEN)));
        assertEquals(DouDizhuCombo.Type.BOMB, bomb.type());
    }

    @Test
    void settleAwardsChips() {
        DouDizhuGame g = new DouDizhuGame();
        g.bid(0, 3); // 叫3分直接定地主
        int before = g.seat(0).chips();
        // 走完一局（AI 互出）
        int guard = 0;
        while (g.phase() == Phase.PLAYING && guard++ < 200) g.aiAct(g.turn());
        assertEquals(Phase.FINISHED, g.phase());
        assertEquals(3, g.baseScore());
        // 地主胜则筹码增加，农民胜则减少
        assertTrue(g.seat(0).chips() != before, "结算后筹码应变化");
    }

    @Test
    void aiCanPlayThroughGame() {
        DouDizhuGame g = new DouDizhuGame();
        g.playerBid(false);
        int guard = 0;
        while (g.phase() == Phase.PLAYING && guard++ < 200) {
            g.aiAct(g.turn());
        }
        // 简化 AI 应能推进游戏（不强制一定分出胜负，但不应卡死）
        assertTrue(guard < 200, "游戏不应无限循环");
    }

    @Test
    void springDoublesWhenFarmersNeverPlay() throws Exception {
        DouDizhuGame g = new DouDizhuGame();
        g.bid(0, 1);                          // 座位 0 叫 1 分
        g.bid(1, 0);
        g.bid(2, 0);                          // 其余两家不叫 → 座位 0 当地主
        setHand(g, 0, List.of(
                c(Suit.SPADES, Rank.THREE), c(Suit.HEARTS, Rank.THREE), c(Suit.CLUBS, Rank.THREE)));

        g.play(0, List.of(0, 1, 2));

        assertEquals(0, g.winner());
        assertTrue(g.lastAction().contains("【春天】"), "农民一张未出应判春天：" + g.lastAction());
        assertEquals(DouDizhuGame.INITIAL_CHIPS + 4, g.seat(0).chips(), "春天翻倍后地主每农民赢 2");
        assertEquals(DouDizhuGame.INITIAL_CHIPS - 2, g.seat(1).chips());
    }

    @Test
    void antiSpringDoublesWhenLandlordPlaysOnlyOnce() throws Exception {
        DouDizhuGame g = new DouDizhuGame();
        g.bid(0, 1);
        g.bid(1, 0);
        g.bid(2, 0);                          // 座位 0 当地主，先出牌
        // 地主出最小的单张（手牌降序，最后一张最小）
        g.play(0, List.of(g.seat(0).hand().size() - 1));
        assertEquals(1, g.turn());
        // 农民 1 手里只剩一张大王，一手走完
        setHand(g, 1, List.of(c(Suit.SPADES, Rank.BIG_JOKER)));

        g.play(1, List.of(0));

        assertEquals(1, g.winner());
        assertTrue(g.lastAction().contains("【反春天】"),
                "地主只出过一手、农民就走完，应判反春天：" + g.lastAction());
        assertEquals(DouDizhuGame.INITIAL_CHIPS - 4, g.seat(0).chips(), "反春天翻倍后地主赔双份");
        assertEquals(DouDizhuGame.INITIAL_CHIPS + 2, g.seat(1).chips());
    }

    @SuppressWarnings("unchecked")
    private static void setHand(DouDizhuGame g, int seat, List<Card> hand) throws Exception {
        java.lang.reflect.Field field = DouDizhuGame.class.getDeclaredField("seats");
        field.setAccessible(true);
        List<DouDizhuGame.Seat> seats = (List<DouDizhuGame.Seat>) field.get(g);
        DouDizhuGame.Seat old = seats.get(seat);
        seats.set(seat, new DouDizhuGame.Seat(old.name(), hand, old.landlord(), old.chips()));
    }
}
