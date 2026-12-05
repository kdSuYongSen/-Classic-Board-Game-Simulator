package com.example.gosim.model;

import com.example.gosim.i18n.I18n;
import java.util.ArrayList;
import java.util.List;

/** 方形棋盘，坐标从左上角 (0,0) 起。 */
public final class Board {

    private final int size;
    private final Stone[][] grid;

    public Board(int size) {
        if (size < 5 || size > 25) {
            throw new IllegalArgumentException(I18n.t("model.err.badSize", 5, 25));
        }
        this.size = size;
        this.grid = new Stone[size][size];
        clear();
    }

    public int size() {
        return size;
    }

    public void clear() {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                grid[r][c] = Stone.EMPTY;
            }
        }
    }

    public boolean inBounds(int row, int col) {
        return row >= 0 && row < size && col >= 0 && col < size;
    }

    public Stone get(int row, int col) {
        checkBounds(row, col);
        return grid[row][col];
    }

    public boolean isEmpty(int row, int col) {
        return inBounds(row, col) && grid[row][col] == Stone.EMPTY;
    }

    public void place(int row, int col, Stone stone) {
        checkBounds(row, col);
        if (stone == null || stone == Stone.EMPTY) {
            throw new IllegalArgumentException(I18n.t("model.err.emptyStone"));
        }
        if (grid[row][col] != Stone.EMPTY) {
            throw new IllegalArgumentException(I18n.t("model.err.occupiedAt", row, col));
        }
        grid[row][col] = stone;
    }

    public void remove(int row, int col) {
        checkBounds(row, col);
        grid[row][col] = Stone.EMPTY;
    }

    public List<Point> neighbors(int row, int col) {
        List<Point> result = new ArrayList<>(4);
        addIfValid(result, row + 1, col);
        addIfValid(result, row - 1, col);
        addIfValid(result, row, col + 1);
        addIfValid(result, row, col - 1);
        return result;
    }

    public boolean isFull() {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (grid[r][c] == Stone.EMPTY) {
                    return false;
                }
            }
        }
        return true;
    }

    public int count(Stone stone) {
        int n = 0;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (grid[r][c] == stone) {
                    n++;
                }
            }
        }
        return n;
    }

    public Board copy() {
        Board copy = new Board(size);
        copy.copyFrom(this);
        return copy;
    }

    public void copyFrom(Board other) {
        if (other.size != size) {
            throw new IllegalArgumentException(I18n.t("model.err.sizeMismatch"));
        }
        for (int r = 0; r < size; r++) {
            System.arraycopy(other.grid[r], 0, grid[r], 0, size);
        }
    }

    private void addIfValid(List<Point> list, int row, int col) {
        if (inBounds(row, col)) {
            list.add(new Point(row, col));
        }
    }

    private void checkBounds(int row, int col) {
        if (!inBounds(row, col)) {
            throw new IndexOutOfBoundsException(I18n.t("model.err.outOfBoundsAt", row, col));
        }
    }
}
