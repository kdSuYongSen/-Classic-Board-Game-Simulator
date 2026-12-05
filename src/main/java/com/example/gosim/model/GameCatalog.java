package com.example.gosim.model;

import com.example.gosim.i18n.I18n;

/**
 * 游戏选择器目录：列出开始游戏时可供选择的所有棋牌。
 * 可开始的游戏关联到现有规则（GameMode）；未实现的游戏仅作占位提示。
 * 注意：国际象棋/中国象棋目前复用『目数』规则，尚无各自兵种走法。
 * <p>枚举只保存结构信息，名称与说明一律取自 {@code game.<ENUM>.label/.desc} 资源键，
 * 因此这里不再出现任何语言串。</p>
 */
public enum GameCatalog {
    // 扑克牌总入口：点它先进入二级菜单选具体玩法（见 PokerChooserDialog）
    POKER(true, null, "🃏"),

    // 军棋总入口：点它先进入二级菜单选翻棋/明棋/布阵
    JUNQI(true, null, "🎖"),

    // 军棋三种玩法（专用规则引擎）
    JUNQI_FANQI(true, null, "🎖", null, com.example.gosim.junqi.JunqiVariant.FANQI),
    JUNQI_OPEN(true, null, "🎖", null, com.example.gosim.junqi.JunqiVariant.OPEN),
    JUNQI_SETUP(true, null, "🎖", null, com.example.gosim.junqi.JunqiVariant.SETUP),

    // 主流扑克玩法（专用规则引擎）
    BLACKJACK(true, null, "♠", com.example.gosim.poker.PokerVariant.BLACKJACK),
    ZHAJINHUA(true, null, "♥", com.example.gosim.poker.PokerVariant.ZHAJINHUA),
    DOUDIZHU(true, null, "♣", com.example.gosim.poker.PokerVariant.DOUDIZHU),
    TEXAS_HOLDEM(true, null, "♦", com.example.gosim.poker.PokerVariant.TEXAS_HOLDEM),
    SOLITAIRE(true, null, "🂡"),
    // 跳棋总入口：点它先进入二级菜单选中国跳棋/国际跳棋
    CHECKERS_HUB(true, null, "🔴"),
    CHECKERS(true, null, "🔴", null, null, com.example.gosim.checkers.CheckersVariant.CHINESE),
    SHOGI(false, null, "♜"),
    INTERNATIONAL_CHECKERS(true, null, "⚫", null, null, com.example.gosim.checkers.CheckersVariant.INTERNATIONAL),
    OTHELLO(false, null, "◑"),
    TIC_TAC_TOE(true, null, "✖"),
    MAHJONG(true, null, "🀄"),
    // 围棋类总入口：点它先进入二级菜单选目数/五子棋/吃子
    WEIQI(true, null, "⚫"),
    GO(true, GameMode.TERRITORY, "⚫"),
    // 象棋总入口：点它先进入二级菜单选国际象棋/中国象棋
    CHESS_HUB(true, null, "♞"),
    CHESS(true, GameMode.TERRITORY, "♞"),
    XIANGQI(true, GameMode.TERRITORY, "♟"),
    AEROPLANE_CHESS(true, null, "✈", null, null, null, true),

    // 额外：项目已实现但不在用户清单中的两项，提供可用入口
    GOMOKU(true, GameMode.GOMOKU, "⚪"),
    CAPTURE(true, GameMode.CAPTURE, "⚫");

    private final boolean implemented;
    private final GameMode mode;
    private final String icon;
    private final com.example.gosim.poker.PokerVariant pokerVariant;
    private final com.example.gosim.junqi.JunqiVariant junqiVariant;
    private final com.example.gosim.checkers.CheckersVariant checkersVariant;
    private final boolean flight;

    GameCatalog(boolean implemented, GameMode mode, String icon) {
        this(implemented, mode, icon, null, null, null, false);
    }

    GameCatalog(boolean implemented, GameMode mode, String icon,
                com.example.gosim.poker.PokerVariant pokerVariant) {
        this(implemented, mode, icon, pokerVariant, null, null, false);
    }

    GameCatalog(boolean implemented, GameMode mode, String icon,
                com.example.gosim.poker.PokerVariant pokerVariant,
                com.example.gosim.junqi.JunqiVariant junqiVariant) {
        this(implemented, mode, icon, pokerVariant, junqiVariant, null, false);
    }

    GameCatalog(boolean implemented, GameMode mode, String icon,
                com.example.gosim.poker.PokerVariant pokerVariant,
                com.example.gosim.junqi.JunqiVariant junqiVariant,
                com.example.gosim.checkers.CheckersVariant checkersVariant) {
        this(implemented, mode, icon, pokerVariant, junqiVariant, checkersVariant, false);
    }

    GameCatalog(boolean implemented, GameMode mode, String icon,
                com.example.gosim.poker.PokerVariant pokerVariant,
                com.example.gosim.junqi.JunqiVariant junqiVariant,
                com.example.gosim.checkers.CheckersVariant checkersVariant, boolean flight) {
        this.implemented = implemented;
        this.mode = mode;
        this.icon = icon;
        this.pokerVariant = pokerVariant;
        this.junqiVariant = junqiVariant;
        this.checkersVariant = checkersVariant;
        this.flight = flight;
    }

    public String label() {
        return I18n.t("game." + name() + ".label");
    }

    public String description() {
        return I18n.t("game." + name() + ".desc");
    }

    public boolean implemented() {
        return implemented;
    }

    public GameMode mode() {
        return mode;
    }

    public String icon() {
        return icon;
    }

    /** 选择后展示给用户的状态文案。 */
    public String statusText() {
        return implemented ? I18n.t("chooser.ready") : I18n.t("chooser.soon");
    }

    /** 是否为使用专用规则引擎的棋类（国际象棋 / 中国象棋）。 */
    public boolean isDedicatedChess() {
        return this == CHESS || this == XIANGQI;
    }

    /** 是否为「扑克牌」总入口（点它先选具体玩法，不直接开局）。 */
    public boolean isPokerCategory() {
        return this == POKER;
    }

    /** 是否为「围棋」总入口（点它先选具体棋盘玩法，不直接开局）。 */
    public boolean isWeiqiCategory() {
        return this == WEIQI;
    }

    /** 是否属于围棋家族：共用棋盘引擎的目数/五子棋/吃子。 */
    public boolean isGoFamily() {
        return this == GO || this == GOMOKU || this == CAPTURE;
    }

    /** 是否为扑克玩法。 */
    public boolean isPoker() {
        return pokerVariant != null;
    }

    /** 是否为井字棋（专用规则引擎 + AI）。 */
    public boolean isTicTacToe() {
        return this == TIC_TAC_TOE;
    }

    /** 是否为接龙（单人纸牌，有自己的规则引擎与面板）。 */
    public boolean isSolitaire() {
        return this == SOLITAIRE;
    }

    /** 是否为麻将（四人单机，玩家对三个 AI）。 */
    public boolean isMahjong() {
        return this == MAHJONG;
    }

    /** 对应的扑克玩法；非扑克返回 null。 */
    public com.example.gosim.poker.PokerVariant pokerVariant() {
        return pokerVariant;
    }

    /** 是否为「军棋」总入口（翻棋/明棋/布阵放在二级菜单里）。 */
    public boolean isJunqiCategory() {
        return this == JUNQI;
    }

    /** 是否为军棋玩法。 */
    public boolean isJunqi() {
        return junqiVariant != null;
    }

    /** 对应的军棋玩法；非军棋返回 null。 */
    public com.example.gosim.junqi.JunqiVariant junqiVariant() {
        return junqiVariant;
    }

    /** 是否为「跳棋」总入口。 */
    public boolean isCheckersCategory() {
        return this == CHECKERS_HUB;
    }

    /** 是否为「象棋」总入口。 */
    public boolean isChessCategory() {
        return this == CHESS_HUB;
    }

    /** 是否为跳棋玩法。 */
    public boolean isCheckers() {
        return checkersVariant != null;
    }

    /** 对应的跳棋玩法；非跳棋返回 null。 */
    public com.example.gosim.checkers.CheckersVariant checkersVariant() {
        return checkersVariant;
    }

    /** 是否为飞行棋。 */
    public boolean isFlight() {
        return flight;
    }

    /** 对应的专用棋类变体；非专用棋类返回 null。 */
    public com.example.gosim.chess.ChessVariant chessVariant() {
        return switch (this) {
            case CHESS -> com.example.gosim.chess.ChessVariant.INTERNATIONAL;
            case XIANGQI -> com.example.gosim.chess.ChessVariant.XIANGQI;
            default -> null;
        };
    }
}
