package com.example.gosim.rules;

import com.example.gosim.model.Board;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RulesTest {

    @Test
    void gomokuDetectsFiveInARowInAllDirections() {
        Board board = new Board(15);
        for (int c = 0; c < 4; c++) {
            board.place(7, c, Stone.BLACK);
        }
        assertFalse(GomokuRule.isWin(board, 7, 3, Stone.BLACK));
        board.place(7, 4, Stone.BLACK);
        assertTrue(GomokuRule.isWin(board, 7, 4, Stone.BLACK));

        Board diagonal = new Board(15);
        for (int i = 0; i < 5; i++) {
            diagonal.place(i, i, Stone.WHITE);
        }
        assertTrue(GomokuRule.isWin(diagonal, 4, 4, Stone.WHITE));
    }

    @Test
    void groupAndLibertiesWork() {
        Board board = new Board(9);
        board.place(0, 0, Stone.BLACK);
        board.place(0, 1, Stone.BLACK);
        Set<Point> group = CaptureRule.group(board, 0, 0);
        assertEquals(2, group.size());
        assertEquals(3, CaptureRule.liberties(board, group)); // (1,0)、(1,1)、(0,2)
    }

    @Test
    void captureRemovesGroupWithNoLiberties() {
        Board board = new Board(9);
        board.place(0, 1, Stone.WHITE);
        board.place(1, 0, Stone.WHITE);
        // 黑下 (0,0) 后白 (0,1) 与 (1,0) 尚有其他气？角上两白各剩气，检查完整包围
        board.place(1, 1, Stone.BLACK);
        board.place(0, 2, Stone.BLACK);
        board.place(2, 0, Stone.BLACK);
        int captured = CaptureRule.placeAndCapture(board, 0, 0, Stone.BLACK);
        // (0,1) 气被 (1,1)(0,2)(0,0) 封死，(1,0) 仍有 (2,0)? 被占、(1,1)被占、(0,0)黑 → 也无气
        assertEquals(2, captured);
        assertEquals(Stone.EMPTY, board.get(0, 1));
        assertEquals(Stone.EMPTY, board.get(1, 0));
        assertEquals(Stone.BLACK, board.get(0, 0));
    }

    @Test
    void suicideIsRejected() {
        Board board = new Board(5);
        board.place(0, 1, Stone.WHITE);
        board.place(1, 0, Stone.WHITE);
        // 黑下 (0,0) 会使自身无气，且未提对方
        int result = CaptureRule.placeAndCapture(board, 0, 0, Stone.BLACK);
        assertEquals(-1, result);
        assertEquals(Stone.EMPTY, board.get(0, 0));
    }

    @Test
    void territoryCountsCornersAndCaptures() {
        Board board = new Board(5);
        // 左上角用黑棋围住 (0,0)
        board.place(0, 1, Stone.BLACK);
        board.place(1, 0, Stone.BLACK);
        // 右下角用白棋围住 (4,4)
        board.place(4, 3, Stone.WHITE);
        board.place(3, 4, Stone.WHITE);
        TerritoryScorer.Score score = TerritoryScorer.score(board, 2, 1);
        assertEquals(1, score.blackTerritory());
        assertEquals(1, score.whiteTerritory());
        assertEquals(3, score.blackTotal());
        assertEquals(2, score.whiteTotal());
        assertEquals(1, score.margin());
        assertEquals("黑棋胜 1 目", score.winnerDescription());
    }
}
