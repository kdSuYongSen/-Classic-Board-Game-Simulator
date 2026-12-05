package com.example.gosim.poker;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 拖拉机（连对）与飞机带翅膀牌型测试。 */
class TractorTest {

    private Card c(Suit s, Rank r) { return new Card(s, r); }

    private List<Card> pairs(int... ranks) {
        Suit[] suits = {Suit.SPADES, Suit.HEARTS};
        List<Card> out = new ArrayList<>();
        for (int r : ranks) for (Suit s : suits) out.add(c(s, Rank.of(r)));
        return out;
    }

    @Test
    void recognizesTractor() {
        DouDizhuCombo tractor = DouDizhuCombo.recognize(pairs(7, 8, 9));
        assertNotNull(tractor);
        assertEquals(DouDizhuCombo.Type.DOUBLE_STRAIGHT, tractor.type());
        assertEquals(3, tractor.length(), "3连对");
        assertEquals(9, tractor.mainRank());
    }

    @Test
    void tractorCannotContainTwoOrJokers() {
        // 含2的连对非法
        assertNull(DouDizhuCombo.recognize(pairs(13, 14, 2)));
        // 含王的连对非法
        List<Card> withJoker = new ArrayList<>(pairs(7, 8));
        withJoker.add(c(Suit.SPADES, Rank.BIG_JOKER));
        withJoker.add(c(Suit.HEARTS, Rank.BIG_JOKER));
        assertNull(DouDizhuCombo.recognize(withJoker));
    }

    @Test
    void tractorBeatsComparison() {
        DouDizhuCombo low = DouDizhuCombo.recognize(pairs(7, 8, 9));
        DouDizhuCombo high = DouDizhuCombo.recognize(pairs(9, 10, 11));
        DouDizhuCombo longer = DouDizhuCombo.recognize(pairs(6, 7, 8, 9));
        assertTrue(high.beats(low), "同长度大牌胜");
        assertFalse(low.beats(high));
        assertFalse(longer.beats(low), "长度不同不能压制");
    }

    @Test
    void planeWithSinglesAndPairs() {
        // 飞机带单：333444 + 5 6
        List<Card> planeSingle = new ArrayList<>();
        for (int r = 3; r <= 4; r++) for (Suit s : new Suit[]{Suit.SPADES, Suit.HEARTS, Suit.CLUBS}) planeSingle.add(c(s, Rank.of(r)));
        planeSingle.add(c(Suit.SPADES, Rank.FIVE));
        planeSingle.add(c(Suit.HEARTS, Rank.SIX));
        DouDizhuCombo ps = DouDizhuCombo.recognize(planeSingle);
        assertNotNull(ps, "飞机带单应识别");
        assertEquals(DouDizhuCombo.Type.PLANE_ONE, ps.type());
        assertEquals(2, ps.length());

        // 飞机带对：333444 + 55 66
        List<Card> planePair = new ArrayList<>(planeSingle.subList(0, 6));
        planePair.add(c(Suit.SPADES, Rank.FIVE)); planePair.add(c(Suit.HEARTS, Rank.FIVE));
        planePair.add(c(Suit.SPADES, Rank.SIX)); planePair.add(c(Suit.HEARTS, Rank.SIX));
        DouDizhuCombo pp = DouDizhuCombo.recognize(planePair);
        assertNotNull(pp, "飞机带对应识别");
        assertEquals(DouDizhuCombo.Type.PLANE_TWO, pp.type());
        assertEquals(2, pp.length());
    }

    @Test
    void planeCannotContainTwo() {
        // 主体三张含2的飞机非法
        List<Card> bad = new ArrayList<>();
        for (Suit s : new Suit[]{Suit.SPADES, Suit.HEARTS, Suit.CLUBS}) {
            bad.add(c(s, Rank.ACE));
            bad.add(c(s, Rank.TWO));
        }
        assertNull(DouDizhuCombo.recognize(bad));
    }
}
