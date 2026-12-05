package com.example.gosim.chess;

/** 一枚有兵种的棋子：颜色 + 兵种。 */
public record Piece(PieceColor color, PieceKind kind) {
    public String display() {
        return kind.chinese();
    }

    public boolean is(PieceColor c) {
        return color == c;
    }
}
