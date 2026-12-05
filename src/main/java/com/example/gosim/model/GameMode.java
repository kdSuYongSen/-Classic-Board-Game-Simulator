package com.example.gosim.model;

import com.example.gosim.i18n.I18n;

/** 支持的三种玩法。文案统一取自 rule.* 资源键，枚举本身不保存语言串。 */
public enum GameMode {
    GOMOKU,
    CAPTURE,
    TERRITORY;

    public String label() {
        return I18n.t("rule." + name());
    }

    public String description() {
        return I18n.t("rule." + name() + ".desc");
    }
}
