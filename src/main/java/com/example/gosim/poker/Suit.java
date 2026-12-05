package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

/** 扑克花色。JOKER 用于大小王（无实体花色）。名称取自 poker.suit.* 资源键。 */
public enum Suit {
    SPADES("♠", true),
    HEARTS("♥", false),
    CLUBS("♣", true),
    DIAMONDS("♦", false),
    JOKER("★", false);

    private final String symbol;
    private final boolean black;

    Suit(String symbol, boolean black) {
        this.symbol = symbol;
        this.black = black;
    }

    public String symbol() { return symbol; }
    public String displayName() { return I18n.t("poker.suit." + name()); }
    public boolean isBlack() { return black; }
}
