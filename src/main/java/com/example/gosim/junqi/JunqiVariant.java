package com.example.gosim.junqi;

import com.example.gosim.i18n.I18n;

/** 军棋玩法变体。文案取自 junqi.mode.* 与 variant.junqi.* 资源键。 */
public enum JunqiVariant {
    FANQI,
    OPEN,
    SETUP;

    public String label() { return I18n.t("junqi.mode." + name()); }
    public String description() { return I18n.t("variant.junqi." + name() + ".desc"); }

    public JunqiGame.Mode mode() {
        return switch (this) {
            case FANQI -> JunqiGame.Mode.FANQI;
            case OPEN -> JunqiGame.Mode.OPEN;
            case SETUP -> JunqiGame.Mode.SETUP;
        };
    }
}
