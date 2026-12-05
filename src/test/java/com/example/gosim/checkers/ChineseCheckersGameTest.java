package com.example.gosim.checkers;

import com.example.gosim.chess.PieceColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChineseCheckersGameTest {

    private HexBoard.Cell c(int q, int r) { return new HexBoard.Cell(q, r); }

    @Test
    void setupPlaces10PerSide() {
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        int red = 0, black = 0;
        for (PieceColor p : g.pieces().values()) {
            if (p == PieceColor.RED) red++; else black++;
        }
        assertEquals(10, red);
        assertEquals(10, black);
        assertEquals(PieceColor.RED, g.current());
    }

    @Test
    void singleStepAndJump() {
        // 构造干净局面
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        clearBoard(g);
        setPiece(g, c(0,0), PieceColor.RED);
        // 无阻挡：六个相邻空格可走
        List<HexBoard.Cell> reach = g.reachable(c(0,0));
        assertEquals(6, reach.size(), "中心格6个相邻空位");

        // 加一枚相邻黑子，其后空格可跳
        setPiece(g, c(1,0), PieceColor.BLACK);
        List<HexBoard.Cell> reach2 = g.reachable(c(0,0));
        assertTrue(reach2.contains(c(2,0)), "应能跳过黑子落到(2,0)");
    }

    @Test
    void chainJump() {
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        clearBoard(g);
        setPiece(g, c(0,0), PieceColor.RED);
        setPiece(g, c(1,0), PieceColor.BLACK);
        setPiece(g, c(3,0), PieceColor.BLACK);
        List<HexBoard.Cell> reach = g.reachable(c(0,0));
        assertTrue(reach.contains(c(2,0)), "第一跳落点");
        assertTrue(reach.contains(c(4,0)), "连跳到(4,0)");
    }

    @Test
    void moveSwitchesTurnAndScore() {
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        clearBoard(g);
        setPiece(g, c(0,0), PieceColor.RED);
        setPiece(g, c(-8,4), PieceColor.BLACK); // 对手留在自己家
        assertTrue(g.move(c(0,0), c(1,0)));
        assertEquals(PieceColor.BLACK, g.current(), "走后换手");
        assertFalse(g.isFinished());
    }

    @Test
    void winWhenAllTenInTargetHome() {
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        clearBoard(g);
        // 红方9子已在目标家3，1子在家3边缘相邻格，走一步进家即胜
        int placed = 0;
        for (HexBoard.Cell cell : HexBoard.home(3)) {
            if (placed < 9) { setPiece(g, cell, PieceColor.RED); placed++; }
        }
        // 找一个不在家3但与家3相邻的空格放大红子
        HexBoard.Cell from = null, to = null;
        for (HexBoard.Cell cell : HexBoard.home(3)) {
            if (g.pieceAt(cell) != null) continue;
            for (int d = 0; d < 6; d++) {
                HexBoard.Cell adj = HexBoard.neighbor(cell, d);
                if (HexBoard.onBoard(adj) && !HexBoard.inHome(adj, 3) && !g.pieces().containsKey(adj)) {
                    from = adj; to = cell; break;
                }
            }
            if (from != null) break;
        }
        setPiece(g, from, PieceColor.RED);
        setCurrent(g, PieceColor.RED);
        assertTrue(g.move(from, to));
        assertEquals(PieceColor.RED, g.winner());
        assertTrue(g.isFinished());
    }

    @Test
    void aiCanAct() {
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        assertTrue(g.aiAct(), "AI 应能走一步");
        assertNotEquals(PieceColor.RED, g.current());
    }


    private void setCurrent(ChineseCheckersGame g, PieceColor color) {
        try {
            java.lang.reflect.Field f = ChineseCheckersGame.class.getDeclaredField("current");
            f.setAccessible(true);
            f.set(g, color);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    // 反射辅助：清空/放子
    private void clearBoard(ChineseCheckersGame g) {
        try {
            java.lang.reflect.Field f = ChineseCheckersGame.class.getDeclaredField("pieces");
            f.setAccessible(true);
            ((java.util.Map<?,?>) f.get(g)).clear();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    @SuppressWarnings("unchecked")
    private void setPiece(ChineseCheckersGame g, HexBoard.Cell c, PieceColor color) {
        try {
            java.lang.reflect.Field f = ChineseCheckersGame.class.getDeclaredField("pieces");
            f.setAccessible(true);
            ((java.util.Map<HexBoard.Cell, PieceColor>) f.get(g)).put(c, color);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /** 连跳之后不能再走一格：一回合只能是「走一格」或「连跳若干次」。 */
    @Test
    void jumpCannotBeFollowedByAStep() {
        ChineseCheckersGame g = new ChineseCheckersGame(1);
        clearBoard(g);
        setPiece(g, c(0, 0), PieceColor.RED);
        setPiece(g, c(0, 1), PieceColor.BLACK);   // 跳板
        setPiece(g, c(0, 3), PieceColor.BLACK);   // 第二块跳板
        setCurrent(g, PieceColor.RED);

        List<HexBoard.Cell> reach = g.reachable(c(0, 0));
        assertTrue(reach.contains(c(0, 2)), "应能跳过第一枚棋子");
        assertTrue(reach.contains(c(0, 4)), "应能连跳两段");
        // (0,2) 的相邻空格 (1,2) 只能靠「跳完再走一步」到达，不允许
        assertFalse(reach.contains(c(1, 2)), "连跳后不能再走一格");
        assertFalse(reach.contains(c(-1, 2)), "连跳后不能再走一格");
    }
}
