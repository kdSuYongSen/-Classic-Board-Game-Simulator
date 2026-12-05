package com.example.gosim.junqi;

import com.example.gosim.chess.PieceColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JunqiGameTest {

    @Test
    void openModeStartsWith25Each() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.OPEN, 42);
        assertEquals(25, g.board().count(PieceColor.RED));
        assertEquals(25, g.board().count(PieceColor.BLACK));
        assertEquals(PieceColor.RED, g.current());
        assertEquals(JunqiGame.Phase.PLAYING, g.phase());
        assertNotNull(g.board().findFlag(PieceColor.RED));
        assertNotNull(g.board().findFlag(PieceColor.BLACK));
    }

    @Test
    void setupModeHidesOpponentPieces() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.SETUP, 7);
        assertEquals(JunqiGame.Phase.PLAYING, g.phase());
        // 暗棋：对方未翻开的棋子对玩家隐藏
        int[] flag = g.board().findFlag(PieceColor.BLACK);
        assertTrue(g.hiddenFor(flag[0], flag[1], PieceColor.RED), "对方棋子应隐藏");
        assertFalse(g.hiddenFor(flag[0], flag[1], PieceColor.BLACK), "己方棋子可见");
    }

    @Test
    void openModeRevealsEverything() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.OPEN, 7);
        assertFalse(g.hiddenFor(0, 0, PieceColor.RED));
    }

    @Test
    void flipModeStartsAllHidden() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.FANQI, 123);
        int hidden = 0;
        for (int r = 0; r < JunqiBoard.ROWS; r++) {
            for (int c = 0; c < JunqiBoard.COLS; c++) {
                JunqiPiece p = g.board().get(r, c);
                if (p != null && !p.revealed()) hidden++;
            }
        }
        assertEquals(50, hidden, "全部棋子背面朝上");
        // 翻一枚己方棋子应获得该子
        boolean found = false;
        for (int r = 0; r < JunqiBoard.ROWS && !found; r++) {
            for (int c = 0; c < JunqiBoard.COLS && !found; c++) {
                JunqiPiece p = g.board().get(r, c);
                if (p != null && p.color() == PieceColor.RED) {
                    JunqiGame.MoveResult res = g.flip(r, c);
                    assertTrue(res.ok());
                    assertTrue(p.revealed());
                    found = true;
                }
            }
        }
        assertTrue(found);
    }

    @Test
    void invalidMovesRejected() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.OPEN, 42);
        // 地雷不能移动
        int[] flag = g.board().findFlag(PieceColor.RED);
        JunqiGame.MoveResult r = g.move(flag[0], flag[1], flag[0] - 1, flag[1]);
        assertFalse(r.ok(), "军旗不能移动");
        // 不能移动对方棋子
        JunqiGame.MoveResult r2 = g.move(0, 0, 1, 0);
        assertFalse(r2.ok(), "不能走黑方棋子");
    }

    @Test
    void aiCanActInAllModes() {
        for (JunqiGame.Mode mode : JunqiGame.Mode.values()) {
            JunqiGame g = new JunqiGame(mode, 99);
            JunqiGame.MoveResult r = g.aiAct();
            assertTrue(r.ok(), mode + " AI应能行动: " + r.message());
        }
    }

    @Test
    void flagCaptureEndsGame() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.OPEN, 1);
        // 清空棋盘，布置红司令紧邻黑旗
        for (int r = 0; r < JunqiBoard.ROWS; r++) {
            for (int c = 0; c < JunqiBoard.COLS; c++) g.board().remove(r, c);
        }
        g.board().place(2, 2, new JunqiPiece(PieceColor.RED, JunqiKind.COMMANDER));
        g.board().place(11, 2, new JunqiPiece(PieceColor.RED, JunqiKind.FLAG)); // 红旗保留
        g.board().place(1, 2, new JunqiPiece(PieceColor.BLACK, JunqiKind.FLAG));
        JunqiGame.MoveResult r = g.move(2, 2, 1, 2);
        assertTrue(r.ok(), r.message());
        assertEquals(JunqiRules.AttackResult.FLAG_CAPTURED, r.attack());
        assertEquals(JunqiGame.Phase.FINISHED, g.phase());
        assertEquals(PieceColor.RED, g.winner());
    }

    /**
     * 唯一能去的格子是对方行营里的子：这不算「有棋可走」，应该判负而不是让 AI 空转。
     * <p>这正是 AI 对 AI 跑满 500 手仍不结束的原因之一。</p>
     */
    @Test
    void sideWithOnlyIllegalAttacksLoses() {
        JunqiGame g = new JunqiGame(JunqiGame.Mode.OPEN, 1);
        JunqiBoard b = g.board();
        for (int r = 0; r < JunqiBoard.ROWS; r++) {
            for (int c = 0; c < JunqiBoard.COLS; c++) b.remove(r, c);
        }
        b.place(11, 0, new JunqiPiece(PieceColor.RED, JunqiKind.FLAG));
        b.place(0, 4, new JunqiPiece(PieceColor.BLACK, JunqiKind.FLAG));
        // 红排长被自家地雷夹住，左右两个落点是行营里的敌子（不可攻击）
        b.place(4, 2, new JunqiPiece(PieceColor.RED, JunqiKind.PLATOON));
        b.place(3, 2, new JunqiPiece(PieceColor.RED, JunqiKind.LANDMINE));
        b.place(5, 2, new JunqiPiece(PieceColor.RED, JunqiKind.LANDMINE));
        b.place(4, 1, new JunqiPiece(PieceColor.BLACK, JunqiKind.PLATOON));
        b.place(4, 3, new JunqiPiece(PieceColor.BLACK, JunqiKind.COMPANY));

        assertFalse(JunqiRules.canAct(b, PieceColor.RED), "行营里的敌子吃不得，红方其实没得走");
        assertEquals(PieceColor.BLACK, JunqiRules.winner(b));

        JunqiGame.MoveResult r = g.aiAct();
        assertFalse(r.ok(), "无棋可走时 aiAct 会返回失败");
        assertEquals(JunqiGame.Phase.FINISHED, g.phase(), "必须判出结果，不能僵在 PLAYING");
        assertEquals(PieceColor.BLACK, g.winner());
    }
}
