package com.example.gosim.chess;

// i18n-ignore-file: 棋子汉字是棋具本身与中文记谱的一部分，不翻译

import com.example.gosim.i18n.I18n;

/** 兵种：涵盖国际象棋与中国象棋的全部棋子类型。 */
public enum PieceKind {
    // 国际象棋
    KING("王", "K", 20000),
    QUEEN("后", "Q", 900),
    ROOK("车", "R", 500),
    BISHOP("象", "B", 330),
    KNIGHT("马", "N", 320),
    PAWN("兵", "P", 100),
    // 中国象棋
    GENERAL("将", "G", 20000),
    ADVISOR("士", "A", 200),
    ELEPHANT("相", "E", 200),
    HORSE("马", "H", 400),
    CHARIOT("车", "R", 900),
    CANNON("炮", "C", 450),
    SOLDIER("兵", "S", 100);

    private final String chinese;
    private final String letter;
    private final int value;

    PieceKind(String chinese, String letter, int value) {
        this.chinese = chinese;
        this.letter = letter;
        this.value = value;
    }

    /**
     * 棋子汉字：中国象棋棋子绘制与中文记谱专用，属棋具本身，不随界面语言变化。
     * 需要在提示语里称呼棋子时用 {@link #label()}。
     */
    public String chinese() {
        return chinese;
    }

    /** 当前语言下的兵种名称（记谱之外的提示语用），取自 chess.piece.* 资源键。 */
    public String label() {
        return I18n.t("chess.piece." + name());
    }

    public String letter() {
        return letter;
    }

    public int value() {
        return value;
    }
}
