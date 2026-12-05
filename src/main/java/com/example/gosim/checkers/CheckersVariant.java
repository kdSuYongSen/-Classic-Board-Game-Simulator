package com.example.gosim.checkers;

import com.example.gosim.i18n.I18n;

/** 跳棋玩法变体。文案取自 game.* 与 variant.checkers.* 资源键。 */
public enum CheckersVariant {
    CHINESE,
    INTERNATIONAL;

    public String label() { return I18n.t(this == CHINESE ? "game.CHECKERS.label" : "game.INTERNATIONAL_CHECKERS.label"); }
    public String description() { return I18n.t("variant.checkers." + name() + ".desc"); }
}
