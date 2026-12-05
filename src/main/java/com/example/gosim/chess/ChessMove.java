package com.example.gosim.chess;

import com.example.gosim.model.Point;

/** 一次走子：起点、终点、升变兵种（可空）。 */
public record ChessMove(Point from, Point to, PieceKind promotion) {
    public static ChessMove of(int fr, int fc, int tr, int tc) {
        return new ChessMove(new Point(fr, fc), new Point(tr, tc), null);
    }

    public static ChessMove promote(int fr, int fc, int tr, int tc, PieceKind kind) {
        return new ChessMove(new Point(fr, fc), new Point(tr, tc), kind);
    }

    public boolean isPromotion() {
        return promotion != null;
    }
}
