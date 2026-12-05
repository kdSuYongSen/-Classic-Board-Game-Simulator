package com.example.gosim.chess;

import com.example.gosim.i18n.I18n;

/** 棋类变体：国际象棋 / 中国象棋。文案取自 game.* 与 variant.chess.* 资源键。 */
public enum ChessVariant {
    INTERNATIONAL(8, 8),
    XIANGQI(10, 9);

    private final int rows;
    private final int cols;

    ChessVariant(int rows, int cols) {
        this.rows = rows;
        this.cols = cols;
    }

    public String label() { return I18n.t(this == INTERNATIONAL ? "game.CHESS.label" : "game.XIANGQI.label"); }
    public String description() { return I18n.t("variant.chess." + name() + ".desc"); }
    public int rows() { return rows; }
    public int cols() { return cols; }

    public PieceBoard initialBoard() {
        return this == INTERNATIONAL ? ChessRules.initialBoard() : XiangqiRules.initialBoard();
    }

    public Castling initialCastling() {
        return this == INTERNATIONAL ? Castling.all() : null;
    }
}
