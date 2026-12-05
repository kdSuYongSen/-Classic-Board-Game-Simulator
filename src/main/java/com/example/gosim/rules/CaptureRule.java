package com.example.gosim.rules;

import com.example.gosim.i18n.I18n;
import com.example.gosim.model.Board;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/** 围棋式提子规则：气为 0 的连通块被提掉，禁止自杀。 */
public final class CaptureRule {

    private CaptureRule() {
    }

    /** 找到与 (row,col) 同色且四连通的所有点；空点返回空集。 */
    public static Set<Point> group(Board board, int row, int col) {
        Stone color = board.get(row, col);
        if (color == Stone.EMPTY) {
            return Set.of();
        }
        Set<Point> seen = new HashSet<>();
        Deque<Point> queue = new ArrayDeque<>();
        Point start = new Point(row, col);
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            for (Point nb : board.neighbors(p.row(), p.col())) {
                if (!seen.contains(nb) && board.get(nb.row(), nb.col()) == color) {
                    seen.add(nb);
                    queue.add(nb);
                }
            }
        }
        return seen;
    }

    /** 一个棋块相邻的空格数（气）。 */
    public static int liberties(Board board, Set<Point> group) {
        Set<Point> liberties = new HashSet<>();
        for (Point p : group) {
            for (Point nb : board.neighbors(p.row(), p.col())) {
                if (board.get(nb.row(), nb.col()) == Stone.EMPTY) {
                    liberties.add(nb);
                }
            }
        }
        return liberties.size();
    }

    /**
     * 在棋盘上落子并提掉无气的对方棋块。
     *
     * @return 被提掉的对方子数；返回 -1 表示自杀（棋盘不被修改）
     */
    public static int placeAndCapture(Board board, int row, int col, Stone stone) {
        if (!board.isEmpty(row, col)) {
            throw new IllegalArgumentException(I18n.t("rules.err.badPoint"));
        }
        Board trial = board.copy();
        trial.place(row, col, stone);

        Stone opponent = stone.opposite();
        int captured = 0;
        for (Point nb : board.neighbors(row, col)) {
            if (trial.get(nb.row(), nb.col()) != opponent) {
                continue;
            }
            Set<Point> enemyGroup = group(trial, nb.row(), nb.col());
            if (liberties(trial, enemyGroup) == 0) {
                for (Point p : enemyGroup) {
                    trial.remove(p.row(), p.col());
                    captured++;
                }
            }
        }

        Set<Point> ownGroup = group(trial, row, col);
        if (captured == 0 && liberties(trial, ownGroup) == 0) {
            return -1; // 自杀，放弃本次落子
        }

        board.copyFrom(trial);
        return captured;
    }
}
