package com.example.gosim.analysis;

import com.example.gosim.model.Board;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 「按线增量评分」与「全盘棋形评分」必须严格等价。
 *
 * <p>AI 优化把逐点试算从「全盘重扫」换成了「只扫经过该点的四条线」，
 * 这一步如果算错，AI 会安静地下出坏棋——比崩溃更难发现。这里用随机局面把两种算法的
 * 差值逐一比对，任何一处算漏都会立刻暴露。</p>
 */
class WinRateAnalyzerLineScoreTest {

    @Test
    void lineDeltaEqualsFullBoardDeltaOnRandomBoards() {
        Stone[] palette = {Stone.EMPTY, Stone.BLACK, Stone.WHITE};
        for (int seed = 0; seed < 8; seed++) {
            Random random = new Random(seed);
            Board board = new Board(9);
            for (int r = 0; r < 9; r++) {
                for (int c = 0; c < 9; c++) {
                    Stone stone = palette[random.nextInt(3)];
                    if (stone != Stone.EMPTY) {
                        board.place(r, c, stone);
                    }
                }
            }
            for (int r = 0; r < 9; r++) {
                for (int c = 0; c < 9; c++) {
                    if (!board.isEmpty(r, c)) {
                        continue;
                    }
                    for (Stone color : new Stone[]{Stone.BLACK, Stone.WHITE}) {
                        Board after = board.copy();
                        after.place(r, c, color);
                        double fullDelta = WinRateAnalyzer.shapeScore(after, color)
                                - WinRateAnalyzer.shapeScore(board, color);
                        double lineDelta = WinRateAnalyzer.linesThroughScore(after, color, r, c)
                                - WinRateAnalyzer.linesThroughScore(board, color, r, c);
                        assertEquals(fullDelta, lineDelta, 1e-9,
                                "seed " + seed + " 落点 (" + r + "," + c + ") 颜色 " + color);
                    }
                }
            }
        }
    }

    @Test
    void emptyBoardScoresZero() {
        Board board = new Board(15);
        assertEquals(0.0, WinRateAnalyzer.linesThroughScore(board, Stone.BLACK, 7, 7), 1e-9);
        assertEquals(0.0, WinRateAnalyzer.shapeScore(board, Stone.BLACK), 1e-9);
    }
}
