package com.example.gosim.ai;

import com.example.gosim.core.Game;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiPlayerTest {

    @Test
    void aiReturnsLegalEmptyPoint() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        AiPlayer.Decision decision = AiPlayer.decide(game, Stone.BLACK);
        assertNotNull(decision);
        Point point = decision.point();
        assertTrue(game.board().isEmpty(point.row(), point.col()));
        assertTrue(point.row() >= 0 && point.row() < 9);
        assertTrue(point.col() >= 0 && point.col() < 9);
    }

    @Test
    void aiTakesImmediateWin() {
        Game game = new Game(15, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        // 黑棋已有 (7,0..3)，AI 执黑应下 (7,4) 连五
        for (int c = 0; c < 4; c++) {
            game.play(7, c);
            game.play(12, c);
        }
        // 当前轮到黑棋
        assertEquals(Stone.BLACK, game.currentPlayer());
        AiPlayer.Decision decision = AiPlayer.decide(game, Stone.BLACK);
        assertNotNull(decision);
        assertEquals(new Point(7, 4), decision.point());
        game.play(decision.point().row(), decision.point().col());
        assertEquals(Game.Status.BLACK_WIN, game.status());
    }

    @Test
    void aiBlocksOpponentImmediateWin() {
        Game game = new Game(15, GameMode.GOMOKU, PlayMode.HUMAN_VS_AI);
        // 白棋已有 (7,0..3)，轮到黑(AI)必须堵 (7,4)；黑棋分散放置避免自己也有连五点
        game.play(12, 0);
        game.play(7, 0);
        game.play(11, 2);
        game.play(7, 1);
        game.play(13, 4);
        game.play(7, 2);
        game.play(11, 6);
        game.play(7, 3);
        assertEquals(Stone.BLACK, game.currentPlayer());
        Point point = AiPlayer.bestMove(game, Stone.BLACK);
        assertNotNull(point);
        assertEquals(new Point(7, 4), point);
    }

    @Test
    void aiVsAiGameProgresses() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        for (int i = 0; i < 10; i++) {
            assertTrue(game.isAiTurn());
            Point point = AiPlayer.bestMove(game, game.currentPlayer());
            assertNotNull(point);
            assertTrue(game.play(point.row(), point.col()).ok());
        }
        assertTrue(game.moves().size() >= 10);
    }
}
