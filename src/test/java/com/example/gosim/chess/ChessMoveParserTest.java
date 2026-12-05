package com.example.gosim.chess;

import com.example.gosim.model.Point;
import com.example.gosim.model.PlayMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChessMoveParserTest {

    private ChessGame game() {
        return new ChessGame(ChessVariant.XIANGQI, PlayMode.DOUBLE);
    }

    @Test
    void parsesAllThreeNumberFormats() {
        String[] commands = {"炮二平五", "炮2平5", "炮二平5", "砲二平五"};
        for (String cmd : commands) {
            ChessGame g = game();
            ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, cmd);
            assertTrue(r.ok(), cmd + " 应解析成功：" + r.message());
            assertEquals(new Point(7, 1), r.move().from(), cmd);
            assertEquals(new Point(7, 4), r.move().to(), cmd);
        }
    }

    @Test
    void parsesMixedScriptHorseMove() {
        // 马八进七：红马从 (9,7) 走到 (7,6)
        ChessGame g = game();
        for (String cmd : new String[]{"马8进7", "马八进七", "马八进7", "馬8進7"}) {
            ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, cmd);
            assertTrue(r.ok(), cmd + " 应解析成功：" + r.message());
            assertEquals(new Point(9, 7), r.move().from(), cmd);
            assertEquals(new Point(7, 6), r.move().to(), cmd);
        }
    }

    @Test
    void parsedMoveIsActuallyLegal() {
        ChessGame g = game();
        ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, "兵三进一");
        assertTrue(r.ok());
        assertTrue(g.isLegal(r.move()));
        assertTrue(g.play(r.move()).ok());
    }

    @Test
    void rejectsInvalidCommands() {
        ChessGame g = game();
        assertFalse(ChessMoveParser.parse(g, "").ok());
        assertFalse(ChessMoveParser.parse(g, "马八吃七").ok());
        assertFalse(ChessMoveParser.parse(g, "马八进七 Additional").ok());
        assertFalse(ChessMoveParser.parse(g, "车5进1").ok(), "初始布局车5进1非法");
    }

    @Test
    void blackSideUsesArabicNumbering() {
        // 黑方先走：马8进7（黑方列号 8 → col 1），黑马从 (0,1) 到 (2,2)
        ChessGame g = new ChessGame(ChessVariant.XIANGQI, PlayMode.DOUBLE);
        g.play(ChessMove.of(7, 1, 7, 4)); // 红炮二平五，轮到黑
        ChessMoveParser.ParseResult r = ChessMoveParser.parse(g, "马8进7");
        assertTrue(r.ok(), r.message());
        assertEquals(new Point(0, 1), r.move().from());
        assertEquals(new Point(2, 2), r.move().to());
    }

    @Test
    void chessVariantIsRejected() {
        ChessGame g = new ChessGame(ChessVariant.INTERNATIONAL);
        assertFalse(ChessMoveParser.parse(g, "马八进七").ok());
    }
}
