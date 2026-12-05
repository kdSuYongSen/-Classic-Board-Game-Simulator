package com.example.gosim.poker;

/** 一张扑克牌：花色 + 点数。王牌花色为 JOKER。 */
public record Card(Suit suit, Rank rank) {
    public boolean isJoker() {
        return suit == Suit.JOKER;
    }

    public String display() {
        return isJoker() ? rank.label() : suit.symbol() + rank.label();
    }

    @Override
    public String toString() {
        return display();
    }
}
