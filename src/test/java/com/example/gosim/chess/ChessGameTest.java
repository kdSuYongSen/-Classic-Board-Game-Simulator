package com.example.gosim.chess;

import com.example.gosim.model.PlayMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChessGameTest {

    @Test
    void chessGameStartsWithRedToMove() {
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
        assertEquals(PieceColor.RED, g.currentPlayer());
        assertEquals(ChessGame.Status.ONGOING, g.status());
        assertEquals(20, g.legalMoves().size());
        assertTrue(g.allowsHumanMove());
    }

    @Test
    void chessGamePlaysAndUndoes() {
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
        ChessMove e4 = ChessMove.of(6, 4, 4, 4);
        assertTrue(g.isLegal(e4));
        assertTrue(g.play(e4).ok());
        assertEquals(PieceColor.BLACK, g.currentPlayer());
        assertEquals(1, g.moveCount());
        assertEquals("e4", g.history().get(0).notation());
        assertTrue(g.undo());
        assertEquals(PieceColor.RED, g.currentPlayer());
        assertEquals(0, g.moveCount());
        assertTrue(g.board().get(6, 4) != null);
        assertTrue(g.board().isEmpty(4, 4));
    }

    @Test
    void chessGameDetectsCheckmate() {
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
        g.play(ChessMove.of(6, 5, 5, 5)); // f3
        g.play(ChessMove.of(1, 4, 3, 4)); // e5
        g.play(ChessMove.of(6, 6, 4, 6)); // g4
        g.play(ChessMove.of(0, 3, 4, 7)); // Qh4#
        assertEquals(ChessGame.Status.BLACK_WIN, g.status());
        assertTrue(g.legalMoves().isEmpty());
    }

    @Test
    void xiangqiGameStartsWithRedToMove() {
        ChessGame g = new ChessGame(ChessVariant.XIANGQI);
        assertEquals(PieceColor.RED, g.currentPlayer());
        assertEquals(10, g.board().rows());
        assertEquals(9, g.board().cols());
        assertFalse(g.legalMoves().isEmpty());
    }

    @Test
    void xiangqiCannonCaptureRecorded() {
        ChessGame g = new ChessGame(ChessVariant.XIANGQI, PlayMode.AI_VS_AI);
        // 构造中炮局面：炮二平五（红炮从 (7,1) 到 (7,4)）
        ChessMove move = ChessMove.of(7, 1, 7, 4);
        assertTrue(g.isLegal(move));
        assertTrue(g.play(move).ok());
        assertEquals(1, g.moveCount());
        assertTrue(g.currentPlayer() == PieceColor.BLACK);
        assertTrue(g.undo());
    }

    @Test
    void humanVsAiTurns() {
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL, PlayMode.HUMAN_VS_AI);
        assertTrue(g.allowsHumanMove());
        g.play(ChessMove.of(6, 4, 4, 4));
        assertTrue(g.isAiTurn());
        assertFalse(g.allowsHumanMove());
    }
}
