package com.example.gosim.chess;

import com.example.gosim.model.Point;

import java.util.ArrayList;
import java.util.List;

/**
 * 中国象棋标准规则：红黑双方，9 列×10 行。
 * row 0 为黑方底线，row 9 为红方底线。红方先手，红兵向上(row 减小)。
 * 实现：将/士/象/马（蹩腿）/车/炮（炮架）/兵（过河）、九宫、将帅照面、将死/困毙。
 */
public final class XiangqiRules {

    public static final int ROWS = 10;
    public static final int COLS = 9;
    private static final int[][] ORTHO = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAG = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private XiangqiRules() {
    }

    /** 标准初始布局。 */
    public static PieceBoard initialBoard() {
        PieceBoard b = new PieceBoard(ROWS, COLS);
        // 黑方（上，row 0）
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.CHARIOT));
        b.place(0, 1, new Piece(PieceColor.BLACK, PieceKind.HORSE));
        b.place(0, 2, new Piece(PieceColor.BLACK, PieceKind.ELEPHANT));
        b.place(0, 3, new Piece(PieceColor.BLACK, PieceKind.ADVISOR));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        b.place(0, 5, new Piece(PieceColor.BLACK, PieceKind.ADVISOR));
        b.place(0, 6, new Piece(PieceColor.BLACK, PieceKind.ELEPHANT));
        b.place(0, 7, new Piece(PieceColor.BLACK, PieceKind.HORSE));
        b.place(0, 8, new Piece(PieceColor.BLACK, PieceKind.CHARIOT));
        b.place(2, 1, new Piece(PieceColor.BLACK, PieceKind.CANNON));
        b.place(2, 7, new Piece(PieceColor.BLACK, PieceKind.CANNON));
        for (int c : new int[]{0, 2, 4, 6, 8}) {
            b.place(3, c, new Piece(PieceColor.BLACK, PieceKind.SOLDIER));
        }
        // 红方（下，row 9）
        b.place(9, 0, new Piece(PieceColor.RED, PieceKind.CHARIOT));
        b.place(9, 1, new Piece(PieceColor.RED, PieceKind.HORSE));
        b.place(9, 2, new Piece(PieceColor.RED, PieceKind.ELEPHANT));
        b.place(9, 3, new Piece(PieceColor.RED, PieceKind.ADVISOR));
        b.place(9, 4, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(9, 5, new Piece(PieceColor.RED, PieceKind.ADVISOR));
        b.place(9, 6, new Piece(PieceColor.RED, PieceKind.ELEPHANT));
        b.place(9, 7, new Piece(PieceColor.RED, PieceKind.HORSE));
        b.place(9, 8, new Piece(PieceColor.RED, PieceKind.CHARIOT));
        b.place(7, 1, new Piece(PieceColor.RED, PieceKind.CANNON));
        b.place(7, 7, new Piece(PieceColor.RED, PieceKind.CANNON));
        for (int c : new int[]{0, 2, 4, 6, 8}) {
            b.place(6, c, new Piece(PieceColor.RED, PieceKind.SOLDIER));
        }
        return b;
    }

    /** 红方(下方)的前进方向：row 减小；黑方 row 增大。 */
    private static int forward(PieceColor color) {
        return color == PieceColor.RED ? -1 : 1;
    }

    /** 是否在己方半场（象/相不能过河）。 */
    private static boolean ownSide(int row, PieceColor color) {
        return color == PieceColor.RED ? row >= 5 : row <= 4;
    }

    /** 是否在九宫内。 */
    private static boolean inPalace(int r, int c, PieceColor color) {
        if (c < 3 || c > 5) return false;
        return color == PieceColor.RED ? r >= 7 && r <= 9 : r >= 0 && r <= 2;
    }

    /** 生成伪合法着法。 */
    public static List<ChessMove> pseudoMoves(PieceBoard b, PieceColor side) {
        List<ChessMove> out = new ArrayList<>();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece p = b.get(r, c);
                if (p == null || p.color() != side) continue;
                switch (p.kind()) {
                    case GENERAL -> generalMoves(b, r, c, side, out);
                    case ADVISOR -> advisorMoves(b, r, c, side, out);
                    case ELEPHANT -> elephantMoves(b, r, c, side, out);
                    case HORSE -> horseMoves(b, r, c, side, out);
                    case CHARIOT -> chariotMoves(b, r, c, side, out);
                    case CANNON -> cannonMoves(b, r, c, side, out);
                    case SOLDIER -> soldierMoves(b, r, c, side, out);
                    default -> { }
                }
            }
        }
        return out;
    }

    private static void addIfCapturable(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out, int fr, int fc) {
        // 棋盘外根本没有格子。{@link PieceBoard#get} 对越界返回 null，
        // 不先挡住的话「盘外」会被当成「空位」而生成一步假着法，
        // 执行时 place() 才炸——过河卒贴到边线就能触发。
        if (!b.inBounds(r, c)) {
            return;
        }
        Piece t = b.get(r, c);
        if (t == null || t.color() != side) {
            out.add(ChessMove.of(fr, fc, r, c));
        }
    }

    private static void generalMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        for (int[] d : ORTHO) {
            int nr = r + d[0], nc = c + d[1];
            if (inPalace(nr, nc, side)) addIfCapturable(b, nr, nc, side, out, r, c);
        }
        // 将帅照面：可直接吃掉对方将
        int[] enemyGeneral = b.find(side.opposite(), PieceKind.GENERAL);
        if (enemyGeneral != null && enemyGeneral[1] == c) {
            boolean clear = true;
            int lo = Math.min(r, enemyGeneral[0]) + 1;
            int hi = Math.max(r, enemyGeneral[0]);
            for (int rr = lo; rr < hi; rr++) {
                if (!b.isEmpty(rr, c)) { clear = false; break; }
            }
            if (clear) out.add(ChessMove.of(r, c, enemyGeneral[0], enemyGeneral[1]));
        }
    }

    private static void advisorMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        for (int[] d : DIAG) {
            int nr = r + d[0], nc = c + d[1];
            if (inPalace(nr, nc, side)) addIfCapturable(b, nr, nc, side, out, r, c);
        }
    }

    private static void elephantMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        for (int[] d : DIAG) {
            int nr = r + 2 * d[0], nc = c + 2 * d[1];
            int eyeR = r + d[0], eyeC = c + d[1]; // 象眼
            if (!b.inBounds(nr, nc) || !ownSide(nr, side)) continue;
            if (!b.isEmpty(eyeR, eyeC)) continue; // 塞象眼
            addIfCapturable(b, nr, nc, side, out, r, c);
        }
    }

    private static void horseMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        // 马走日：先直一步(马腿)，再斜一步
        int[][] moves = {{2, 1, 1, 0}, {2, -1, 1, 0}, {-2, 1, -1, 0}, {-2, -1, -1, 0},
                {1, 2, 0, 1}, {-1, 2, 0, 1}, {1, -2, 0, -1}, {-1, -2, 0, -1}};
        for (int[] m : moves) {
            int nr = r + m[0], nc = c + m[1];
            int legR = r + m[2], legC = c + m[3]; // 蹩马腿
            if (!b.inBounds(nr, nc)) continue;
            if (!b.isEmpty(legR, legC)) continue;
            addIfCapturable(b, nr, nc, side, out, r, c);
        }
    }

    private static void chariotMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        for (int[] d : ORTHO) {
            int nr = r + d[0], nc = c + d[1];
            while (b.inBounds(nr, nc)) {
                Piece t = b.get(nr, nc);
                if (t == null) {
                    out.add(ChessMove.of(r, c, nr, nc));
                } else {
                    if (t.color() != side) out.add(ChessMove.of(r, c, nr, nc));
                    break;
                }
                nr += d[0]; nc += d[1];
            }
        }
    }

    private static void cannonMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        for (int[] d : ORTHO) {
            int nr = r + d[0], nc = c + d[1];
            boolean hasScreen = false; // 是否已越过炮架
            while (b.inBounds(nr, nc)) {
                Piece t = b.get(nr, nc);
                if (!hasScreen) {
                    if (t == null) {
                        out.add(ChessMove.of(r, c, nr, nc)); // 不吃子时像车
                    } else {
                        hasScreen = true; // 第一枚棋子作为炮架
                    }
                } else {
                    if (t != null) {
                        if (t.color() != side) out.add(ChessMove.of(r, c, nr, nc)); // 翻山吃子
                        break;
                    }
                }
                nr += d[0]; nc += d[1];
            }
        }
    }

    private static void soldierMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        int fwd = forward(side);
        addIfCapturable(b, r + fwd, c, side, out, r, c); // 直进
        boolean crossed = side == PieceColor.RED ? r <= 4 : r >= 5; // 是否已过河
        if (crossed) {
            addIfCapturable(b, r, c - 1, side, out, r, c);
            addIfCapturable(b, r, c + 1, side, out, r, c);
        }
    }

    /** 将/帅是否被攻击。 */
    public static boolean inCheck(PieceBoard b, PieceColor side) {
        int[] general = b.find(side, PieceKind.GENERAL);
        if (general == null) return true; // 将已被吃
        // 将帅照面视为被将
        int[] enemyGeneral = b.find(side.opposite(), PieceKind.GENERAL);
        if (enemyGeneral != null && enemyGeneral[1] == general[1]) {
            boolean clear = true;
            int lo = Math.min(general[0], enemyGeneral[0]) + 1;
            int hi = Math.max(general[0], enemyGeneral[0]);
            for (int rr = lo; rr < hi; rr++) {
                if (!b.isEmpty(rr, general[1])) { clear = false; break; }
            }
            if (clear) return true;
        }
        // 是否有对方伪合法着法能走到将的位置
        for (ChessMove m : pseudoMoves(b, side.opposite())) {
            if (m.to().row() == general[0] && m.to().col() == general[1]) return true;
        }
        return false;
    }

    /** 合法着法：走完后自己的将不能被将。 */
    public static List<ChessMove> legalMoves(PieceBoard b, PieceColor side) {
        List<ChessMove> out = new ArrayList<>();
        for (ChessMove m : pseudoMoves(b, side)) {
            PieceBoard trial = apply(b, m).board();
            if (!inCheck(trial, side)) out.add(m);
        }
        return out;
    }

    /** 执行着法。 */
    public record Applied(PieceBoard board, Piece captured) { }

    public static Applied apply(PieceBoard board, ChessMove move) {
        PieceBoard b = board.copy();
        Piece captured = b.get(move.to().row(), move.to().col());
        Piece p = b.get(move.from().row(), move.from().col());
        b.remove(move.from().row(), move.from().col());
        b.place(move.to().row(), move.to().col(), p);
        return new Applied(b, captured);
    }

    public enum Outcome { CHECKMATE, STALEMATE, ONGOING }

    public static Outcome outcome(PieceBoard b, PieceColor sideToMove) {
        boolean checked = inCheck(b, sideToMove);
        boolean anyLegal = !legalMoves(b, sideToMove).isEmpty();
        if (anyLegal) return Outcome.ONGOING;
        return checked ? Outcome.CHECKMATE : Outcome.STALEMATE;
    }
}
