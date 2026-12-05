package com.example.gosim.mahjong;

import java.util.List;

/**
 * 一组已亮出的牌（副露）。
 * <p>吃/碰各算一个面子；杠虽然四张，也只算一个面子，所以胡牌判定只关心
 * {@link #isMeld()} 的数量，不关心杠比碰多一张。</p>
 */
public record Meld(Type type, List<Tile> tiles) {

    public enum Type {
        /** 吃：顺子，只能吃上家。 */
        CHI,
        /** 碰：刻子。 */
        PON,
        /** 明杠：碰后补杠 / 直接杠别人打出的第四张。 */
        KONG_EXPOSED,
        /** 暗杠：自己手里四张。 */
        KONG_CONCEALED,
        /** 加杠：已经碰过，又摸到第四张。 */
        KONG_ADDED
    }

    public Meld {
        tiles = List.copyOf(tiles);
    }

    public static Meld chi(Tile a, Tile b, Tile c) {
        return new Meld(Type.CHI, List.of(a, b, c));
    }

    public static Meld pon(Tile tile) {
        return new Meld(Type.PON, List.of(tile, tile, tile));
    }

    public static Meld kong(Type type, Tile tile) {
        return new Meld(type, List.of(tile, tile, tile, tile));
    }

    public boolean isKong() {
        return type == Type.KONG_EXPOSED || type == Type.KONG_CONCEALED || type == Type.KONG_ADDED;
    }

    /** 是否算一个面子（吃/碰/杠都算）。 */
    public boolean isMeld() {
        return true;
    }

    /** 这组牌的主体牌（碰/杠的四张同牌、吃的中间张），用于日志与排序。 */
    public Tile mainTile() {
        return switch (type) {
            case CHI -> tiles.get(1);
            default -> tiles.get(0);
        };
    }

    public String display() {
        StringBuilder sb = new StringBuilder();
        for (Tile tile : tiles) {
            sb.append(tile.shortName());
        }
        return sb.toString();
    }
}
