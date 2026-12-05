package com.example.gosim.checkers;

import java.util.*;

/**
 * 六角星棋盘（中国跳棋）：轴向坐标 (q,r)，立方坐标 x=q, z=r, y=-q-r。
 * 中心六边形 |x|,|y|,|z|<=4 共 61 格；六个三角各 10 格；合计 121 格。
 * 六个三角即六方阵营的「家」，对面三角为目标。
 */
public final class HexBoard {

    /** 六角格坐标。 */
    public record Cell(int q, int r) {
        public int x() { return q; }
        public int z() { return r; }
        public int y() { return -q - r; }
    }

    /** 六个轴向邻居方向。 */
    public static final int[][] DIRS = {{1,0},{-1,0},{0,1},{0,-1},{1,-1},{-1,1}};

    private static final Set<Cell> ALL = new LinkedHashSet<>();
    private static final List<Set<Cell>> HOMES = new ArrayList<>();
    private static final Map<Cell,Integer> HOME_OF = new HashMap<>();

    static {
        // 中心六边形
        for (int q = -8; q <= 8; q++) {
            for (int r = -8; r <= 8; r++) {
                Cell c = new Cell(q, r);
                int x = c.x(), y = c.y(), z = c.z();
                if (Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) <= 4) {
                    ALL.add(c);
                }
            }
        }
        // 六个三角家：每个角 10 格
        // 家0(+x)：x in [5,8], y in [-4,-1], z in [-4,-1]
        // 家1(+y)：y in [5,8], x in [-4,-1], z in [-4,-1]
        // 家2(+z)：z in [5,8], x in [-4,-1], y in [-4,-1]
        // 家3(-x)：x in [-8,-5], y in [1,4], z in [1,4]
        // 家4(-y)：y in [-8,-5], x in [1,4], z in [1,4]
        // 家5(-z)：z in [-8,-5], x in [1,4], y in [1,4]
        for (int i = 0; i < 6; i++) HOMES.add(new LinkedHashSet<>());
        for (int q = -8; q <= 8; q++) {
            for (int r = -8; r <= 8; r++) {
                Cell c = new Cell(q, r);
                int x = c.x(), y = c.y(), z = c.z();
                int home = -1;
                if (x >= 5 && y >= -4 && y <= -1 && z >= -4 && z <= -1) home = 0;
                else if (y >= 5 && x >= -4 && x <= -1 && z >= -4 && z <= -1) home = 1;
                else if (z >= 5 && x >= -4 && x <= -1 && y >= -4 && y <= -1) home = 2;
                else if (x <= -5 && y >= 1 && y <= 4 && z >= 1 && z <= 4) home = 3;
                else if (y <= -5 && x >= 1 && x <= 4 && z >= 1 && z <= 4) home = 4;
                else if (z <= -5 && x >= 1 && x <= 4 && y >= 1 && y <= 4) home = 5;
                if (home >= 0) {
                    ALL.add(c);
                    HOMES.get(home).add(c);
                    HOME_OF.put(c, home);
                }
            }
        }
    }

    private HexBoard() { }

    public static Set<Cell> cells() { return Collections.unmodifiableSet(ALL); }
    public static Set<Cell> home(int i) { return Collections.unmodifiableSet(HOMES.get(i)); }
    public static int homeOf(Cell c) { return HOME_OF.getOrDefault(c, -1); }
    public static boolean onBoard(Cell c) { return c != null && ALL.contains(c); }
    public static boolean inHome(Cell c, int home) { return HOMES.get(home).contains(c); }

    /** 对面家编号。 */
    public static int oppositeHome(int home) { return (home + 3) % 6; }

    /** 六角距离。 */
    public static int distance(Cell a, Cell b) {
        int dq = a.q() - b.q(), dr = a.r() - b.r();
        return (Math.abs(dq) + Math.abs(dr) + Math.abs(dq + dr)) / 2;
    }

    /** 邻居格。 */
    public static Cell neighbor(Cell c, int dir) {
        return new Cell(c.q() + DIRS[dir][0], c.r() + DIRS[dir][1]);
    }

    /** 跳板：从 c 沿 dir 跳过一格到达的格子（相距两格）。 */
    public static Cell jumpTarget(Cell c, int dir) {
        return new Cell(c.q() + DIRS[dir][0] * 2, c.r() + DIRS[dir][1] * 2);
    }
}
