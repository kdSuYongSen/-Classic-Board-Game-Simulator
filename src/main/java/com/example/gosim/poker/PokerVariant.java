package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

/** 扑克玩法变体。文案取自 game.*.label 与 variant.poker.* 资源键（后者不带 .desc 后缀）。 */
public enum PokerVariant {
    BLACKJACK,
    ZHAJINHUA,
    DOUDIZHU,
    TEXAS_HOLDEM;

    public String label() { return I18n.t("game." + name() + ".label"); }
    public String description() { return I18n.t("variant.poker." + name()); }  // 键无 .desc 后缀
}
