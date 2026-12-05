package com.example.gosim.model;

import com.example.gosim.i18n.I18n;

/** 对弈方式，与规则模式（GameMode）正交。文案取自 play.* 资源键。 */
public enum PlayMode {
    SINGLE,
    DOUBLE,
    HUMAN_VS_AI,
    AI_VS_AI,
    SPECTATE;

    public String label() {
        return I18n.t("play." + name());
    }

    /** 该模式是否完全由 AI 控制双方。 */
    public boolean isAutomated() {
        return this == AI_VS_AI || this == SPECTATE;
    }
}
