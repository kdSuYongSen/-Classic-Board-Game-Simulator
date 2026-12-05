package com.example.gosim.net;

import com.example.gosim.checkers.CheckersVariant;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.model.GameCatalog;
import com.example.gosim.model.GameMode;

/**
 * 联机对局的玩法标识：一条字符串即可描述「什么玩法、多大棋盘」。
 * <p>格式固定两种：{@code board|<GameMode>|<size>} 与 {@code chess|<ChessVariant>}，
 * 客人收到后据此把界面切到同一种玩法。</p>
 */
public final class GameKeys {

    private GameKeys() {
    }

    public static String board(GameMode mode, int size) {
        return "board|" + mode.name() + "|" + size;
    }

    public static String chess(ChessVariant variant) {
        return "chess|" + variant.name();
    }

    /** 井字棋没有变体，一个固定标识即可。 */
    public static String ticTacToe() {
        return "ttt";
    }

    public static String checkers(CheckersVariant variant) {
        return "checkers|" + variant.name();
    }

    /** 飞行棋。 */
    public static String flight() {
        return "flight";
    }

    /** 军棋（服务端权威，暗棋由房主裁决）。 */
    public static String junqi(com.example.gosim.junqi.JunqiGame.Mode mode) {
        return "junqi|" + mode.name();
    }

    /** 接龙（服务端权威，双方共用一副牌轮流走棋）。 */
    public static String solitaire() {
        return "solitaire";
    }

    /** 麻将（服务端权威，四人局里两个座位由 AI 代管）。 */
    public static String mahjong() {
        return "mahjong";
    }

    /** 扑克（服务端权威，发牌与下注由房主裁决）。 */
    public static String poker(com.example.gosim.poker.PokerVariant variant) {
        return "poker|" + variant.name();
    }

    public static boolean isBoard(String key) {
        return key != null && key.startsWith("board|");
    }

    public static boolean isChess(String key) {
        return key != null && key.startsWith("chess|");
    }

    public static boolean isTicTacToe(String key) {
        return "ttt".equals(key);
    }

    public static boolean isCheckers(String key) {
        return key != null && key.startsWith("checkers|");
    }

    public static boolean isFlight(String key) {
        return "flight".equals(key);
    }

    public static boolean isJunqi(String key) {
        return key != null && key.startsWith("junqi|");
    }

    public static com.example.gosim.junqi.JunqiGame.Mode junqiMode(String key) {
        return com.example.gosim.junqi.JunqiGame.Mode.valueOf(split(key)[1]);
    }

    public static boolean isSolitaire(String key) {
        return "solitaire".equals(key);
    }

    public static boolean isMahjong(String key) {
        return "mahjong".equals(key);
    }

    public static boolean isPoker(String key) {
        return key != null && key.startsWith("poker|");
    }

    public static com.example.gosim.poker.PokerVariant pokerVariant(String key) {
        return com.example.gosim.poker.PokerVariant.valueOf(split(key)[1]);
    }

    public static CheckersVariant checkersVariant(String key) {
        return CheckersVariant.valueOf(split(key)[1]);
    }

    public static GameMode boardMode(String key) {
        String[] parts = split(key);
        return GameMode.valueOf(parts[1]);
    }

    public static int boardSize(String key) {
        String[] parts = split(key);
        return Integer.parseInt(parts[2]);
    }

    public static ChessVariant chessVariant(String key) {
        return ChessVariant.valueOf(split(key)[1]);
    }

    private static String[] split(String key) {
        String[] parts = key == null ? new String[0] : key.split("\\|");
        if (parts.length < 2) {
            throw new IllegalArgumentException("bad game key: " + key);
        }
        return parts;
    }

    /**
     * 是否已接入联机：棋盘类与象棋走「你一手我一手」的纯走子同步；
     * 扑克/军棋/飞行棋/接龙/麻将走服务端权威（发牌、掷骰、暗棋都由房主裁决）。
     * <p>只排除分类入口（扑克牌/围棋/军棋/跳棋/象棋，本身不开局）。</p>
     */
    public static boolean supports(GameCatalog catalog) {
        if (catalog == null || !catalog.implemented()) {
            return false;
        }
        if (catalog.isPokerCategory() || catalog.isWeiqiCategory() || catalog.isJunqiCategory()
                || catalog.isCheckersCategory() || catalog.isChessCategory()) {
            return false;
        }
        return true;
    }

    /**
     * 该玩法真正能上桌的人数上限（观战位另算，所有玩法都是 6 个）。
     * <p>多数棋类与牌类是两人对局；麻将每 4 人一桌、最多 3 桌，所以能坐 12 人。
     * 这个值决定建房时「玩家数」的可选范围，也决定观战者在房间里的起始座位号。</p>
     */
    public static int maxPlayers(GameCatalog catalog) {
        if (catalog == null || !catalog.implemented() || !supports(catalog)) {
            return 2;
        }
        return catalog.isMahjong() ? 12 : 2;
    }
}
