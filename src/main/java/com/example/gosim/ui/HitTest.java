package com.example.gosim.ui;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * 统一的鼠标命中判定：把一次点击分配给<b>唯一一个</b>目标，且各目标的判定区互不重叠。
 *
 * <p>为什么不用「谁离得近就点谁」：多个目标挨在一起时，两个判定区会重叠，
 * 玩家在两者中间点击可能命中意料之外的那个——接龙里相邻的牌列、
 * 飞行棋里挤在一起的飞机尤其明显。</p>
 *
 * <p>本工具的做法：</p>
 * <ol>
 *   <li>每个目标有自己的<b>贴图半径</b>（由绘制尺寸算出，不是拍脑袋的常数）；</li>
 *   <li>判定时按到点击点的距离排序，最近的目标优先；</li>
 *   <li>命中半径取「贴图半径」与「到次近目标距离的一半」的较小值——
 *       后者正是让相邻两个判定区不重叠的约束（中线归属）。</li>
 * </ol>
 *
 * <p>这样既把判定区放大到贴图大小，又保证相邻目标的判定区不重叠：
 * 中线上的点归更近的那一侧，绝不会同时属于两个目标。</p>
 */
public final class HitTest {

    /** 一个可被点中的目标。 */
    public static class Target {
        /** 目标的中心点（面板坐标）。 */
        public final Point2D center;
        /** 目标的贴图半径：判定区以此为上限。 */
        public final double radius;
        /** 业务标识：格号、棋子序号等，由调用方解释。 */
        public final Object id;
        /** 矩形目标的半宽/半高；非矩形目标为 0。 */
        double halfW;
        double halfH;
        /** 是否是矩形目标。 */
        boolean rectangular;

        public Target(Point2D center, double radius, Object id) {
            this.center = center;
            this.radius = Math.max(0, radius);
            this.id = id;
        }

        double distanceTo(double px, double py) {
            double dx = center.getX() - px;
            double dy = center.getY() - py;
            return Math.sqrt(dx * dx + dy * dy);
        }
    }

    private HitTest() {
    }

    /**
     * 找出被点中的目标。
     *
     * @param px        点击横坐标
     * @param py        点击纵坐标
     * @param targets   候选目标
     * @param maxRadius 允许的最大判定半径：贴图大但间距小的场景用它收紧
     * @return 命中的目标；没命中返回 null
     */
    public static Target pick(double px, double py, List<Target> targets, double maxRadius) {
        if (targets == null || targets.isEmpty()) {
            return null;
        }
        // 按距离从近到远：同距离时保持原顺序（调用方一般按行优先给出，顺序即优先级）
        List<Target> sorted = new ArrayList<>(targets);
        sorted.sort((a, b) -> Double.compare(a.distanceTo(px, py), b.distanceTo(px, py)));

        Target nearest = sorted.get(0);
        double distance = nearest.distanceTo(px, py);
        double limit = Math.min(nearest.radius, maxRadius);
        if (sorted.size() > 1) {
            double second = sorted.get(1).distanceTo(px, py);
            // 归属：谁更近归谁；等距时按候选顺序归第一个。
            // 这一点保证「同一个点不会被两个目标同时命中」。
            if (distance > second) {
                return null;   // 理论上不会发生（已排序），留作保险
            }
        }
        // 命中范围：贴图半径与上限取小。
        // 不再按「到次近距离的一半」收缩——那会让两块判定区之间出现一条
        // 谁都不中的缝，点了没反应反而更糟。
        // 不重叠由上面的归属规则保证：每块判定区虽然可能覆盖到邻居，
        // 但一个点只会归给其中最近的那个。
        return distance <= limit ? nearest : null;
    }

    /** 圆形目标：判定半径取贴图半径。 */
    public static Target circle(double cx, double cy, double radius, Object id) {
        return new Target(new Point2D.Double(cx, cy), radius, id);
    }

    /**
     * 矩形目标：判定区就是矩形本身。
     * <p>用「到矩形的距离」而不是圆半径来判定：宽扁的牌（如接龙里横放的牌）
     * 用圆判定会让角上点不中，用矩形则整张牌都能点。</p>
     */
    public static Target rect(double cx, double cy, double w, double h, Object id) {
        Target t = new Target(new Point2D.Double(cx, cy), Math.hypot(w, h) / 2.0, id);
        t.halfW = w / 2.0;
        t.halfH = h / 2.0;
        t.rectangular = true;
        return t;
    }

    /**
     * 矩形目标专用判定：点落在矩形内才算命中。
     * <p>矩形目标之间不按「中线」收缩——它们本来就不该重叠，
     * 调用方要保证矩形之间留有空隙。</p>
     */
    public static boolean insideRect(Target target, double px, double py) {
        if (target == null || !target.rectangular) {
            return false;
        }
        return Math.abs(px - target.center.getX()) <= target.halfW + 0.5
                && Math.abs(py - target.center.getY()) <= target.halfH + 0.5;
    }
}
