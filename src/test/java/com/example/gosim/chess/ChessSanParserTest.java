package com.example.gosim.chess;

import com.example.gosim.model.Point;
import com.example.gosim.model.PlayMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChessSanParserTest {

    private ChessGame game() {
        return new ChessGame(ChessVariant.INTERNATIONAL, PlayMode.DOUBLE);
    }

    @Test
    void parsesPawnAndPieceMoves() {
        ChessGame g = game();
        ChessMoveParser.ParseResult e4 = ChessMoveParser.parse(g, "e4");
        assertTrue(e4.ok(), e4.message());
        assertEquals(new Point(6, 4), e4.move().from());
        assertEquals(new Point(4, 4), e4.move().to());

        g.play(e4.move()); // 轮到黑
        ChessMoveParser.ParseResult nf3 = ChessMoveParser.parse(g, "Nf3");
        assertFalse(nf3.ok(), "此时 Nf3 应是黑方走，黑马初始不能到 f3");

        ChessGame g2 = game();
        g2.play(ChessMove.of(6, 4, 4, 4)); // e4
        g2.play(ChessMove.of(1, 4, 3, 4)); // e5
        ChessMoveParser.ParseResult nf3b = ChessMoveParser.parse(g2, "Nf3");
        assertTrue(nf3b.ok(), nf3b.message());
        assertEquals(new Point(7, 6), nf3b.move().from(), "白马 g1");
        assertEquals(new Point(5, 5), nf3b.move().to(), "到 f3");
    }

    @Test
    void parsesCaptureAndCheckSuffix() {
        // 直接构造：白象 b5 可吃黑马 c6（坐标 row=8-rank）
        PieceBoard b = new PieceBoard(8, 8);
        b.place(3, 1, new Piece(PieceColor.RED, PieceKind.BISHOP));  // b5
        b.place(2, 2, new Piece(PieceColor.BLACK, PieceKind.KNIGHT)); // c6
        b.place(7, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL, PlayMode.DOUBLE,
                b, PieceColor.RED, Castling.none());
        ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, "Bxc6+");
        assertTrue(r.ok(), r.message());
        assertEquals(new Point(2, 2), r.move().to());
    }

    @Test
    void parsesCastling() {
        // 清出王翼，白方可短易位
        PieceBoard b = new PieceBoard(8, 8);
        b.place(7, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(7, 7, new Piece(PieceColor.RED, PieceKind.ROOK));
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL, PlayMode.DOUBLE,
                b, PieceColor.RED, Castling.all());
        ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, "O-O");
        assertTrue(r.ok(), r.message());
        assertEquals(new Point(7, 6), r.move().to());
        assertTrue(g.play(r.move()).ok());
        assertEquals(PieceKind.ROOK, g.board().get(7, 5).kind());
    }

    @Test
    void parsesPromotion() {
        PieceBoard b = new PieceBoard(8, 8);
        b.place(1, 4, new Piece(PieceColor.RED, PieceKind.PAWN));
        b.place(7, 0, new Piece(PieceColor.RED, PieceKind.KING));
        b.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL, PlayMode.DOUBLE,
                b, PieceColor.RED, Castling.none());
        ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, "e8=Q");
        assertTrue(r.ok(), r.message());
        assertEquals(PieceKind.QUEEN, r.move().promotion());
    }

    @Test
    void parsesDisambiguation() {
        // 两个马都能到 d7 时用 Nbd7 消歧
        PieceBoard b = new PieceBoard(8, 8);
        // 两马 b1(rank1,row7,col1) 与 f1(row7,col5) 都能到 d2(row6,col3)
        PieceBoard b2 = new PieceBoard(8, 8);
        b2.place(7, 1, new Piece(PieceColor.RED, PieceKind.KNIGHT));
        b2.place(7, 5, new Piece(PieceColor.RED, PieceKind.KNIGHT));
        b2.place(7, 4, new Piece(PieceColor.RED, PieceKind.KING));
        b2.place(0, 0, new Piece(PieceColor.BLACK, PieceKind.KING));
        ChessGame g2 = new ChessGame(ChessVariant.INTERNATIONAL, PlayMode.DOUBLE,
                b2, PieceColor.RED, Castling.none());
        ChessMoveParser.ParseResult r = ChessMoveParser.parse(g2, "Nbd2");
        assertTrue(r.ok(), r.message());
        assertEquals(new Point(7, 1), r.move().from(), "起始列 b 消歧");
    }

    @Test
    void parsedSanMovesAreLegal() {
        ChessGame g = game();
        for (String cmd : new String[]{"e4", "e5", "Nf3", "Nc6", "Bb5", "a6"}) {
            ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, cmd);
            assertTrue(r.ok(), cmd + " " + r.message());
            assertTrue(g.isLegal(r.move()));
            assertTrue(g.play(r.move()).ok());
        }
        assertEquals(6, g.moveCount());
    }

    @Test
    void rejectsIllegalSan() {
        ChessGame g = game();
        assertFalse(ChessMoveParser.parse(g, "e5").ok(), "初始兵不能到 e5");
        assertFalse(ChessMoveParser.parse(g, "Z9").ok());
        assertFalse(ChessMoveParser.parse(g, "马八进七").ok(), "国际象棋不接受中文记谱");
    }
}
