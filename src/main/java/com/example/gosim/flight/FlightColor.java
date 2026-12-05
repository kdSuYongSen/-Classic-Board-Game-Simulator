package com.example.gosim.flight;

import com.example.gosim.i18n.I18n;

/** 飞行棋四方颜色。 */
public enum FlightColor {
    RED(0), YELLOW(13), BLUE(26), GREEN(39);

    private final int startOffset; // 环形航线起点 (0-51)

    FlightColor(int startOffset) {
        this.startOffset = startOffset;
    }

    /** 颜色称呼取自 flight.color.* 资源键。 */
    public String label() { return I18n.t("flight.color." + name()); }
    public int startOffset() { return startOffset; }

    public FlightColor next() {
        return switch (this) {
            case RED -> YELLOW;
            case YELLOW -> BLUE;
            case BLUE -> GREEN;
            case GREEN -> RED;
        };
    }
}
