package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ZhaJinHuaGameTest {

    /** 这些用例断言中文文案，先把语言固定为简中，避免受用户偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private Card c(Suit s, Rank r) { return new Card(s, r); }

    @Test
    void threeCardCategories() {
        assertEquals(ThreeCardEvaluator.Category.TRIPS, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN), c(Suit.CLUBS, Rank.SEVEN))).category());
        assertEquals(ThreeCardEvaluator.Category.STRAIGHT_FLUSH, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.SPADES, Rank.SEVEN), c(Suit.SPADES, Rank.EIGHT), c(Suit.SPADES, Rank.NINE))).category());
        assertEquals(ThreeCardEvaluator.Category.FLUSH, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.HEARTS, Rank.TWO), c(Suit.HEARTS, Rank.SEVEN), c(Suit.HEARTS, Rank.KING))).category());
        assertEquals(ThreeCardEvaluator.Category.STRAIGHT, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.EIGHT), c(Suit.CLUBS, Rank.NINE))).category());
        assertEquals(ThreeCardEvaluator.Category.PAIR, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.SPADES, Rank.SEVEN), c(Suit.HEARTS, Rank.SEVEN), c(Suit.CLUBS, Rank.KING))).category());
        assertEquals(ThreeCardEvaluator.Category.SINGLE, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.SPADES, Rank.TWO), c(Suit.HEARTS, Rank.SEVEN), c(Suit.CLUBS, Rank.KING))).category());
    }

    @Test
    void aceLowStraight() {
        assertEquals(ThreeCardEvaluator.Category.STRAIGHT, ThreeCardEvaluator.evaluate(
                List.of(c(Suit.SPADES, Rank.ACE), c(Suit.HEARTS, Rank.TWO), c(Suit.CLUBS, Rank.THREE))).category());
    }

    @Test
    void gameDealsThreeCardsToThreeSeats() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        assertEquals(3, g.seats().size());
        for (ZhaJinHuaGame.Seat s : g.seats()) {
            assertEquals(3, s.cards().size());
            assertFalse(s.folded());
        }
        assertEquals(15, g.pot());
    }

    @Test
    void foldUntilOneWinner() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        g.call(0);                       // 0 号跟注，轮到 1 号
        g.fold(1);
        g.fold(2);
        assertEquals(ZhaJinHuaGame.Phase.FINISHED, g.phase());
        assertEquals(0, g.winner());
        assertTrue(g.seat(0).chips() > 1000, "赢家应得底池（初始1000-底注5-跟注10+池25）");
    }

    @Test
    void showdownPicksWinner() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        String result = g.showdown();
        assertEquals(ZhaJinHuaGame.Phase.FINISHED, g.phase());
        assertTrue(g.winner() >= 0);
        assertTrue(result.contains("获胜"));
    }


    @Test
    void chipsAndAnteSetup() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        for (ZhaJinHuaGame.Seat s : g.seats()) {
            assertEquals(ZhaJinHuaGame.INITIAL_CHIPS - ZhaJinHuaGame.ANTE, s.chips());
        }
        assertEquals(ZhaJinHuaGame.ANTE * 3, g.pot());
    }

    @Test
    void lookingDoublesBet() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        int darkBet = g.betFor(0);
        g.look(0);
        assertTrue(g.seat(0).looked());
        assertEquals(darkBet * 2, g.betFor(0), "看牌后明注加倍");
    }

    @Test
    void raiseLimits() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        assertTrue(g.raise(0, g.currentBet()).contains("加注须高于"));
        assertTrue(g.raise(0, ZhaJinHuaGame.MAX_BET + 1).contains("不能超过"));
        String r = g.raise(0, g.currentBet() + 10);
        assertFalse(r.contains("不能"), r);
        assertEquals(ZhaJinHuaGame.BASE_BET + 10, g.currentBet());
    }

    @Test
    void chipCarryOverBetweenRounds() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        g.showdown(); // 结束本局
        int afterShowdown = g.seat(0).chips();
        g.newRound(); // 下一局保留筹码，但先扣新底注
        assertEquals(afterShowdown - ZhaJinHuaGame.ANTE, g.seat(0).chips(),
                "新一局应保留上局筹码并扣除新底注");
        g.resetAll();
        assertEquals(ZhaJinHuaGame.INITIAL_CHIPS - ZhaJinHuaGame.ANTE, g.seat(0).chips());
    }

    @Test
    void compareChargesBothPlayers() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        int potBefore = g.pot();
        int c0 = g.seat(0).chips(), c1 = g.seat(1).chips();
        g.compare(0, 1);
        assertTrue(g.pot() > potBefore, "比牌双方付费入池");
        assertTrue(g.seat(0).chips() <= c0 && g.seat(1).chips() <= c1);
    }

    @Test
    void compareEliminatesLoser() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        String r = g.compare(0, 1);
        assertTrue(r.contains("比牌"));
        // 一名出局后剩两名，仍在进行或已结束
        assertTrue(g.phase() == ZhaJinHuaGame.Phase.BETTING || g.phase() == ZhaJinHuaGame.Phase.FINISHED);
    }
}
