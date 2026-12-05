package com.example.gosim.junqi;

import com.example.gosim.i18n.I18n;
import com.example.gosim.chess.PieceColor;

/** 军棋棋盘：12 行 × 5 列，含铁路/行营/营地格类型。 */
public final class JunqiBoard {
    public static final int ROWS = 12;
    public static final int COLS = 5;

    public enum CellType { NORMAL, RAILWAY, CAMP_HEADQUARTER, CAMP }

    private final JunqiPiece[][] grid = new JunqiPiece[ROWS][COLS];

    public JunqiBoard() { }

    public boolean inBounds(int r, int c) {
        return r >= 0 && r < ROWS && c >= 0 && c < COLS;
    }

    public JunqiPiece get(int r, int c) {
        return inBounds(r, c) ? grid[r][c] : null;
    }

    public boolean isEmpty(int r, int c) {
        return inBounds(r, c) && grid[r][c] == null;
    }

    public void place(int r, int c, JunqiPiece p) {
        if (!inBounds(r, c)) throw new IllegalArgumentException(I18n.t("junqi.err.badCoord"));
        grid[r][c] = p;
    }

    public JunqiPiece remove(int r, int c) {
        if (!inBounds(r, c)) return null;
        JunqiPiece p = grid[r][c];
        grid[r][c] = null;
        return p;
    }

    public JunqiBoard copy() {
        JunqiBoard b = new JunqiBoard();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) b.grid[r][c] = grid[r][c];
        }
        return b;
    }

    /** 格子类型。 */
    public CellType cellType(int r, int c) {
        // 营地（大本营）：每方底线中间三格，军旗位置
        if ((r == 0 || r == ROWS - 1) && c >= 1 && c <= 3) return CellType.CAMP;
        // 铁路：外圈两列 + 中间横线 row2/5/6/9（优先，避免被行营隔断）
        if (c == 0 || c == COLS - 1) return CellType.RAILWAY;
        if (r == 2 || r == 5 || r == 6 || r == 9) return CellType.RAILWAY;
        // 行营（安全格）：row4-7 的 col1/3（不占铁路列）
        if (r >= 4 && r <= 7 && (c == 1 || c == 3)) return CellType.CAMP_HEADQUARTER;
        return CellType.NORMAL;
    }

    /** 该格属于哪方的营地范围（用于布阵限制）。 */
    public PieceColor campOwner(int r, int c) {
        if (r <= 5) return PieceColor.BLACK;
        if (r >= 6) return PieceColor.RED;
        return null;
    }

    /** 统计某方剩余棋子数。 */
    public int count(PieceColor color) {
        int n = 0;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                JunqiPiece p = grid[r][c];
                if (p != null && p.color() == color) n++;
            }
        }
        return n;
    }

    /** 查找某方军旗位置，返回 {row,col}，未找到返回 null。 */
    public int[] findFlag(PieceColor color) {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                JunqiPiece p = grid[r][c];
                if (p != null && p.color() == color && p.kind() == JunqiKind.FLAG) return new int[]{r, c};
            }
        }
        return null;
    }
}
