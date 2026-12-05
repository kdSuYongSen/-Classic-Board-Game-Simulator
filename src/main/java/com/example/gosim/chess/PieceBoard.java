package com.example.gosim.chess;

import com.example.gosim.i18n.I18n;

/** 矩形棋盘（国际象棋 8×8，中国象棋 9 列×10 行），坐标 row 0 在上。 */
public final class PieceBoard {
    private final int rows;
    private final int cols;
    private final Piece[][] grid;

    public PieceBoard(int rows, int cols) {
        if (rows < 2 || cols < 2 || rows > 20 || cols > 20) {
            throw new IllegalArgumentException(I18n.t("chess.err.badBoard"));
        }
        this.rows = rows;
        this.cols = cols;
        this.grid = new Piece[rows][cols];
    }

    public int rows() { return rows; }
    public int cols() { return cols; }

    public boolean inBounds(int r, int c) {
        return r >= 0 && r < rows && c >= 0 && c < cols;
    }

    public Piece get(int r, int c) {
        return inBounds(r, c) ? grid[r][c] : null;
    }

    public boolean isEmpty(int r, int c) {
        return inBounds(r, c) && grid[r][c] == null;
    }

    public void place(int r, int c, Piece piece) {
        if (!inBounds(r, c) || piece == null) {
            throw new IllegalArgumentException(I18n.t("chess.err.badPlacement"));
        }
        grid[r][c] = piece;
    }

    public void remove(int r, int c) {
        if (inBounds(r, c)) {
            grid[r][c] = null;
        }
    }

    public PieceBoard copy() {
        PieceBoard b = new PieceBoard(rows, cols);
        for (int r = 0; r < rows; r++) {
            System.arraycopy(grid[r], 0, b.grid[r], 0, cols);
        }
        return b;
    }

    /** 查找某方所有棋子所在坐标。 */
    public java.util.List<int[]> findAll(PieceColor color) {
        java.util.List<int[]> result = new java.util.ArrayList<>();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                Piece p = grid[r][c];
                if (p != null && p.color() == color) {
                    result.add(new int[]{r, c});
                }
            }
        }
        return result;
    }

    /** 查找某方某兵种的棋子坐标，找不到返回 null。 */
    public int[] find(PieceColor color, PieceKind kind) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                Piece p = grid[r][c];
                if (p != null && p.color() == color && p.kind() == kind) {
                    return new int[]{r, c};
                }
            }
        }
        return null;
    }
}
