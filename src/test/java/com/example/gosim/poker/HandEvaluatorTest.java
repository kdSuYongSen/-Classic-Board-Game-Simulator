package com.example.gosim.poker;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HandEvaluatorTest {

    private HandEvaluator.HandScore eval(String... spec) {
        List<Card> cards = java.util.Arrays.stream(spec).map(this::card).toList();
        return HandEvaluator.evaluate5(cards);
    }

    private Card card(String s) {
        Suit suit = switch (s.charAt(0)) {
            case '♠' -> Suit.SPADES; case '♥' -> Suit.HEARTS;
            case '♣' -> Suit.CLUBS; case '♦' -> Suit.DIAMONDS;
            default -> throw new IllegalArgumentException(s);
        };
        String r = s.substring(1);
        Rank rank = switch (r) {
            case "A" -> Rank.ACE; case "K" -> Rank.KING; case "Q" -> Rank.QUEEN;
            case "J" -> Rank.JACK; default -> Rank.of(Integer.parseInt(r));
        };
        return new Card(suit, rank);
    }

    @Test
    void detectsRoyalFlush() {
        assertEquals(HandEvaluator.Category.ROYAL_FLUSH,
                eval("♠10", "♠J", "♠Q", "♠K", "♠A").category());
    }

    @Test
    void detectsStraightFlushAndAceLowStraight() {
        assertEquals(HandEvaluator.Category.STRAIGHT_FLUSH,
                eval("♥9", "♥10", "♥J", "♥Q", "♥K").category());
        // A2345 同花 = 同花顺（A 当 1）
        assertEquals(HandEvaluator.Category.STRAIGHT_FLUSH,
                eval("♣A", "♣2", "♣3", "♣4", "♣5").category());
    }

    @Test
    void detectsFourOfAKindAndFullHouse() {
        assertEquals(HandEvaluator.Category.FOUR_OF_A_KIND,
                eval("♠7", "♥7", "♣7", "♦7", "♠K").category());
        assertEquals(HandEvaluator.Category.FULL_HOUSE,
                eval("♠7", "♥7", "♣7", "♦K", "♠K").category());
    }

    @Test
    void detectsFlushStraightTripsPairs() {
        assertEquals(HandEvaluator.Category.FLUSH, eval("♠2", "♠5", "♠9", "♠J", "♠K").category());
        assertEquals(HandEvaluator.Category.STRAIGHT, eval("♠9", "♥10", "♣J", "♦Q", "♠K").category());
        assertEquals(HandEvaluator.Category.THREE_OF_A_KIND, eval("♠5", "♥5", "♣5", "♦K", "♠9").category());
        assertEquals(HandEvaluator.Category.TWO_PAIR, eval("♠5", "♥5", "♣K", "♦K", "♠9").category());
        assertEquals(HandEvaluator.Category.PAIR, eval("♠5", "♥5", "♣K", "♦Q", "♠9").category());
        assertEquals(HandEvaluator.Category.HIGH_CARD, eval("♠2", "♥5", "♣9", "♦J", "♠K").category());
    }

    @Test
    void comparisonWorks() {
        assertTrue(eval("♠A", "♠K", "♠Q", "♠J", "♠10").compareTo(
                eval("♥9", "♥8", "♥7", "♥6", "♥5")) > 0);
        assertTrue(eval("♠5", "♥5", "♣5", "♦K", "♠9").compareTo(
                eval("♠4", "♥4", "♣4", "♦A", "♠K")) > 0);
    }

    @Test
    void evaluate7PicksBestFive() {
        List<Card> seven = List.of(card("♠A"), card("♠K"), card("♠Q"), card("♠J"),
                card("♠10"), card("♥2"), card("♣3"));
        assertEquals(HandEvaluator.Category.ROYAL_FLUSH, HandEvaluator.evaluate7(seven).category());
    }
}
