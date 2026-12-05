package com.example.gosim.core;

import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UndoDeleteTest {

    @Test
    void undoDeleteRestoresStoneAndRecord() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        game.play(4, 4); // 黑
        game.play(3, 3); // 白
        assertTrue(game.removeStone(4, 4).ok());
        assertEquals(1, game.moves().size());
        assertTrue(game.canUndoDelete());

        Game.PlayResult result = game.undoDelete();
        assertTrue(result.ok());
        assertEquals(Stone.BLACK, game.board().get(4, 4));
        assertEquals(2, game.moves().size());
        assertFalse(game.canUndoDelete());
    }

    @Test
    void undoDeleteDoesNotAffectUndoHistory() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        game.play(4, 4);
        game.play(3, 3);
        game.removeStone(4, 4);
        assertTrue(game.undoDelete().ok());

        // 全局悔棋仍可用，回到删子前快照（两手都在），不受撤销删子影响
        assertTrue(game.undo());
        assertEquals(Stone.BLACK, game.board().get(4, 4));
        assertEquals(Stone.WHITE, game.board().get(3, 3));
        assertEquals(2, game.moves().size());
    }

    @Test
    void newMoveClearsDeleteUndo() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        game.play(4, 4);
        game.play(3, 3);
        game.removeStone(4, 4);
        assertTrue(game.canUndoDelete());
        game.play(5, 5); // 新一轮落子后，旧的删子撤销失效
        assertFalse(game.canUndoDelete());
        assertFalse(game.undoDelete().ok());
    }

    @Test
    void multipleDeletesUndoInReverseOrder() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        game.play(1, 1);
        game.play(2, 2);
        game.play(3, 3);
        game.removeStone(1, 1);
        game.removeStone(2, 2);
        assertEquals(1, game.moves().size());

        assertTrue(game.undoDelete().ok());
        assertEquals(Stone.WHITE, game.board().get(2, 2));
        assertTrue(game.undoDelete().ok());
        assertEquals(Stone.BLACK, game.board().get(1, 1));
        assertEquals(3, game.moves().size());
    }
}
