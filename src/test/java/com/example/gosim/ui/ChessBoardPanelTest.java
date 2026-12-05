package com.example.gosim.ui;

import com.example.gosim.chess.ChessGame;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.model.PlayMode;
import org.junit.jupiter.api.Test;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.MouseEvent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 棋盘绘制尺寸与点击命中必须一致：方块盘按格、交叉点盘按点。 */
class ChessBoardPanelTest {

    private static final int MARGIN = 46;
    private static final int CELL = 58;

    private static void click(Component component, int x, int y) {
        component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1));
    }

    private static int squareCenter(int index) {
        return MARGIN + CELL * index + CELL / 2;
    }

    private static int intersection(int index) {
        return MARGIN + CELL * index;
    }

    private static ChessBoardPanel panel(ChessVariant variant) {
        ChessGame game = new ChessGame(variant, PlayMode.HUMAN_VS_AI);
        ChessBoardPanel panel = new ChessBoardPanel(game, () -> { }, () -> { });
        Dimension size = panel.getPreferredSize();
        panel.setSize(size);
        panel.doLayout();
        return panel;
    }

    @Test
    void internationalBoardIsEightByEightSquares() {
        ChessBoardPanel panel = panel(ChessVariant.INTERNATIONAL);
        assertEquals(MARGIN * 2 + CELL * 8, panel.getPreferredSize().width);
        assertTrue(panel.getPreferredSize().height >= MARGIN * 2 + CELL * 8);
    }

    @Test
    void clickingSquareCentersMovesThePiece() {
        ChessBoardPanel panel = panel(ChessVariant.INTERNATIONAL);
        ChessGame game = panel.game();

        click(panel, squareCenter(4), squareCenter(6));   // e2 白兵
        click(panel, squareCenter(4), squareCenter(4));   // e4

        assertEquals(1, game.moveCount(), "e2-e4 should be accepted");
        assertEquals(4, game.history().get(0).move().to().col());
        assertEquals(4, game.history().get(0).move().to().row());
    }

    @Test
    void clickingNearTheRightEdgeStillHitsTheSameSquare() {
        ChessBoardPanel panel = panel(ChessVariant.INTERNATIONAL);
        ChessGame game = panel.game();

        // 点在 e2 格子的最右侧（距格边 1px），仍应选中 e2 而不是 f2
        click(panel, squareCenter(4) + CELL / 2 - 1, squareCenter(6));
        click(panel, squareCenter(4), squareCenter(4));

        assertEquals(1, game.moveCount(), "edge click should still map to the e-file");
    }

    @Test
    void clicksOutsideTheBoardAreIgnored() {
        ChessBoardPanel panel = panel(ChessVariant.INTERNATIONAL);
        ChessGame game = panel.game();

        click(panel, 2, 2);
        click(panel, squareCenter(4), squareCenter(4));
        assertEquals(0, game.moveCount());
    }

    @Test
    void xiangqiStillUsesIntersections() {
        ChessBoardPanel panel = panel(ChessVariant.XIANGQI);
        ChessGame game = panel.game();

        click(panel, intersection(7), intersection(7));   // 炮二平五：先点炮
        click(panel, intersection(4), intersection(7));   // 平到中路

        assertEquals(1, game.moveCount(), "xiangqi should still hit intersections");
        assertNotNull(game.history().get(0).move());
    }
}
