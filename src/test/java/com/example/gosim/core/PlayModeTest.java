package com.example.gosim.core;

import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayModeTest {

    @Test
    void singleModeAllowsRightClickRemove() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        assertTrue(game.play(4, 4).ok());
        assertEquals(Stone.WHITE, game.currentPlayer());
        assertTrue(game.board().get(4, 4) == Stone.BLACK);

        Game.PlayResult removed = game.removeStone(4, 4);
        assertTrue(removed.ok());
        assertTrue(game.board().isEmpty(4, 4));
        assertEquals(0, game.moves().size());
        assertEquals(Stone.WHITE, game.currentPlayer(), "删子不改变行棋方");
    }

    @Test
    void otherModesRejectRemove() {
        for (PlayMode mode : new PlayMode[]{PlayMode.DOUBLE, PlayMode.HUMAN_VS_AI,
                PlayMode.AI_VS_AI, PlayMode.SPECTATE}) {
            Game game = new Game(9, GameMode.GOMOKU, mode);
            game.play(4, 4);
            assertFalse(game.removeStone(4, 4).ok(), mode + " 不应允许删子");
        }
    }

    @Test
    void aiTurnDetectionPerMode() {
        Game humanVsAi = new Game(9, GameMode.GOMOKU, PlayMode.HUMAN_VS_AI);
        assertTrue(humanVsAi.allowsHumanMove(), "人执黑先手");
        assertFalse(humanVsAi.isAiTurn());
        humanVsAi.play(0, 0);
        assertFalse(humanVsAi.allowsHumanMove(), "轮到 AI 执白");
        assertTrue(humanVsAi.isAiTurn());

        Game aiVsAi = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        assertTrue(aiVsAi.isAiTurn());
        assertFalse(aiVsAi.allowsHumanMove());

        Game spectate = new Game(9, GameMode.GOMOKU, PlayMode.SPECTATE);
        assertTrue(spectate.isAiTurn());
        assertFalse(spectate.allowsHumanMove());

        Game single = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        assertTrue(single.allowsHumanMove());
        assertFalse(single.isAiTurn());
    }

    @Test
    void undoRestoresRemovedStone() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        game.play(3, 3);
        game.play(4, 4);
        game.removeStone(3, 3);
        assertEquals(1, game.moves().size());
        assertTrue(game.undo());
        assertEquals(Stone.BLACK, game.board().get(3, 3));
        assertEquals(2, game.moves().size());
    }
}
