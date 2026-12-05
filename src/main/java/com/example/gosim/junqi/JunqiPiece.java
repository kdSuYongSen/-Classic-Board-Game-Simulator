package com.example.gosim.junqi;

import com.example.gosim.chess.PieceColor;

/** 一枚军棋棋子：颜色 + 兵种 + 是否翻开（翻棋/暗棋用）。 */
public final class JunqiPiece {
    private final PieceColor color;
    private final JunqiKind kind;
    private boolean revealed;

    public JunqiPiece(PieceColor color, JunqiKind kind) {
        this(color, kind, true);
    }

    public JunqiPiece(PieceColor color, JunqiKind kind, boolean revealed) {
        this.color = color;
        this.kind = kind;
        this.revealed = revealed;
    }

    public PieceColor color() { return color; }
    public JunqiKind kind() { return kind; }
    public boolean revealed() { return revealed; }
    public void reveal() { revealed = true; }
    public void hide() { revealed = false; }

    /** 展示文字：翻开显示兵种，暗牌显示背面标记。 */
    public String display() {
        return revealed ? kind.shortName() : "▦";
    }

    public String detail() {
        return color.label() + kind.label();
    }

    @Override
    public String toString() {
        return display();
    }
}
