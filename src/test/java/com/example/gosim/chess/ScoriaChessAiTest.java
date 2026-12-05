package com.example.gosim.chess;

import com.example.gosim.ai.Difficulty;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScoriaChessAiTest {

    @Test
    void engineIsAvailable() {
        try (ScoriaChessAi ai = new ScoriaChessAi()) {
            assertTrue(ai.available(), "内嵌 Scoria 引擎应可用");
            assertTrue(ai.name().contains("Scoria"));
        }
    }

    @Test
    void choosesLegalMoveFromStart() {
        try (ScoriaChessAi ai = new ScoriaChessAi()) {
            ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
            ChessMove move = ai.chooseMove(g, PieceColor.RED, Difficulty.EASY);
            assertNotNull(move, "引擎应返回一步走法");
            assertTrue(g.legalMoves().stream().anyMatch(m ->
                    ChessFen.toUci(m).equals(ChessFen.toUci(move))), "返回的走法必须合法");
        }
    }

    @Test
    void xiangqiFallsBackToNull() {
        try (ScoriaChessAi ai = new ScoriaChessAi()) {
            ChessGame g = new ChessGame(ChessVariant.XIANGQI);
            assertNull(ai.chooseMove(g, PieceColor.RED, Difficulty.NORMAL),
                    "中国象棋不支持 UCI，应返回 null 让调用方回退内置 AI");
        }
    }
}
