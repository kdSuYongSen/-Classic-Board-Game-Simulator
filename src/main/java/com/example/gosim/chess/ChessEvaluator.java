package com.example.gosim.chess;

/** 局面评估：子力价值 + 简单位置表 + 王安全，正数表示红方占优。 */
public final class ChessEvaluator {

    private ChessEvaluator() {
    }

    /** 评估局面，返回红方视角分数（正=红优）。 */
    public static double evaluate(PieceBoard b, ChessVariant variant) {
        double score = 0;
        for (int r = 0; r < b.rows(); r++) {
            for (int c = 0; c < b.cols(); c++) {
                Piece p = b.get(r, c);
                if (p == null) continue;
                double value = p.kind().value() + positional(p, r, c, variant);
                score += p.color() == PieceColor.RED ? value : -value;
            }
        }
        return score;
    }

    private static double positional(Piece p, int r, int c, ChessVariant variant) {
        int rows = b_rows(variant), cols = b_cols(variant);
        double center = (cols / 2.0 - Math.abs(c - cols / 2.0)) * 2
                + (rows / 2.0 - Math.abs(r - rows / 2.0)) * 1.5;
        return switch (p.kind()) {
            case KNIGHT, HORSE -> center * 3;
            case BISHOP, ELEPHANT, ADVISOR -> center * 1.5;
            case PAWN, SOLDIER -> (variant == ChessVariant.INTERNATIONAL ? (6 - r) * 6 : (6 - r) * 3);
            case QUEEN, ROOK, CHARIOT, CANNON -> center * 1;
            case KING, GENERAL -> variant == ChessVariant.INTERNATIONAL && r >= 6 && r <= 7
                    ? -12 : 0; // 国际象棋王留在底线更安全
            default -> 0;
        };
    }

    private static int b_rows(ChessVariant v) { return v.rows(); }
    private static int b_cols(ChessVariant v) { return v.cols(); }

    /** 把评估分映射为红方胜率百分比。 */
    public static double redWinRate(double score) {
        return 100.0 / (1.0 + Math.exp(-score / 800.0));
    }
}
