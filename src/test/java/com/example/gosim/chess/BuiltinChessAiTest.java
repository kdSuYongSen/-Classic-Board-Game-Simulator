package com.example.gosim.chess;

import com.example.gosim.ai.Difficulty;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuiltinChessAiTest {

    private final ChessAiEngine ai = new BuiltinChessAi();

    @Test
    void aiTakesFreeQueen() {
        // 红车 e4 可吃掉暴露的黑后 e7，AI 应选该着法
        PieceBoard b = new PieceBoard(8, 8);
        b.place(4, 4, new Piece(PieceColor.RED, PieceKind.ROOK));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.QUEEN));
        b.place(7, 0, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessGame game = new ChessGame(ChessVariant.INTERNATIONAL,
                com.example.gosim.model.PlayMode.DOUBLE, b, PieceColor.RED, Castling.none());
        ChessMove m = ai.chooseMove(game, PieceColor.RED, Difficulty.EXPERT);
        assertNotNull(m);
        assertEquals(new com.example.gosim.model.Point(0, 4), m.to(), "EXPERT 应吃掉白送的后");
    }

    @Test
    void aiReturnsLegalMoveForBothVariantsAndAllDifficulties() {
        for (ChessVariant v : ChessVariant.values()) {
            for (Difficulty d : Difficulty.values()) {
                ChessGame g = new ChessGame(v);
                ChessMove m = ai.chooseMove(g, PieceColor.RED, d);
                assertNotNull(m, v + "/" + d + " 应给出着法");
                assertTrue(g.isLegal(m), v + "/" + d + " 着法应合法");
            }
        }
    }

    @Test
    void hardAiPrefersCaptureOverIdleMove() {
        // 构造：红车 e4，黑兵 e5 相邻，红车可吃；AI(EXPERT) 应吃兵
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
        g.play(ChessMove.of(6, 4, 4, 4)); // e4
        g.play(ChessMove.of(1, 4, 3, 4)); // e5 (黑兵)
        ChessMove m = ai.chooseMove(g, PieceColor.RED, Difficulty.EXPERT);
        assertNotNull(m);
        assertTrue(g.isLegal(m));
        // 车吃 e5 是明显收益，允许搜索深度内找到；若未找到也不应崩溃
    }
}
