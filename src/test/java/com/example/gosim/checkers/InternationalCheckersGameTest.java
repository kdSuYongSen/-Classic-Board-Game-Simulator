package com.example.gosim.checkers;

import com.example.gosim.chess.PieceColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InternationalCheckersGameTest {

    @Test
    void setupPlaces20PerSide() {
        InternationalCheckersGame g = new InternationalCheckersGame(1);
        assertEquals(20, g.count(PieceColor.RED));
        assertEquals(20, g.count(PieceColor.BLACK));
        assertEquals(PieceColor.RED, g.current());
    }

    @Test
    void playableSquaresAreDark() {
        assertTrue(InternationalCheckersGame.playable(0, 1));
        assertFalse(InternationalCheckersGame.playable(0, 0));
    }

    @Test
    void simpleMoveSwitchesTurn() {
        InternationalCheckersGame g = clearAndSetup(g0(), new int[][]{{4,3,1}}, new int[][]{{9,0,0}});
        List<InternationalCheckersGame.Move> moves = g.legalMoves();
        assertFalse(moves.isEmpty());
        InternationalCheckersGame.Move m = moves.get(0);
        assertTrue(g.play(m));
        assertEquals(PieceColor.BLACK, g.current());
    }

    @Test
    void captureIsForced() {
        // 红兵(4,3)，黑兵(5,4)紧邻斜前方，红必须吃
        InternationalCheckersGame g = clearAndSetup(g0(),
                new int[][]{{4,3,1}}, new int[][]{{5,4,0}, {9,0,0}});
        List<InternationalCheckersGame.Move> moves = g.legalMoves();
        assertFalse(moves.isEmpty());
        assertTrue(moves.stream().allMatch(m -> !m.captured().isEmpty()), "有吃子时必须全返回吃子走法");
        InternationalCheckersGame.Move m = moves.get(0);
        assertEquals(1, m.captured().size());
        assertTrue(g.play(m));
        assertEquals(0, g.count(PieceColor.BLACK) - 1, "黑方应被吃1子(另有9,0)");
    }

    @Test
    void promotionToKing() {
        // 红兵在 (8,1)，走到 (9,0) 底线升王
        InternationalCheckersGame g = clearAndSetup(g0(),
                new int[][]{{8,1,1}}, new int[][]{{0,1,0}});
        List<InternationalCheckersGame.Move> moves = g.legalMoves();
        InternationalCheckersGame.Move promo = moves.stream()
                .filter(m -> m.tr() == 9).findFirst().orElse(null);
        assertNotNull(promo, "应有升王走法");
        assertTrue(g.play(promo));
        assertTrue(g.at(9,0).king(), "到底线应升王");
    }

    @Test
    void aiCanAct() {
        InternationalCheckersGame g = new InternationalCheckersGame(1);
        assertTrue(g.aiAct());
        assertNotEquals(PieceColor.RED, g.current());
    }

    // ---- 辅助 ----
    private InternationalCheckersGame g0() { return new InternationalCheckersGame(1); }

    /** 清空棋盘并放置指定棋子：{row,col,king}，color 由行决定（前4行红，后4行黑）。 */
    private InternationalCheckersGame clearAndSetup(InternationalCheckersGame g,
                                                    int[][] reds, int[][] blacks) {
        try {
            java.lang.reflect.Field f = InternationalCheckersGame.class.getDeclaredField("board");
            f.setAccessible(true);
            InternationalCheckersGame.Piece[][] b = (InternationalCheckersGame.Piece[][]) f.get(g);
            for (int r = 0; r < 10; r++) for (int c = 0; c < 10; c++) b[r][c] = null;
            for (int[] p : reds) b[p[0]][p[1]] = new InternationalCheckersGame.Piece(PieceColor.RED, p[2]==1);
            for (int[] p : blacks) b[p[0]][p[1]] = new InternationalCheckersGame.Piece(PieceColor.BLACK, p[2]==1);
        } catch (Exception e) { throw new RuntimeException(e); }
        return g;
    }

    /** 王是远程吃：隔着空格也能起跳，落点可以在被吃子之后的任意空格。 */
    @Test
    void kingCapturesAtRange() {
        // 红王 (9,0)，黑兵 (7,2)（斜线上隔一格）
        InternationalCheckersGame g = clearAndSetup(g0(),
                new int[][]{{9,0,1}}, new int[][]{{7,2,0}, {0,9,0}});
        List<InternationalCheckersGame.Move> moves = g.legalMoves();
        List<InternationalCheckersGame.Move> caps = moves.stream()
                .filter(m -> !m.captured().isEmpty()).toList();
        assertFalse(caps.isEmpty(), "王应能远程吃子");
        assertTrue(caps.stream().allMatch(m -> m.captured().size() == 1));
        assertTrue(caps.stream().anyMatch(m -> m.tr() == 6 && m.tc() == 3), "应能紧贴落下");
        assertTrue(caps.stream().anyMatch(m -> m.tr() == 3 && m.tc() == 6), "远程吃可以落到更远处");
    }

    /** 兵必须贴身吃：连跳的第二段也不能跨格吃。 */
    @Test
    void manCannotCaptureAtRange() {
        // 红兵 (4,1) 先贴身吃 (5,2)，之后 (8,5) 隔着两格，吃不到
        InternationalCheckersGame g = clearAndSetup(g0(),
                new int[][]{{4,1,0}}, new int[][]{{5,2,0}, {8,5,0}, {0,9,0}});
        List<InternationalCheckersGame.Move> caps = g.legalMoves().stream()
                .filter(m -> !m.captured().isEmpty()).toList();
        assertFalse(caps.isEmpty(), "第一段贴身吃应该存在");
        assertTrue(caps.stream().allMatch(m -> m.captured().size() == 1),
                "兵不能跨格吃第二枚，吃子数应只有 1");
        assertTrue(caps.stream().allMatch(m -> m.tr() == 6 && m.tc() == 3),
                "兵的落点只能在被吃子紧邻的一格");
    }
}
