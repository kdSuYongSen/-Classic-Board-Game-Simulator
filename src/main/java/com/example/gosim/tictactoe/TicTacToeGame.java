package com.example.gosim.tictactoe;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 井字棋规则引擎：3×3 棋盘、横竖斜三连获胜、棋盘下满为和局。
 * <p>所有落子都走 {@link #play(int)}，非法位置返回 false 且状态不变；每步压一条撤销快照，
 * 因此「悔棋」能精确回到上一手（包括胜负状态与赢线）。</p>
 */
public final class TicTacToeGame {

    /** 局面标记：玩家执 X，AI 执 O（双人模式下两人各执一种）。 */
    public enum Mark { X, O }

    public enum Status { ONGOING, X_WON, O_WON, DRAW }

    public static final int SIZE = 3;
    public static final int CELLS = SIZE * SIZE;
    /** 八条三连线：三行、三列、两条对角线。 */
    private static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };

    private record Snapshot(Mark[] cells, Mark current, Status status, int[] line, int moves) {
    }

    private final Mark[] cells = new Mark[CELLS];
    private Mark current = Mark.X;
    private Status status = Status.ONGOING;
    private int[] winningLine = new int[0];
    private int moves;
    private final Deque<Snapshot> undoStack = new ArrayDeque<>();

    public Mark cell(int index) {
        return cells[index];
    }

    public Mark currentPlayer() {
        return current;
    }

    public Status status() {
        return status;
    }

    public int moves() {
        return moves;
    }

    public boolean isFinished() {
        return status != Status.ONGOING;
    }

    public boolean isWon() {
        return status == Status.X_WON || status == Status.O_WON;
    }

    public Mark winner() {
        return switch (status) {
            case X_WON -> Mark.X;
            case O_WON -> Mark.O;
            default -> null;
        };
    }

    /** 获胜的三个格子下标；和局/未结束返回空数组。 */
    public int[] winningLine() {
        return winningLine.clone();
    }

    public boolean canPlay(int index) {
        return !isFinished() && index >= 0 && index < CELLS && cells[index] == null;
    }

    /** 落子；返回 false 表示非法（占用、越界、棋局已结束）。 */
    public boolean play(int index) {
        if (!canPlay(index)) {
            return false;
        }
        undoStack.push(new Snapshot(cells.clone(), current, status, winningLine.clone(), moves));
        cells[index] = current;
        moves++;
        for (int[] line : LINES) {
            if (cells[line[0]] != null && cells[line[0]] == cells[line[1]] && cells[line[0]] == cells[line[2]]) {
                status = cells[line[0]] == Mark.X ? Status.X_WON : Status.O_WON;
                winningLine = line.clone();
                return true;
            }
        }
        if (moves == CELLS) {
            status = Status.DRAW;
        } else {
            current = current == Mark.X ? Mark.O : Mark.X;
        }
        return true;
    }

    public boolean play(int row, int col) {
        return play(row * SIZE + col);
    }

    /** 撤销一手；没有可撤销的返回 false。 */
    public boolean undo() {
        Snapshot previous = undoStack.poll();
        if (previous == null) {
            return false;
        }
        System.arraycopy(previous.cells(), 0, cells, 0, CELLS);
        current = previous.current();
        status = previous.status();
        winningLine = previous.line().clone();
        moves = previous.moves();
        return true;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public List<Integer> legalMoves() {
        List<Integer> out = new ArrayList<>();
        if (!isFinished()) {
            for (int i = 0; i < CELLS; i++) {
                if (cells[i] == null) {
                    out.add(i);
                }
            }
        }
        return out;
    }

    /** 重新开局。 */
    public void reset() {
        for (int i = 0; i < CELLS; i++) {
            cells[i] = null;
        }
        current = Mark.X;
        status = Status.ONGOING;
        winningLine = new int[0];
        moves = 0;
        undoStack.clear();
    }

    /** 拷贝局面（AI 搜索用，不带历史）。 */
    public TicTacToeGame copy() {
        TicTacToeGame copy = new TicTacToeGame();
        System.arraycopy(cells, 0, copy.cells, 0, CELLS);
        copy.current = current;
        copy.status = status;
        copy.winningLine = winningLine.clone();
        copy.moves = moves;
        return copy;
    }

    /** 局面指纹：AI 与测试用。 */
    public long stateKey() {
        long h = 0xcbf29ce484222325L;
        for (Mark mark : cells) {
            h = (h ^ (mark == null ? 0 : mark == Mark.X ? 1 : 2)) * 0x100000001b3L;
        }
        return h ^ (current == Mark.X ? 0x5bf03635L : 0x12345678L);
    }

    /** 局面文字描述（调试/日志）。 */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CELLS; i++) {
            sb.append(cells[i] == null ? "." : cells[i].name());
            if (i % SIZE == SIZE - 1) {
                sb.append('\n');
            }
        }
        sb.append(status.name()).append(' ').append(moves);
        return sb.toString();
    }
}
