package com.example.gosim.chess;

import com.example.gosim.model.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class XiangqiRulesTest {

    @Test
    void initialBoardLayout() {
        PieceBoard b = XiangqiRules.initialBoard();
        assertEquals(10, b.rows());
        assertEquals(9, b.cols());
        assertEquals(16, b.findAll(PieceColor.RED).size());
        assertEquals(16, b.findAll(PieceColor.BLACK).size());
        assertEquals(PieceKind.GENERAL, b.get(9, 4).kind());
        assertEquals(PieceKind.CANNON, b.get(7, 1).kind());
    }

    @Test
    void horseBlockedByLeg() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(5, 4, new Piece(PieceColor.RED, PieceKind.HORSE));
        b.place(4, 4, new Piece(PieceColor.RED, PieceKind.SOLDIER)); // 蹩马腿
        b.place(9, 0, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(0, 8, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        List<ChessMove> moves = XiangqiRules.legalMoves(b, PieceColor.RED);
        long horseMoves = moves.stream().filter(m -> m.from().equals(new Point(5, 4))).count();
        assertEquals(6, horseMoves, "蹩一条马腿后剩 6 步");
    }

    @Test
    void elephantCannotCrossRiverAndBlockedByEye() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(5, 2, new Piece(PieceColor.RED, PieceKind.ELEPHANT)); // 河边象
        b.place(9, 4, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        b.place(4, 3, new Piece(PieceColor.RED, PieceKind.SOLDIER)); // 塞象眼
        List<ChessMove> moves = XiangqiRules.legalMoves(b, PieceColor.RED);
        assertFalse(moves.stream().anyMatch(m -> m.from().equals(new Point(5, 2)) && m.to().row() < 5));
        assertFalse(moves.stream().anyMatch(m -> m.from().equals(new Point(5, 2)) && m.to().equals(new Point(3, 0))));
    }

    @Test
    void cannonNeedsScreenToCapture() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(5, 0, new Piece(PieceColor.RED, PieceKind.CANNON));
        b.place(5, 4, new Piece(PieceColor.RED, PieceKind.SOLDIER)); // 炮架
        b.place(5, 7, new Piece(PieceColor.BLACK, PieceKind.CHARIOT));
        b.place(9, 4, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        List<ChessMove> moves = XiangqiRules.legalMoves(b, PieceColor.RED);
        List<ChessMove> cannonMoves = moves.stream().filter(m -> m.from().equals(new Point(5, 0))).toList();
        assertTrue(cannonMoves.stream().anyMatch(m -> m.to().equals(new Point(5, 7))), "应能翻山吃车");
        assertFalse(cannonMoves.stream().anyMatch(m -> m.to().equals(new Point(5, 4))), "不能吃自己的炮架");
    }

    @Test
    void advisorStaysInPalace() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(9, 3, new Piece(PieceColor.RED, PieceKind.ADVISOR));
        b.place(9, 4, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        List<ChessMove> moves = XiangqiRules.legalMoves(b, PieceColor.RED);
        List<ChessMove> advisor = moves.stream().filter(m -> m.from().equals(new Point(9, 3))).toList();
        assertEquals(1, advisor.size(), "将帅照面时只有走到 (8,4) 挡将才合法");
        assertEquals(new Point(8, 4), advisor.get(0).to());
    }

    @Test
    void generalsFacingIsIllegal() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        b.place(5, 4, new Piece(PieceColor.RED, PieceKind.GENERAL));
        assertTrue(XiangqiRules.inCheck(b, PieceColor.RED), "将帅照面应视为被将");
        assertTrue(XiangqiRules.inCheck(b, PieceColor.BLACK));
    }

    @Test
    void soldierMovesForwardOnlyBeforeRiver() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(6, 2, new Piece(PieceColor.RED, PieceKind.SOLDIER)); // 未过河
        b.place(9, 0, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(0, 8, new Piece(PieceColor.BLACK, PieceKind.GENERAL));
        List<ChessMove> moves = XiangqiRules.legalMoves(b, PieceColor.RED);
        List<ChessMove> soldier = moves.stream().filter(m -> m.from().equals(new Point(6, 2))).toList();
        assertEquals(1, soldier.size());
        assertEquals(new Point(5, 2), soldier.get(0).to());
    }

    /**
     * 过河卒贴到左右边线时，不能生成「走出棋盘」的着法。
     * <p>越界格在 {@link PieceBoard#get} 里返回 null，若不显式挡住就会被当成空位，
     * 直到执行 place() 才抛异常——实测就是这样把一整局棋打断的。</p>
     */
    @Test
    void crossedSoldierOnTheEdgeStaysOnBoard() {
        PieceBoard b = new PieceBoard(10, 9);
        b.place(5, 8, new Piece(PieceColor.BLACK, PieceKind.SOLDIER)); // 黑卒过河且在最右列
        b.place(5, 0, new Piece(PieceColor.BLACK, PieceKind.SOLDIER)); // 最左列
        b.place(4, 8, new Piece(PieceColor.RED, PieceKind.SOLDIER));   // 红卒过河且在最右列
        b.place(4, 0, new Piece(PieceColor.RED, PieceKind.SOLDIER));
        b.place(9, 4, new Piece(PieceColor.RED, PieceKind.GENERAL));
        b.place(0, 4, new Piece(PieceColor.BLACK, PieceKind.GENERAL));

        for (PieceColor side : PieceColor.values()) {
            for (ChessMove m : XiangqiRules.pseudoMoves(b, side)) {
                assertTrue(b.inBounds(m.to().row(), m.to().col()),
                        side + " 生成了走出棋盘的着法：" + m);
                assertTrue(b.inBounds(m.from().row(), m.from().col()), "起点越界：" + m);
                assertNotNull(b.get(m.from().row(), m.from().col()), "起点没有棋子：" + m);
                // 真执行一次：越界会在 place() 里炸，这条断言就是回归防线
                assertNotNull(XiangqiRules.apply(b, m));
            }
        }
    }

    /** 任意随机局面下，伪着法都必须落在盘内且起点有子。 */
    @Test
    void everyPseudoMoveIsExecutableOnRandomBoards() {
        java.util.Random random = new java.util.Random(20261204L);
        for (int round = 0; round < 120; round++) {
            PieceBoard b = XiangqiRules.initialBoard();
            int plies = 1 + random.nextInt(60);
            for (int i = 0; i < plies; i++) {
                List<ChessMove> moves = XiangqiRules.legalMoves(b,
                        random.nextBoolean() ? PieceColor.RED : PieceColor.BLACK);
                if (moves.isEmpty()) {
                    break;
                }
                b = XiangqiRules.apply(b, moves.get(random.nextInt(moves.size()))).board();
            }
            for (PieceColor side : PieceColor.values()) {
                for (ChessMove m : XiangqiRules.pseudoMoves(b, side)) {
                    assertTrue(b.inBounds(m.to().row(), m.to().col()), "越界着法 " + m);
                    assertNotNull(XiangqiRules.apply(b, m).board(), "执行失败 " + m);
                }
            }
        }
    }
}
