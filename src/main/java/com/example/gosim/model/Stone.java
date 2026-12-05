package com.example.gosim.model;

import com.example.gosim.i18n.I18n;

/** 棋子颜色。Empty 仅表示空点，不参与落子。 */
public enum Stone {
    EMPTY("·"),
    BLACK("●"),
    WHITE("○");

    private final String symbol;

    Stone(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return symbol;
    }

    public Stone opposite() {
        return switch (this) {
            case BLACK -> WHITE;
            case WHITE -> BLACK;
            case EMPTY -> EMPTY;
        };
    }

    /** 棋子称呼取自 stone.* 资源键（键名小写，与既有 stone.black 保持一致）。 */
    public String displayName() {
        return I18n.t("stone." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
