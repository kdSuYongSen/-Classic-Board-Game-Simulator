package com.example.gosim.chess;

import com.example.gosim.model.Point;

import java.util.ArrayList;
import java.util.List;

/**
 * 国际象棋标准规则：8×8，兵种走法、合法着法（过滤自将）、王车易位、吃过路兵、升变、
 * 将军/将死/逼和判定。棋盘坐标 row 0 为黑方底线，row 7 为白方底线（白方在下）。
 */
public final class ChessRules {

    public static final int SIZE = 8;
    private static final int[][] ORTHO = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAG = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] KNIGHT = {{2, 1}, {2, -1}, {-2, 1}, {-2, -1},
            {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};
    private static final int[][] KING = {{1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private ChessRules() {
    }

    /** 标准初始布局。 */
    public static PieceBoard initialBoard() {
        PieceBoard b = new PieceBoard(SIZE, SIZE);
        // 黑方（上方 row 0 王后翼，row 1 兵）
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.ROOK));
        b.place(0, 1, new Piece(PieceColor.BLACK, PieceKind.KNIGHT));
        b.place(0, 2, new Piece(PieceColor.BLACK, PieceKind.BISHOP));
        b.place(0, 3, new Piece(PieceColor.BLACK, PieceKind.QUEEN));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.KING));
        b.place(0, 5, new Piece(PieceColor.BLACK, PieceKind.BISHOP));
        b.place(0, 6, new Piece(PieceColor.BLACK, PieceKind.KNIGHT));
        b.place(0, 7, new Piece(PieceColor.BLACK, PieceKind.ROOK));
        for (int c = 0; c < SIZE; c++) {
            b.place(1, c, new Piece(PieceColor.BLACK, PieceKind.PAWN));
        }
        // 白方（下方 row 7，row 6 兵）
        b.place(7, 0, new Piece(PieceColor.RED, PieceKind.ROOK));
        b.place(7, 1, new Piece(PieceColor.RED, PieceKind.KNIGHT));
        b.place(7, 2, new Piece(PieceColor.RED, PieceKind.BISHOP));
        b.place(7, 3, new Piece(PieceColor.RED, PieceKind.QUEEN));
        b.place(7, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(7, 5, new Piece(PieceColor.RED, PieceKind.BISHOP));
        b.place(7, 6, new Piece(PieceColor.RED, PieceKind.KNIGHT));
        b.place(7, 7, new Piece(PieceColor.RED, PieceKind.ROOK));
        for (int c = 0; c < SIZE; c++) {
            b.place(6, c, new Piece(PieceColor.RED, PieceKind.PAWN));
        }
        return b;
    }

    /** 兵的前进方向：白方(row 减小) -1，黑方 +1。 */
    private static int pawnDir(PieceColor color) {
        return color == PieceColor.RED ? -1 : 1;
    }

    private static int startRow(PieceColor color) {
        return color == PieceColor.RED ? 6 : 1;
    }

    private static int promoteRow(PieceColor color) {
        return color == PieceColor.RED ? 0 : 7;
    }

    /** 生成所有伪合法着法（不考虑自将）。 */
    public static List<ChessMove> pseudoMoves(PieceBoard b, PieceColor side, Castling castling) {
        List<ChessMove> out = new ArrayList<>();
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                Piece p = b.get(r, c);
                if (p == null || p.color() != side) {
                    continue;
                }
                switch (p.kind()) {
                    case PAWN -> pawnMoves(b, r, c, side, out);
                    case KNIGHT -> leapMoves(b, r, c, side, KNIGHT, out);
                    case KING -> {
                        leapMoves(b, r, c, side, KING, out);
                        addCastling(b, side, castling, out);
                    }
                    case BISHOP -> slideMoves(b, r, c, side, DIAG, out);
                    case ROOK -> slideMoves(b, r, c, side, ORTHO, out);
                    case QUEEN -> slideMoves(b, r, c, side, concat(ORTHO, DIAG), out);
                    default -> { }
                }
            }
        }
        return out;
    }

    private static void pawnMoves(PieceBoard b, int r, int c, PieceColor side, List<ChessMove> out) {
        int dir = pawnDir(side);
        int nr = r + dir;
        // 前进
        if (b.inBounds(nr, c) && b.isEmpty(nr, c)) {
            addPawnMove(b, r, c, nr, c, side, out);
            int nr2 = r + 2 * dir;
            if (r == startRow(side) && b.isEmpty(nr2, c)) {
                out.add(ChessMove.of(r, c, nr2, c));
            }
        }
        // 斜吃
        for (int dc : new int[]{-1, 1}) {
            int nc = c + dc;
            if (!b.inBounds(nr, nc)) continue;
            Piece target = b.get(nr, nc);
            if (target != null && target.color() != side) {
                addPawnMove(b, r, c, nr, nc, side, out);
            }
        }
    }

    private static void addPawnMove(PieceBoard b, int r, int c, int tr, int tc,
                                    PieceColor side, List<ChessMove> out) {
        if (tr == promoteRow(side)) {
            for (PieceKind promo : new PieceKind[]{PieceKind.QUEEN, PieceKind.ROOK,
                    PieceKind.BISHOP, PieceKind.KNIGHT}) {
                out.add(ChessMove.promote(r, c, tr, tc, promo));
            }
        } else {
            out.add(ChessMove.of(r, c, tr, tc));
        }
    }

    private static void leapMoves(PieceBoard b, int r, int c, PieceColor side,
                                  int[][] deltas, List<ChessMove> out) {
        for (int[] d : deltas) {
            int nr = r + d[0], nc = c + d[1];
            if (!b.inBounds(nr, nc)) continue;
            Piece t = b.get(nr, nc);
            if (t == null || t.color() != side) {
                out.add(ChessMove.of(r, c, nr, nc));
            }
        }
    }

    private static void slideMoves(PieceBoard b, int r, int c, PieceColor side,
                                   int[][] dirs, List<ChessMove> out) {
        for (int[] d : dirs) {
            int nr = r + d[0], nc = c + d[1];
            while (b.inBounds(nr, nc)) {
                Piece t = b.get(nr, nc);
                if (t == null) {
                    out.add(ChessMove.of(r, c, nr, nc));
                } else {
                    if (t.color() != side) {
                        out.add(ChessMove.of(r, c, nr, nc));
                    }
                    break;
                }
                nr += d[0];
                nc += d[1];
            }
        }
    }

    /** 王车易位：王在 e 列，车在 h/a 列，中间空格且王经过/落点不被攻击。 */
    private static void addCastling(PieceBoard b, PieceColor side, Castling cs, List<ChessMove> out) {
        if (cs == null) return;
        int kingRow = side == PieceColor.RED ? 7 : 0;
        Piece king = b.get(kingRow, 4);
        if (king == null || king.kind() != PieceKind.KING || king.color() != side) return;
        if (isAttacked(b, kingRow, 4, side.opposite())) return;
        // 王翼：f/g 空，车在 h
        boolean kingside = side == PieceColor.RED ? cs.whiteKingside() : cs.blackKingside();
        if (kingside && b.get(kingRow, 7) instanceof Piece p && p.kind() == PieceKind.ROOK && p.color() == side
                && b.isEmpty(kingRow, 5) && b.isEmpty(kingRow, 6)
                && !isAttacked(b, kingRow, 5, side.opposite())
                && !isAttacked(b, kingRow, 6, side.opposite())) {
            out.add(ChessMove.of(kingRow, 4, kingRow, 6));
        }
        // 后翼：b/c/d 空，车在 a
        boolean queenside = side == PieceColor.RED ? cs.whiteQueenside() : cs.blackQueenside();
        if (queenside && b.get(kingRow, 0) instanceof Piece p && p.kind() == PieceKind.ROOK && p.color() == side
                && b.isEmpty(kingRow, 1) && b.isEmpty(kingRow, 2) && b.isEmpty(kingRow, 3)
                && !isAttacked(b, kingRow, 3, side.opposite())
                && !isAttacked(b, kingRow, 2, side.opposite())) {
            out.add(ChessMove.of(kingRow, 4, kingRow, 2));
        }
    }

    private static int[][] concat(int[][] a, int[][] b) {
        int[][] r = new int[a.length + b.length][2];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    /** 某格是否被对方攻击。 */
    public static boolean isAttacked(PieceBoard b, int row, int col, PieceColor bySide) {
        // 兵的攻击
        int pawnRow = row - pawnDir(bySide);
        for (int dc : new int[]{-1, 1}) {
            Piece p = b.get(pawnRow, col + dc);
            if (p != null && p.color() == bySide && p.kind() == PieceKind.PAWN) return true;
        }
        // 马
        for (int[] d : KNIGHT) {
            Piece p = b.get(row + d[0], col + d[1]);
            if (p != null && p.color() == bySide && p.kind() == PieceKind.KNIGHT) return true;
        }
        // 王
        for (int[] d : KING) {
            Piece p = b.get(row + d[0], col + d[1]);
            if (p != null && p.color() == bySide && p.kind() == PieceKind.KING) return true;
        }
        // 车/后（直线）
        for (int[] d : ORTHO) {
            if (attacksAlong(b, row, col, d, bySide, PieceKind.ROOK, PieceKind.QUEEN)) return true;
        }
        // 象/后（斜线）
        for (int[] d : DIAG) {
            if (attacksAlong(b, row, col, d, bySide, PieceKind.BISHOP, PieceKind.QUEEN)) return true;
        }
        return false;
    }

    private static boolean attacksAlong(PieceBoard b, int row, int col, int[] d,
                                        PieceColor bySide, PieceKind k1, PieceKind k2) {
        int r = row + d[0], c = col + d[1];
        while (b.inBounds(r, c)) {
            Piece p = b.get(r, c);
            if (p != null) {
                return p.color() == bySide && (p.kind() == k1 || p.kind() == k2);
            }
            r += d[0];
            c += d[1];
        }
        return false;
    }

    /** 执行着法，返回新棋盘和新的易位权；调用方需先确认着法合法。 */
    public static Applied apply(PieceBoard board, ChessMove move, Castling castling) {
        PieceBoard b = board.copy();
        Piece p = b.get(move.from().row(), move.from().col());
        Piece captured = b.get(move.to().row(), move.to().col());
        boolean enPassant = false;
        // 吃过路兵：兵斜走到空格
        if (p != null && p.kind() == PieceKind.PAWN && captured == null
                && move.from().col() != move.to().col()) {
            int passRow = move.from().row();
            Piece victim = b.get(passRow, move.to().col());
            if (victim != null && victim.kind() == PieceKind.PAWN && victim.color() != p.color()) {
                captured = victim;
                b.remove(passRow, move.to().col());
                enPassant = true;
            }
        }
        b.remove(move.from().row(), move.from().col());
        Piece placed = move.isPromotion()
                ? new Piece(p.color(), move.promotion())
                : p;
        b.place(move.to().row(), move.to().col(), placed);

        // 王车易位：同步移动车
        Castling next = castling == null ? null : castling;
        if (p != null && p.kind() == PieceKind.KING && Math.abs(move.to().col() - move.from().col()) == 2) {
            int row = move.from().row();
            if (move.to().col() == 6) {
                Piece rook = b.get(row, 7);
                b.remove(row, 7);
                b.place(row, 5, rook);
            } else if (move.to().col() == 2) {
                Piece rook = b.get(row, 0);
                b.remove(row, 0);
                b.place(row, 3, rook);
            }
        }
        if (castling != null) {
            next = castling.afterMove(p, move, captured);
        }
        return new Applied(b, captured, next, enPassant);
    }

    /** 着法执行结果。 */
    public record Applied(PieceBoard board, Piece captured, Castling castling, boolean enPassant) {
    }

    /** 王是否被将。 */
    public static boolean inCheck(PieceBoard b, PieceColor side) {
        int[] king = b.find(side, PieceKind.KING);
        return king != null && isAttacked(b, king[0], king[1], side.opposite());
    }

    /** 合法着法：走完后自己的王不能处于被将状态。 */
    public static List<ChessMove> legalMoves(PieceBoard b, PieceColor side, Castling castling) {
        List<ChessMove> out = new ArrayList<>();
        for (ChessMove m : pseudoMoves(b, side, castling)) {
            PieceBoard trial = apply(b, m, castling).board();
            if (!inCheck(trial, side)) {
                out.add(m);
            }
        }
        return out;
    }

    /** 终局状态：将死 / 逼和 / 继续。 */
    public enum Outcome { CHECKMATE, STALEMATE, ONGOING }

    public static Outcome outcome(PieceBoard b, PieceColor sideToMove, Castling castling) {
        boolean checked = inCheck(b, sideToMove);
        boolean anyLegal = !legalMoves(b, sideToMove, castling).isEmpty();
        if (anyLegal) return Outcome.ONGOING;
        return checked ? Outcome.CHECKMATE : Outcome.STALEMATE;
    }
}
