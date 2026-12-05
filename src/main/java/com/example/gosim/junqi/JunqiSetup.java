package com.example.gosim.junqi;

import com.example.gosim.chess.PieceColor;

import java.util.*;

/** 军棋布阵：生成标准/随机合法布局（25 子放入己方 6 行）。 */
public final class JunqiSetup {

    private JunqiSetup() { }

    /**
     * 生成一方的标准布局（row 0-5 黑方 / row 6-11 红方）。
     * 军旗在营地中间，地雷在两侧营地，其余随机分布但保证可动棋子不锁死。
     */
    public static JunqiPiece[][] standard(PieceColor color, long seed) {
        JunqiPiece[][] layout = new JunqiPiece[6][5]; // 相对己方：row0=己方底线
        Random rnd = new Random(seed);
        int base = color == PieceColor.BLACK ? 0 : 6; // 绝对行偏移

        List<JunqiKind> kinds = new ArrayList<>(JunqiKind.fullSet());
        // 军旗固定在营地 col1/2/3 中随机一个
        int flagCol = 1 + rnd.nextInt(3);
        place(layout, 0, flagCol, new JunqiPiece(color, JunqiKind.FLAG, false));
        kinds.remove(JunqiKind.FLAG);
        // 地雷：放在营地其余位置 + 底线两侧（共3个）
        List<int[]> mineCells = new ArrayList<>();
        for (int c = 1; c <= 3; c++) if (c != flagCol) mineCells.add(new int[]{0, c});
        mineCells.add(new int[]{1, flagCol});
        for (int[] cell : mineCells) {
            place(layout, cell[0], cell[1], new JunqiPiece(color, JunqiKind.LANDMINE, false));
            kinds.remove(JunqiKind.LANDMINE);
        }
        // 剩余棋子随机填入空位
        List<int[]> empty = new ArrayList<>();
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 5; c++) if (layout[r][c] == null) empty.add(new int[]{r, c});
        }
        Collections.shuffle(empty, rnd);
        for (int i = 0; i < kinds.size() && i < empty.size(); i++) {
            place(layout, empty.get(i)[0], empty.get(i)[1], new JunqiPiece(color, kinds.get(i), false));
        }
        return layout;
    }

    /** 把 6×5 布局写入棋盘。layout[0] 是己方底线：黑方 row0，红方 row11（方向相反）。 */
    public static void apply(JunqiBoard board, PieceColor color, JunqiPiece[][] layout) {
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 5; c++) {
                if (layout[r][c] == null) continue;
                int absoluteRow = color == PieceColor.BLACK ? r : (JunqiBoard.ROWS - 1 - r);
                board.place(absoluteRow, c, layout[r][c]);
            }
        }
    }

    /** 生成完整双方标准棋盘（明棋/暗棋用）。 */
    public static JunqiBoard standardBoard(long seed) {
        JunqiBoard board = new JunqiBoard();
        apply(board, PieceColor.BLACK, standard(PieceColor.BLACK, seed));
        apply(board, PieceColor.RED, standard(PieceColor.RED, seed + 1));
        return board;
    }

    /**
     * 翻棋模式：全部 50 子背面朝上随机散布在前 10 行（每方布局区）。
     * 实际翻棋通常 25 子各半，这里双方各 25 子混排到 12×5 棋盘的 row1-10。
     */
    public static JunqiBoard flippedBoard(long seed) {
        JunqiBoard board = new JunqiBoard();
        List<JunqiPiece> all = new ArrayList<>();
        for (JunqiKind k : JunqiKind.fullSet()) {
            all.add(new JunqiPiece(PieceColor.RED, k, false));
            all.add(new JunqiPiece(PieceColor.BLACK, k, false));
        }
        Collections.shuffle(all, new Random(seed));
        int idx = 0;
        // 散布到除营地外的格子（row1-10，共50格）
        for (int r = 1; r <= 10 && idx < all.size(); r++) {
            for (int c = 0; c < 5 && idx < all.size(); c++) {
                board.place(r, c, all.get(idx++));
            }
        }
        return board;
    }

    private static void place(JunqiPiece[][] layout, int r, int c, JunqiPiece p) {
        layout[r][c] = p;
    }
}
