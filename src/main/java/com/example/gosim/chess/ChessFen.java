package com.example.gosim.chess;

import com.example.gosim.model.Point;

/**
 * 国际象棋 FEN 导出：把本项目的 PieceBoard 转为标准 FEN（供 UCI 引擎使用）。
 * 本项目 row0=黑方底线(rank8)、row7=白方底线(rank1)；白方用 PieceColor.RED 表示。
 */
public final class ChessFen {

    private ChessFen() { }

    /** 导出 FEN；非国际象棋返回 null。 */
    public static String toFen(ChessGame game) {
        if (game.variant() != ChessVariant.INTERNATIONAL) return null;
        PieceBoard board = game.board();
        StringBuilder sb = new StringBuilder();
        for (int row = 0; row < 8; row++) {
            int empty = 0;
            for (int col = 0; col < 8; col++) {
                Piece p = board.get(row, col);
                if (p == null) { empty++; continue; }
                if (empty > 0) { sb.append(empty); empty = 0; }
                sb.append(letter(p));
            }
            if (empty > 0) sb.append(empty);
            if (row < 7) sb.append('/');
        }
        // 行棋方：RED=白(w)，BLACK=黑(b)
        sb.append(game.currentPlayer() == PieceColor.RED ? " w " : " b ");
        Castling cs = game.castling();
        String castling = (cs.whiteKingside() ? "K" : "") + (cs.whiteQueenside() ? "Q" : "")
                + (cs.blackKingside() ? "k" : "") + (cs.blackQueenside() ? "q" : "");
        sb.append(castling.isEmpty() ? "-" : castling);
        sb.append(" - 0 1"); // 过路兵/半回合/全回合（简化）
        return sb.toString();
    }

    private static char letter(Piece p) {
        char c = switch (p.kind()) {
            case KING -> 'k';
            case QUEEN -> 'q';
            case ROOK -> 'r';
            case BISHOP -> 'b';
            case KNIGHT -> 'n';
            case PAWN -> 'p';
            default -> 'p';
        };
        return p.color() == PieceColor.RED ? Character.toUpperCase(c) : c;
    }

    /** 把 UCI 走法字符串（如 e2e4 / e7e8q）转成 ChessMove；非法返回 null。 */
    public static ChessMove fromUci(String uci) {
        if (uci == null || uci.length() < 4) return null;
        int fc = uci.charAt(0) - 'a';
        int fr = 8 - (uci.charAt(1) - '0'); // rank1→row7, rank8→row0
        int tc = uci.charAt(2) - 'a';
        int tr = 8 - (uci.charAt(3) - '0');
        if (fc < 0 || fc > 7 || tc < 0 || tc > 7 || fr < 0 || fr > 7 || tr < 0 || tr > 7) return null;
        PieceKind promotion = null;
        if (uci.length() >= 5) {
            promotion = switch (uci.charAt(4)) {
                case 'q' -> PieceKind.QUEEN;
                case 'r' -> PieceKind.ROOK;
                case 'b' -> PieceKind.BISHOP;
                case 'n' -> PieceKind.KNIGHT;
                default -> null;
            };
        }
        return new ChessMove(new Point(fr, fc), new Point(tr, tc), promotion);
    }

    /** 把 ChessMove 转成 UCI 字符串（用于校验引擎返回值）。 */
    public static String toUci(ChessMove m) {
        String from = "" + (char)('a' + m.from().col()) + (char)('1' + (7 - m.from().row()));
        String to = "" + (char)('a' + m.to().col()) + (char)('1' + (7 - m.to().row()));
        String promo = m.promotion() == null ? "" : switch (m.promotion()) {
            case QUEEN -> "q"; case ROOK -> "r"; case BISHOP -> "b"; case KNIGHT -> "n";
            default -> "";
        };
        return from + to + promo;
    }
}
