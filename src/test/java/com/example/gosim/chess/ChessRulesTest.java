package com.example.gosim.chess;

import com.example.gosim.model.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChessRulesTest {

    @Test
    void initialBoardHas32Pieces() {
        PieceBoard b = ChessRules.initialBoard();
        assertEquals(8, b.rows());
        assertEquals(8, b.cols());
        assertEquals(16, b.findAll(PieceColor.RED).size());
        assertEquals(16, b.findAll(PieceColor.BLACK).size());
        assertEquals(PieceKind.KING, b.get(7, 4).kind());
        assertEquals(PieceKind.KING, b.get(0, 4).kind());
    }

    @Test
    void initialPositionHas20LegalMovesPerSide() {
        assertEquals(20, ChessRules.legalMoves(ChessRules.initialBoard(), PieceColor.RED, Castling.all()).size());
        assertEquals(20, ChessRules.legalMoves(ChessRules.initialBoard(), PieceColor.BLACK, Castling.all()).size());
    }

    @Test
    void pawnCapturesDiagonallyNotStraight() {
        PieceBoard b = new PieceBoard(8, 8);
        b.place(4, 4, new Piece(PieceColor.RED, PieceKind.PAWN));
        b.place(3, 3, new Piece(PieceColor.BLACK, PieceKind.PAWN));
        b.place(7, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.KING));
        List<ChessMove> moves = ChessRules.legalMoves(b, PieceColor.RED, Castling.none());
        assertTrue(moves.stream().anyMatch(m -> m.to().equals(new Point(3, 3))), "应能斜吃");
        assertTrue(moves.stream().anyMatch(m -> m.to().equals(new Point(3, 4))), "应能前进");
        assertFalse(moves.stream().anyMatch(m -> m.to().equals(new Point(2, 4))), "不能直吃");
    }

    @Test
    void knightLeaps() {
        PieceBoard b = new PieceBoard(8, 8);
        b.place(4, 4, new Piece(PieceColor.RED, PieceKind.KNIGHT));
        b.place(7, 7, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.KING));
        List<ChessMove> moves = ChessRules.legalMoves(b, PieceColor.RED, Castling.none());
        long knightMoves = moves.stream().filter(m -> m.from().equals(new Point(4, 4))).count();
        assertTrue(moves.stream().anyMatch(m -> m.to().equals(new Point(2, 5))));
        assertEquals(8, knightMoves);
    }

    @Test
    void kingsCannotMoveIntoCheck() {
        PieceBoard b = new PieceBoard(8, 8);
        b.place(4, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.ROOK)); // 控制第 4 列
        b.place(7, 7, new Piece(PieceColor.BLACK, PieceKind.KING));
        List<ChessMove> moves = ChessRules.legalMoves(b, PieceColor.RED, Castling.none());
        assertFalse(moves.stream().anyMatch(m -> m.to().col() == 4), "王不能留在被攻击列");
    }

    @Test
    void scholarsMateIsCheckmate() {
        // 傻瓜将死：f3 e5 g4 Qh4#
        PieceBoard b = ChessRules.initialBoard();
        Castling cs = Castling.all();
        b = ChessRules.apply(b, ChessMove.of(6, 5, 5, 5), cs).board(); // f3
        b = ChessRules.apply(b, ChessMove.of(1, 4, 3, 4), cs).board(); // e5
        b = ChessRules.apply(b, ChessMove.of(6, 6, 4, 6), cs).board(); // g4
        b = ChessRules.apply(b, ChessMove.of(0, 3, 4, 7), cs).board(); // Qh4#
        assertEquals(ChessRules.Outcome.CHECKMATE, ChessRules.outcome(b, PieceColor.RED, Castling.none()));
    }

    @Test
    void promotionCreatesQueen() {
        PieceBoard b = new PieceBoard(8, 8);
        b.place(1, 0, new Piece(PieceColor.RED, PieceKind.PAWN));
        b.place(7, 7, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 7, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessMove promo = ChessMove.promote(1, 0, 0, 0, PieceKind.QUEEN);
        ChessRules.Applied applied = ChessRules.apply(b, promo, Castling.none());
        assertEquals(PieceKind.QUEEN, applied.board().get(0, 0).kind());
    }

    @Test
    void castlingMovesRook() {
        PieceBoard b = new PieceBoard(8, 8);
        b.place(7, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(7, 7, new Piece(PieceColor.RED, PieceKind.ROOK));
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessMove castle = ChessMove.of(7, 4, 7, 6);
        assertTrue(ChessRules.legalMoves(b, PieceColor.RED, Castling.all()).contains(castle));
        ChessRules.Applied applied = ChessRules.apply(b, castle, Castling.all());
        assertEquals(PieceKind.KING, applied.board().get(7, 6).kind());
        assertEquals(PieceKind.ROOK, applied.board().get(7, 5).kind());
        assertNull(applied.board().get(7, 7));
    }
}
