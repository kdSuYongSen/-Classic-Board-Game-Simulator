package com.example.gosim.checkers;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HexBoardTest {
    @Test
    void boardHas121Cells() {
        assertEquals(121, HexBoard.cells().size());
    }

    @Test
    void sixHomesHaveTenEach() {
        for (int i = 0; i < 6; i++) {
            assertEquals(10, HexBoard.home(i).size(), "家" + i + "应有10格");
        }
        int total = 0;
        for (int i = 0; i < 6; i++) total += HexBoard.home(i).size();
        assertEquals(60, total);
    }

    @Test
    void oppositeHome() {
        assertEquals(3, HexBoard.oppositeHome(0));
        assertEquals(0, HexBoard.oppositeHome(3));
        assertEquals(5, HexBoard.oppositeHome(2));
    }

    @Test
    void neighborsOnBoard() {
        // 中心格 (0,0) 六个邻居都应在棋盘上
        HexBoard.Cell c = new HexBoard.Cell(0, 0);
        for (int d = 0; d < 6; d++) {
            assertTrue(HexBoard.onBoard(HexBoard.neighbor(c, d)), "方向" + d + "邻居应在棋盘");
        }
    }

    @Test
    void distanceWorks() {
        assertEquals(1, HexBoard.distance(new HexBoard.Cell(0,0), new HexBoard.Cell(1,0)));
        assertEquals(2, HexBoard.distance(new HexBoard.Cell(0,0), new HexBoard.Cell(2,0)));
        assertEquals(16, HexBoard.distance(new HexBoard.Cell(8,-4), new HexBoard.Cell(-8,4)));
    }
}
