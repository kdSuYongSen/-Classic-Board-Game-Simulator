package com.example.gosim.rules;

import com.example.gosim.model.Board;
import com.example.gosim.model.Stone;

/** 五子棋规则：四个方向任意连续五子即胜。 */
public final class GomokuRule {

    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private GomokuRule() {
    }

    public static boolean isWin(Board board, int row, int col, Stone stone) {
        for (int[] dir : DIRECTIONS) {
            int count = 1
                    + countDirection(board, row, col, dir[0], dir[1], stone)
                    + countDirection(board, row, col, -dir[0], -dir[1], stone);
            if (count >= 5) {
                return true;
            }
        }
        return false;
    }

    /** 返回以 (row,col) 为中心、指定方向上的最长连续同色子数（不含中心）。 */
    public static int countDirection(Board board, int row, int col, int dr, int dc, Stone stone) {
        int count = 0;
        int r = row + dr;
        int c = col + dc;
        while (board.inBounds(r, c) && board.get(r, c) == stone) {
            count++;
            r += dr;
            c += dc;
        }
        return count;
    }
}
