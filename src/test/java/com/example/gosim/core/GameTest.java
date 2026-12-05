package com.example.gosim.core;

import com.example.gosim.model.GameMode;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameTest {

    @Test
    void gomokuWinAndUndo() {
        Game game = new Game(15, GameMode.GOMOKU);
        // 黑白交替：黑在第 7 行连五，白穿插在第 8 行
        for (int c = 0; c < 4; c++) {
            assertTrue(game.play(7, c).ok());
            game.play(8, c);
        }
        assertEquals(Game.Status.ONGOING, game.status());
        Game.PlayResult win = game.play(7, 4);
        assertTrue(win.ok());
        assertEquals(Game.Status.BLACK_WIN, game.status());
        assertFalse(game.play(0, 0).ok(), "结束后不能继续落子");

        assertTrue(game.undo());
        assertEquals(Game.Status.ONGOING, game.status());
        assertEquals(8, game.moves().size()); // 黑4 + 白4，第9手被撤销
    }

    @Test
    void captureModeCountsCaptures() {
        Game game = new Game(9, GameMode.CAPTURE);
        game.play(1, 1); // 黑
        game.play(0, 1); // 白
        game.play(0, 2); // 黑
        game.play(1, 0); // 白
        game.play(2, 0); // 黑
        game.play(8, 8); // 白
        Game.PlayResult capture = game.play(0, 0); // 黑提掉两白
        assertTrue(capture.ok());
        assertEquals(2, capture.captured());
        assertEquals(2, game.blackCaptures());
        assertEquals(2, game.stepCaptures().get(game.stepCaptures().size() - 1));
    }

    @Test
    void territoryPassEndsGame() {
        Game game = new Game(9, GameMode.TERRITORY);
        game.play(0, 0);
        assertTrue(game.pass().ok()); // 白停一手，轮到黑
        assertEquals(Stone.BLACK, game.currentPlayer());
        Game.PlayResult end = game.pass(); // 黑也停一手，终局
        assertTrue(end.ok());
        assertTrue(game.status() != Game.Status.ONGOING);
    }

    @Test
    void undoRestoresCapturesAndLastMove() {
        Game game = new Game(9, GameMode.CAPTURE);
        game.play(1, 1);
        game.play(0, 1);
        game.play(0, 2);
        game.play(1, 0);
        game.play(2, 0);
        game.play(8, 8);
        game.play(0, 0);
        assertEquals(2, game.blackCaptures());
        assertNotNull(game.lastMove());
        assertTrue(game.undo());
        assertEquals(0, game.blackCaptures());
        assertEquals(new com.example.gosim.model.Point(8, 8), game.lastMove());
    }
}
