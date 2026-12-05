package com.example.gosim.chess;

import com.example.gosim.model.Point;

/** 王车易位权：记录双方王与车的初始位置是否未被移动。 */
public record Castling(boolean whiteKingside, boolean whiteQueenside,
                       boolean blackKingside, boolean blackQueenside) {

    public static Castling all() {
        return new Castling(true, true, true, true);
    }

    public static Castling none() {
        return new Castling(false, false, false, false);
    }

    /** 走子后更新易位权：王移动则双方易位权失效；车移动/被吃则对应侧失效。 */
    public Castling afterMove(Piece moved, ChessMove move, Piece captured) {
        boolean wk = whiteKingside, wq = whiteQueenside;
        boolean bk = blackKingside, bq = blackQueenside;
        PieceColor side = moved == null ? null : moved.color();
        PieceKind kind = moved == null ? null : moved.kind();

        if (kind == PieceKind.KING) {
            if (side == PieceColor.RED) { wk = false; wq = false; }
            else { bk = false; bq = false; }
        }
        // 车从初始格离开
        wk &= !isRookLeave(side, kind, move.from(), 7, 7);
        wq &= !isRookLeave(side, kind, move.from(), 7, 0);
        bk &= !isRookLeave(side, kind, move.from(), 0, 7);
        bq &= !isRookLeave(side, kind, move.from(), 0, 0);
        // 车在初始格被吃
        if (captured != null && captured.kind() == PieceKind.ROOK) {
            Point to = move.to();
            if (to.row() == 7 && to.col() == 7) wk = false;
            if (to.row() == 7 && to.col() == 0) wq = false;
            if (to.row() == 0 && to.col() == 7) bk = false;
            if (to.row() == 0 && to.col() == 0) bq = false;
        }
        return new Castling(wk, wq, bk, bq);
    }

    private static boolean isRookLeave(PieceColor side, PieceKind kind, Point from, int row, int col) {
        return kind == PieceKind.ROOK && from.row() == row && from.col() == col
                && ((side == PieceColor.RED && row == 7) || (side == PieceColor.BLACK && row == 0));
    }
}
