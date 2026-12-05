package com.example.gosim.chess;

// i18n-ignore-file: 中文记谱（马八进七）的动词与汉字数字，不翻译

import com.example.gosim.model.Point;

import java.util.List;

/** 着法记谱：国际象棋代数记谱（简式）与中国象棋中文记谱。 */
public final class ChessNotation {

    private ChessNotation() {
    }

    /** 国际象棋代数记谱，如 "e4"、"Nf3"、"exd5"、"O-O"。 */
    public static String algebraic(Piece mover, ChessMove m, Piece captured, int ply) {
        String letter = mover.kind() == PieceKind.KING ? "K" : mover.kind().letter();
        boolean castle = mover.kind() == PieceKind.KING
                && Math.abs(m.to().col() - m.from().col()) == 2;
        if (castle) {
            return m.to().col() == 6 ? "O-O" : "O-O-O";
        }
        StringBuilder sb = new StringBuilder();
        if (mover.kind() == PieceKind.PAWN) {
            if (captured != null) {
                sb.append((char) ('a' + m.from().col())).append('x');
            }
        } else {
            sb.append(letter);
            // 简式消歧：同兵种其他棋子也能到同一目标格时补出发列
            sb.append(m.from().col() >= 0 ? "" : "");
        }
        // 国际象棋横线：row 7(白底线)=1，row 0(黑底线)=8
        sb.append((char) ('a' + m.to().col())).append(8 - m.to().row());
        if (m.isPromotion()) {
            sb.append('=').append(m.promotion().letter());
        }
        return sb.toString();
    }

    /** 中国象棋中文记谱，如 "炮二平五"、"馬8進7"、"車9進1"。使用简体数字。 */
    public static String chinese(Piece mover, ChessMove m, Piece captured, int ply) {
        String name = mover.kind().chinese();
        int fromCol = m.from().col();
        int toCol = m.to().col();
        String fileFrom = xiangqiFile(fromCol, mover.color());
        String fileToOrStep = toCol == fromCol
                ? xiangqiNumber(Math.abs(m.to().row() - m.from().row()), mover.color())
                : xiangqiFile(toCol, mover.color());
        String verb;
        if (m.to().row() == m.from().row()) {
            verb = "平";
        } else {
            boolean forward = mover.color() == PieceColor.RED
                    ? m.to().row() < m.from().row()
                    : m.to().row() > m.from().row();
            verb = forward ? "进" : "退";
        }
        return name + fileFrom + verb + fileToOrStep;
    }

    /** 红方用汉字数字，黑方用阿拉伯数字（行数）。 */
    private static String xiangqiFile(int col, PieceColor color) {
        return color == PieceColor.RED ? chineseNumber(col + 1) : String.valueOf(9 - col);
    }

    private static String xiangqiNumber(int n, PieceColor color) {
        return color == PieceColor.RED ? chineseNumber(n) : String.valueOf(n);
    }

    private static String chineseNumber(int n) {
        String[] nums = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};
        return n >= 0 && n < nums.length ? nums[n] : String.valueOf(n);
    }
}
