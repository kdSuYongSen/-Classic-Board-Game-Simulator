package com.example.gosim.junqi;

import com.example.gosim.chess.PieceColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JunqiRulesTest {

    private JunqiPiece red(JunqiKind k) { return new JunqiPiece(PieceColor.RED, k); }
    private JunqiPiece black(JunqiKind k) { return new JunqiPiece(PieceColor.BLACK, k); }

    @Test
    void fullSetHas25Pieces() {
        List<JunqiKind> set = JunqiKind.fullSet();
        assertEquals(25, set.size());
        assertEquals(1, set.stream().filter(k -> k == JunqiKind.COMMANDER).count());
        assertEquals(3, set.stream().filter(k -> k == JunqiKind.ENGINEER).count());
        assertEquals(3, set.stream().filter(k -> k == JunqiKind.LANDMINE).count());
        assertEquals(1, set.stream().filter(k -> k == JunqiKind.FLAG).count());
    }

    @Test
    void rankComparison() {
        assertEquals(JunqiRules.AttackResult.ATTACKER_WINS,
                JunqiRules.attack(red(JunqiKind.COMMANDER), black(JunqiKind.GENERAL), 0, 2, new JunqiBoard()));
        assertEquals(JunqiRules.AttackResult.DEFENDER_WINS,
                JunqiRules.attack(red(JunqiKind.PLATOON), black(JunqiKind.COMPANY), 0, 2, new JunqiBoard()));
        assertEquals(JunqiRules.AttackResult.BOTH_DIE,
                JunqiRules.attack(red(JunqiKind.BRIGADE), black(JunqiKind.BRIGADE), 0, 2, new JunqiBoard()));
    }

    @Test
    void bombAlwaysBothDie() {
        assertEquals(JunqiRules.AttackResult.BOTH_DIE,
                JunqiRules.attack(red(JunqiKind.BOMB), black(JunqiKind.COMMANDER), 0, 2, new JunqiBoard()));
        assertEquals(JunqiRules.AttackResult.BOTH_DIE,
                JunqiRules.attack(red(JunqiKind.COMMANDER), black(JunqiKind.BOMB), 0, 2, new JunqiBoard()));
    }

    @Test
    void landmineRules() {
        assertEquals(JunqiRules.AttackResult.ATTACKER_WINS,
                JunqiRules.attack(red(JunqiKind.ENGINEER), black(JunqiKind.LANDMINE), 0, 2, new JunqiBoard()));
        assertEquals(JunqiRules.AttackResult.BOTH_DIE,
                JunqiRules.attack(red(JunqiKind.COMMANDER), black(JunqiKind.LANDMINE), 0, 2, new JunqiBoard()));
    }

    @Test
    void flagCapture() {
        assertEquals(JunqiRules.AttackResult.FLAG_CAPTURED,
                JunqiRules.attack(red(JunqiKind.PLATOON), black(JunqiKind.FLAG), 0, 2, new JunqiBoard()));
    }

    @Test
    void headquartersCannotBeAttacked() {
        JunqiBoard b = new JunqiBoard();
        // row4 col2 是行营
        assertEquals(JunqiBoard.CellType.CAMP_HEADQUARTER, b.cellType(4, 1));
        assertEquals(JunqiRules.AttackResult.ILLEGAL,
                JunqiRules.attack(red(JunqiKind.COMMANDER), black(JunqiKind.PLATOON), 4, 1, b));
    }

    @Test
    void movementRules() {
        JunqiBoard b = new JunqiBoard();
        b.place(10, 2, red(JunqiKind.COMPANY)); // 公路，非铁路
        List<int[]> r = JunqiRules.reachable(b, 10, 2);
        assertTrue(r.stream().anyMatch(p -> p[0]==9 && p[1]==2), "可走一步到铁路格");
        assertTrue(r.stream().anyMatch(p -> p[0]==11 && p[1]==2), "可走一步");

        // 地雷/军旗不能动
        b.place(11, 1, red(JunqiKind.LANDMINE));
        assertTrue(JunqiRules.reachable(b, 11, 1).isEmpty());
        b.place(11, 3, red(JunqiKind.FLAG));
        assertTrue(JunqiRules.reachable(b, 11, 3).isEmpty());
    }

    @Test
    void railwayAndEngineerMovement() {
        JunqiBoard b = new JunqiBoard();
        b.place(5, 0, red(JunqiKind.COMPANY)); // 铁路列 col0
        List<int[]> normal = JunqiRules.reachable(b, 5, 0);
        // 普通棋子沿铁路直线可走远
        assertTrue(normal.stream().anyMatch(p -> p[0] <= 1), "普通棋子沿铁路直行");

        JunqiBoard b2 = new JunqiBoard();
        b2.place(5, 0, red(JunqiKind.ENGINEER));
        List<int[]> eng = JunqiRules.reachable(b2, 5, 0);
        // 工兵可拐弯到 row2 中间格（铁路横线 row2）
        assertTrue(eng.stream().anyMatch(p -> p[0] == 2 && p[1] >= 2), "工兵可沿铁路拐弯");
    }

    @Test
    void winnerWhenFlagLost() {
        JunqiBoard b = new JunqiBoard();
        b.place(11, 2, red(JunqiKind.FLAG));
        b.place(10, 2, red(JunqiKind.COMPANY)); // 红有可动子
        b.place(0, 2, black(JunqiKind.FLAG));
        b.place(1, 2, black(JunqiKind.COMPANY)); // 黑有可动子
        assertEquals(null, JunqiRules.winner(b), "双方有旗有子，未分胜负");
        b.remove(11, 2);
        assertEquals(PieceColor.BLACK, JunqiRules.winner(b), "红旗被夺，黑胜");
    }

    /** 铁路只能被「本来就在铁路上」的棋子借用：公路格挪一格上去就到头了。 */
    @Test
    void railwaySlidingRequiresStandingOnRailway() {
        JunqiBoard b = new JunqiBoard();
        // (4,1) 是行营（不在铁路上），相邻的 (5,1)/(6,1) 才是铁路格
        b.place(4, 1, red(JunqiKind.COMMANDER));
        List<int[]> fromCamp = JunqiRules.reachable(b, 4, 1);
        assertTrue(has(fromCamp, 5, 1), "相邻铁路格可以走上去");
        assertFalse(has(fromCamp, 6, 1), "上了铁路就到头，不能同一步继续滑");

        // 站在铁路列上的棋子才可以直行
        JunqiBoard b2 = new JunqiBoard();
        b2.place(3, 0, red(JunqiKind.COMMANDER));
        List<int[]> fromRail = JunqiRules.reachable(b2, 3, 0);
        assertTrue(has(fromRail, 11, 0), "铁路上的棋子应能沿铁路直行到底");
        assertTrue(has(fromRail, 0, 0), "反向也应能走");

        // 横向铁路（row2）同样直行
        JunqiBoard b3 = new JunqiBoard();
        b3.place(2, 2, red(JunqiKind.COMMANDER));
        List<int[]> across = JunqiRules.reachable(b3, 2, 2);
        assertTrue(has(across, 2, 0), "横向铁路应能走到最左");
        assertTrue(has(across, 2, 4), "横向铁路应能走到最右");
    }

    /** 大本营里的棋子不能再动（军旗/地雷本来就不动，这里测普通棋子）。 */
    @Test
    void headquartersPinsItsPiece() {
        JunqiBoard b = new JunqiBoard();
        assertEquals(JunqiBoard.CellType.CAMP, b.cellType(11, 2));
        b.place(11, 2, red(JunqiKind.COMMANDER));
        assertTrue(JunqiRules.reachable(b, 11, 2).isEmpty(), "大本营里的棋子不能移动");
    }

    /** 炸弹撞军旗也算扛旗：军旗没有战斗力，不能因为对手是炸弹就保住。 */
    @Test
    void bombCanCaptureFlag() {
        assertEquals(JunqiRules.AttackResult.FLAG_CAPTURED,
                JunqiRules.attack(red(JunqiKind.BOMB), black(JunqiKind.FLAG), 0, 2, new JunqiBoard()));
    }

    /** 只剩被钉在大本营的棋子时，等于无子可动，按规则判负。 */
    @Test
    void pinnedPiecesCountAsNoMoves() {
        JunqiBoard b = new JunqiBoard();
        b.place(11, 2, red(JunqiKind.COMMANDER));   // 大本营，动不了
        b.place(11, 0, red(JunqiKind.FLAG));
        b.place(0, 4, black(JunqiKind.FLAG));
        b.place(0, 2, black(JunqiKind.PLATOON));
        assertEquals(PieceColor.BLACK, JunqiRules.winner(b), "红方无子可动，应判黑胜");
    }

    /** 标准开局不该被误判成任何一方获胜。 */
    @Test
    void standardStartHasNoWinner() {
        for (long seed = 0; seed < 60; seed++) {
            for (JunqiGame.Mode mode : JunqiGame.Mode.values()) {
                JunqiGame g = new JunqiGame(mode, seed);
                assertNull(g.winner(), mode + " seed=" + seed + " 开局就被判负");
            }
        }
    }

    private static boolean has(List<int[]> list, int r, int c) {
        for (int[] p : list) {
            if (p[0] == r && p[1] == c) return true;
        }
        return false;
    }
}
