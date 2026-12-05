package com.example.gosim.model;

import com.example.gosim.i18n.I18n;

/** 一步落子：坐标 + 落子方。 */
public record Move(int row, int col, Stone stone) {

    public Move {
        if (stone == null || stone == Stone.EMPTY) {
            throw new IllegalArgumentException(I18n.t("model.err.nullStone"));
        }
        if (row < 0 || col < 0) {
            throw new IllegalArgumentException(I18n.t("model.err.negativeCoord"));
        }
    }

    /** 以 1 为起始的棋盘记谱坐标，例如 G7。 */
    public String notation() {
        char column = (char) ('A' + col);
        return column + String.valueOf(row + 1);
    }

    @Override
    public String toString() {
        return stone.displayName() + " " + notation();
    }
}
