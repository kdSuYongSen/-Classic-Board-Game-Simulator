package com.example.gosim.flight;

/** 飞行棋棋盘坐标布局：15×15 网格，52 格方形环 + 四角基地 + 四条终点通道。 */
public final class FlightLayout {
    public static final int GRID = 15;
    public static final int HOME_LEN = 6; // 终点通道 52..57 共6格（含终点）

    private FlightLayout() { }

    /** 环形航线第 i 格 (0-51) 的网格坐标。 */
    public static int[] ring(int i) {
        i = ((i % 52) + 52) % 52;
        if (i <= 12) return new int[]{i, 2};          // 顶边 左→右
        if (i <= 25) return new int[]{12, 2 + (i - 12)}; // 右边 上→下 (13..25)
        if (i <= 38) return new int[]{12 - (i - 25), 14}; // 底边 右→左
        return new int[]{0, 14 - (i - 38)};           // 左边 下→上
    }

    /** 某色的第 k 条终点通道第 step 格(0-5) 坐标（step 对应 progress 52..57）。 */
    public static int[] homeLane(FlightColor color, int step) {
        // 终点通道从各自起点附近向中心延伸
        int[] entry = ring(color.startOffset() + 51); // 该色环最后一格（进家前）
        int[] center = {7, 7};
        int t = step + 1; // 1..6
        int x = entry[0] + (center[0] - entry[0]) * t / 6;
        int y = entry[1] + (center[1] - entry[1]) * t / 6;
        return new int[]{x, y};
    }

    /** 四角基地区域：返回某色 4 个停机位坐标。 */
    public static int[][] baseSlots(FlightColor color) {
        return switch (color) {
            case RED -> new int[][]{{1,12},{3,12},{1,14},{3,14}};
            case YELLOW -> new int[][]{{11,12},{13,12},{11,14},{13,14}};
            case BLUE -> new int[][]{{11,0},{13,0},{11,2},{13,2}};
            case GREEN -> new int[][]{{1,0},{3,0},{1,2},{3,2}};
        };
    }

    /** 飞机当前所在网格坐标。 */
    public static int[] planeCell(FlightGame.Plane p, FlightGame game) {
        if (p.inBase()) return baseSlots(p.color())[p.index()];
        if (p.finished()) {
            int[] c = homeLane(p.color(), HOME_LEN - 1); // 终点格
            return new int[]{c[0], c[1]};
        }
        if (p.inHome()) return homeLane(p.color(), p.progress() - FlightGame.HOME_ENTER);
        return ring(game.ringCell(p));
    }
}
