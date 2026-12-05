package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

/** 扑克点数：2-14（11=J,12=Q,13=K,14=A），15=小王 16=大王。 */
public enum Rank {
    TWO(2, "2"), THREE(3, "3"), FOUR(4, "4"), FIVE(5, "5"),
    SIX(6, "6"), SEVEN(7, "7"), EIGHT(8, "8"), NINE(9, "9"), TEN(10, "10"),
    JACK(11, "J"), QUEEN(12, "Q"), KING(13, "K"), ACE(14, "A"),
    SMALL_JOKER(15, ""), BIG_JOKER(16, "");

    private final int value;
    private final String symbol;

    Rank(int value, String symbol) {
        this.value = value;
        this.symbol = symbol;
    }

    public int value() { return value; }

    /** 牌面文字：2-A 用通用符号，大小王取当前语言文案。 */
    public String label() {
        return switch (this) {
            case SMALL_JOKER -> I18n.t("poker.rank.SMALL_JOKER");
            case BIG_JOKER -> I18n.t("poker.rank.BIG_JOKER");
            default -> symbol;
        };
    }

    public static Rank of(int value) {
        for (Rank r : values()) if (r.value == value) return r;
        throw new IllegalArgumentException(I18n.t("poker.err.badRank", value));
    }
}
