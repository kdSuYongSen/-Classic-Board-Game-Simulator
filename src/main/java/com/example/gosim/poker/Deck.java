package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 一副牌：默认 54 张（含大小王）。 */
public final class Deck {

    private final List<Card> cards = new ArrayList<>();

    public Deck() {
        this(true);
    }

    public Deck(boolean withJokers) {
        for (Suit suit : Suit.values()) {
            if (suit == Suit.JOKER) continue;
            for (Rank rank : Rank.values()) {
                if (rank.value() > 14) continue;
                cards.add(new Card(suit, rank));
            }
        }
        if (withJokers) {
            cards.add(new Card(Suit.JOKER, Rank.SMALL_JOKER));
            cards.add(new Card(Suit.JOKER, Rank.BIG_JOKER));
        }
    }

    /** 洗牌（可指定随机种子便于测试）。 */
    public Deck shuffle(long seed) {
        Collections.shuffle(cards, new java.util.Random(seed));
        return this;
    }

    public Deck shuffle() {
        Collections.shuffle(cards);
        return this;
    }

    /** 发 n 张牌。 */
    public List<Card> deal(int n) {
        if (n < 0 || n > cards.size()) {
            throw new IllegalArgumentException(I18n.t("poker.err.badDeal", n));
        }
        List<Card> out = new ArrayList<>(cards.subList(0, n));
        cards.subList(0, n).clear();
        return out;
    }

    public Card dealOne() {
        return deal(1).get(0);
    }

    public int size() { return cards.size(); }
    public List<Card> view() { return List.copyOf(cards); }
}
