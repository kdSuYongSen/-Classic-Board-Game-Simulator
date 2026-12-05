package com.example.gosim.chess;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChessFenTest {

    @Test
    void initialFenForInternationalChess() {
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
        String fen = ChessFen.toFen(g);
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", fen);
    }

    @Test
    void fenForXiangqiIsNull() {
        ChessGame g = new ChessGame(ChessVariant.XIANGQI);
        assertNull(ChessFen.toFen(g));
    }

    @Test
    void uciConversion() {
        ChessMove m = ChessMove.of(6, 4, 4, 4); // e2e4
        assertEquals("e2e4", ChessFen.toUci(m));
        ChessMove back = ChessFen.fromUci("e2e4");
        assertNotNull(back);
        assertEquals(6, back.from().row());
        assertEquals(4, back.from().col());
        assertEquals(4, back.to().row());

        ChessMove promo = ChessFen.fromUci("e7e8q");
        assertNotNull(promo);
        assertTrue(promo.isPromotion());
        assertEquals(PieceKind.QUEEN, promo.promotion());
    }

    @Test
    void invalidUciReturnsNull() {
        assertNull(ChessFen.fromUci("xyz"));
        assertNull(ChessFen.fromUci("z9z9"));
    }
}
