package com.example.gosim.junqi;

import com.example.gosim.i18n.I18n;

/**
 * 军棋兵种：25 子（每方）。rank 用于大小比较，特殊子单独处理。
 * 文案取自 junqi.kind.*（全名）与 junqi.short.*（棋子上的短标）。
 */
public enum JunqiKind {
    COMMANDER(9),
    GENERAL(8),
    DIVISION(7),
    BRIGADE(6),
    REGIMENT(5),
    BATTALION(4),
    COMPANY(3),
    PLATOON(2),
    ENGINEER(1),
    LANDMINE(0),
    BOMB(-1),
    FLAG(-2);

    private final int rank;

    JunqiKind(int rank) {
        this.rank = rank;
    }

    public int rank() { return rank; }

    /** 兵种全名（日志用）。 */
    public String label() { return I18n.t("junqi.kind." + name()); }

    /** 棋子上的短标：中文为单字，其他语言用等级数字 / 首字母。 */
    public String shortName() { return I18n.t("junqi.short." + name()); }

    public boolean movable() {
        return this != LANDMINE && this != FLAG;
    }

    public boolean isSpecial() {
        return this == LANDMINE || this == BOMB || this == FLAG;
    }

    /** 每方该兵种的数量。 */
    public int countPerSide() {
        return switch (this) {
            case DIVISION, BRIGADE, REGIMENT, BATTALION -> 2;
            case COMPANY, PLATOON, ENGINEER, LANDMINE -> 3;
            case BOMB -> 2;
            case COMMANDER, GENERAL, FLAG -> 1;
        };
    }

    /** 生成一方的全部 25 枚棋子兵种列表。 */
    public static java.util.List<JunqiKind> fullSet() {
        java.util.List<JunqiKind> out = new java.util.ArrayList<>();
        for (JunqiKind k : values()) {
            for (int i = 0; i < k.countPerSide(); i++) out.add(k);
        }
        return out;
    }
}
