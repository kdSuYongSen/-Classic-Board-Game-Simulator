package com.example.gosim.chess;

import com.example.gosim.i18n.I18n;

/** 棋类对局的双方：红/白 与 黑。国际象棋为白黑，中国象棋为红黑。文案取自 piece.* 资源键。 */
public enum PieceColor {
    RED,
    BLACK;

    public String label() {
        return I18n.t("piece." + name());
    }

    public PieceColor opposite() {
        return this == RED ? BLACK : RED;
    }
}
