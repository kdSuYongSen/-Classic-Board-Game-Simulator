package com.example.gosim.mahjong;

import com.example.gosim.i18n.I18n;

/**
 * 一张麻将牌：花色 + 点数。字牌点数固定为 1，只有花色有意义。
 * <p>牌种共 {@link #KINDS} 种（万/筒/条各 1-9 + 东南西北中发白），
 * 每种 4 张，整副 {@link #TILES_IN_SET} 张。牌面文案取自
 * {@code mahjong.suit.*} 与 {@code mahjong.honor.*}，不在此处写死语言。</p>
 */
public record Tile(Suit suit, int rank) implements Comparable<Tile> {

    /** 牌种数：34。 */
    public static final int KINDS = 34;
    /** 整副牌张数：136。 */
    public static final int TILES_IN_SET = KINDS * 4;

    /** 花色：三种数牌 + 七种字牌。 */
    public enum Suit {
        WAN(false), TONG(false), TIAO(false),
        EAST(true), SOUTH(true), WEST(true), NORTH(true),
        RED(true), GREEN(true), WHITE(true);

        private final boolean honor;

        Suit(boolean honor) {
            this.honor = honor;
        }

        public boolean honor() {
            return honor;
        }

        /** 数牌：万/筒/条；字牌：东/南/西/北/中/发/白。 */
        public String label() {
            return honor ? I18n.t("mahjong.honor." + name()) : I18n.t("mahjong.suit." + name());
        }
    }

    public Tile {
        if (suit == null) {
            throw new IllegalArgumentException("suit");
        }
        if (suit.honor()) {
            rank = 1;
        } else if (rank < 1 || rank > 9) {
            throw new IllegalArgumentException("rank " + rank);
        }
    }

    /** 牌种索引：0-8 万，9-17 筒，18-26 条，27-33 字牌。 */
    public int kind() {
        return suit.honor() ? 27 + suit.ordinal() - Suit.EAST.ordinal()
                : suit.ordinal() * 9 + rank - 1;
    }

    /** 由牌种索引还原一张牌。 */
    public static Tile ofKind(int kind) {
        if (kind < 0 || kind >= KINDS) {
            throw new IllegalArgumentException("kind " + kind);
        }
        if (kind < 27) {
            return new Tile(Suit.values()[kind / 9], kind % 9 + 1);
        }
        return new Tile(Suit.values()[Suit.EAST.ordinal() + (kind - 27)], 1);
    }

    public boolean honor() {
        return suit.honor();
    }

    /** 是否为幺九牌（数牌 1/9 或字牌）。 */
    public boolean terminalOrHonor() {
        return honor() || rank == 1 || rank == 9;
    }

    /** 语言相关的牌面名称，如「五万」「东」。日志与提示用；牌桌绘制用 {@link #shortName()}。 */
    public String display() {
        return honor() ? suit.label() : I18n.t("mahjong.tileName", rank, suit.label());
    }

    /** 与语言无关的短名，用于自绘牌面（数字 + 花色字）。 */
    public String shortName() {
        return honor() ? suit.label() : rank + suit.label();
    }

    @Override
    public int compareTo(Tile other) {
        return Integer.compare(kind(), other.kind());
    }
}
