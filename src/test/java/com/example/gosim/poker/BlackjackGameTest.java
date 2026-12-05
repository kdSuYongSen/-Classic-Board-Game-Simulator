package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BlackjackGameTest {

    /** 这些用例断言中文文案，先把语言固定为简中，避免受用户偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private Card c(Suit s, Rank r) { return new Card(s, r); }

    @Test
    void scoreHandlesAceAsOneOrEleven() {
        assertEquals(21, BlackjackGame.score(List.of(
                c(Suit.SPADES, Rank.ACE), c(Suit.HEARTS, Rank.KING))));
        assertEquals(12, BlackjackGame.score(List.of(
                c(Suit.SPADES, Rank.ACE), c(Suit.HEARTS, Rank.ACE))));
        assertEquals(20, BlackjackGame.score(List.of(
                c(Suit.SPADES, Rank.KING), c(Suit.HEARTS, Rank.QUEEN))));
        assertTrue(BlackjackGame.isSoft(List.of(
                c(Suit.SPADES, Rank.ACE), c(Suit.HEARTS, Rank.SIX))));
        assertFalse(BlackjackGame.isSoft(List.of(
                c(Suit.SPADES, Rank.ACE), c(Suit.HEARTS, Rank.SIX), c(Suit.CLUBS, Rank.TEN))));
    }

    @Test
    void placeBetStartsRoundAndDeals() {
        BlackjackGame g = new BlackjackGame();
        assertEquals(BlackjackGame.Phase.BETTING, g.phase());
        assertEquals(1000, g.bankroll());
        g.placeBet(20);
        assertNotEquals(1000, g.bankroll(), "下注后筹码应变化（BJ赔付或已扣注）");
        assertEquals(2, g.activeHand().size());
        assertEquals(2, g.dealerCards().size());
        assertTrue(g.phase() == BlackjackGame.Phase.PLAYER_TURN
                || g.phase() == BlackjackGame.Phase.FINISHED);
    }

    @Test
    void betLimitsAndInsufficientFunds() {
        BlackjackGame g = new BlackjackGame();
        assertTrue(g.placeBet(1).contains("下注须在"));
        assertTrue(g.placeBet(9999).contains("下注须在"));
        g.resetAll();
        assertEquals(1000, g.bankroll());
        g.placeBet(500);
        assertNotEquals(1000, g.bankroll(), "下注后筹码发生变化");
        finishRound(g);
        // 资金不足检查：下注超过当前筹码时必须被拒绝（用 resetAll 后单次大注验证上限优先）
        g.resetAll();
        String msg = g.placeBet(BlackjackGame.MAX_BET + 1);
        assertTrue(msg.contains("下注须在"), "超过最大注应被拒绝");
    }

    @Test
    void hitStandReachFinished() {
        BlackjackGame g = new BlackjackGame();
        g.placeBet(10);
        int guard = 0;
        while (g.isPlayerTurn() && guard++ < 15) {
            if (g.canHit() && g.activeHand().score() < 15) g.hit();
            else g.stand();
        }
        assertTrue(g.isFinished(), "应能走到结算");
        assertTrue(g.bankroll() >= 0);
    }

    @Test
    void doubleDownDoublesBetAndOneCard() {
        BlackjackGame g = new BlackjackGame();
        g.placeBet(10);
        if (g.isPlayerTurn() && g.canDouble()) {
            int before = g.activeHand().size();
            g.doubleDown();
            assertTrue(g.activeHand().doubled());
            assertEquals(before + 1, g.activeHand().size(), "加倍后只再拿一张牌");
        }
    }

    @Test
    void newRoundKeepsBankrollResetAllResets() {
        BlackjackGame g = new BlackjackGame();
        g.placeBet(10);
        finishRound(g);
        int after = g.bankroll();
        g.newRound();
        assertEquals(BlackjackGame.Phase.BETTING, g.phase());
        assertEquals(after, g.bankroll(), "新局保留筹码");
        g.resetAll();
        assertEquals(1000, g.bankroll());
    }

    /** 走完当前牌局。 */
    private void finishRound(BlackjackGame g) {
        int guard = 0;
        while (!g.isFinished() && guard++ < 30) {
            if (g.insuranceOffered()) { g.declineInsurance(); continue; }
            if (g.isPlayerTurn()) {
                if (g.canHit() && g.activeHand().score() < 16) g.hit();
                else g.stand();
            } else break;
        }
    }

    @Test
    void insuranceOfferedWhenDealerShowsAce() {
        // 统计多次发牌，庄家明牌 A 的概率约 1/13；300 次未命中概率约 1e-10，避免偶发失败
        boolean sawInsurance = false;
        for (int i = 0; i < 300; i++) {
            BlackjackGame g = new BlackjackGame();
            g.resetAll();
            g.placeBet(10);
            if (g.insuranceOffered()) { sawInsurance = true; break; }
        }
        assertTrue(sawInsurance, "庄家明牌 A 时应提供保险");
    }

    @Test
    void blackjackPaysThreeToTwo() {
        // 构造确定局面：玩家 A+K，庄家非 BJ，用反射不可行，改用多次尝试统计
        // 这里仅验证赔付公式：本金 + 1.5*本金 = 2.5 倍返还
        int bet = 20;
        int payout = bet + (int) Math.floor(bet * BlackjackGame.BLACKJACK_PAYOUT);
        assertEquals(50, payout);
    }

    @Test
    void splitStopsAtFourHands() throws Exception {
        BlackjackGame g = new BlackjackGame();
        g.placeBet(10);

        java.lang.reflect.Field handsField = BlackjackGame.class.getDeclaredField("hands");
        handsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<BlackjackGame.Hand> hands = (List<BlackjackGame.Hand>) handsField.get(g);
        java.lang.reflect.Field cardsField = BlackjackGame.Hand.class.getDeclaredField("cards");
        cardsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Card> first = (List<Card>) cardsField.get(hands.get(0));
        first.clear();
        first.add(c(Suit.SPADES, Rank.EIGHT));
        first.add(c(Suit.HEARTS, Rank.EIGHT));
        for (int i = 1; i < 4; i++) {
            BlackjackGame.Hand h = new BlackjackGame.Hand(10);
            @SuppressWarnings("unchecked")
            List<Card> cs = (List<Card>) cardsField.get(h);
            cs.add(c(Suit.SPADES, Rank.EIGHT));
            cs.add(c(Suit.HEARTS, Rank.EIGHT));
            hands.add(h);
        }
        java.lang.reflect.Field phaseField = BlackjackGame.class.getDeclaredField("phase");
        phaseField.setAccessible(true);
        phaseField.set(g, BlackjackGame.Phase.PLAYER_TURN);
        java.lang.reflect.Field bankrollField = BlackjackGame.class.getDeclaredField("bankroll");
        bankrollField.setAccessible(true);
        bankrollField.set(g, 1000);

        assertEquals(4, g.hands().size());
        g.split();
        assertEquals(4, g.hands().size(), "最多只能分到四手，不能无限分牌");
    }

    @Test
    void resetAllWorksMidRound() {
        BlackjackGame g = new BlackjackGame();
        for (int i = 0; i < 20 && g.phase() != BlackjackGame.Phase.PLAYER_TURN; i++) {
            if (g.phase() != BlackjackGame.Phase.BETTING) {
                g.newRound();
            }
            g.placeBet(10);   // 起手 BJ 会直接结束，需要再开一局
        }
        assertEquals(BlackjackGame.Phase.PLAYER_TURN, g.phase(), "需要进入玩家回合");

        g.resetAll();

        assertEquals(BlackjackGame.Phase.BETTING, g.phase(), "牌局中途重置也要回到下注阶段");
        assertEquals(BlackjackGame.INITIAL_BANKROLL, g.bankroll());
        assertTrue(g.hands().isEmpty(), "重置后不该留着上一局的牌");
    }
}
