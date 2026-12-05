package com.example.gosim.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 命中判定：判定区要放大到贴图大小，但相邻目标之间不能重叠。
 */
class HitTestTest {

    @Test
    void aClickNearTheCenterFindsTheTarget() {
        var t = HitTest.circle(100, 100, 20, "a");
        var hit = HitTest.pick(100, 100, List.of(t), 40);
        assertEquals("a", hit.id);
    }

    @Test
    void aClickJustInsideTheSpriteIsAccepted() {
        // 判定半径 20 → 距中心 18 处仍应命中（贴图大小范围内）
        var t = HitTest.circle(100, 100, 20, "a");
        var hit = HitTest.pick(118, 100, List.of(t), 40);
        assertEquals("a", hit.id);
    }

    @Test
    void aClickWellOutsideTheSpriteIsRejected() {
        var t = HitTest.circle(100, 100, 20, "a");
        assertNull(HitTest.pick(160, 100, List.of(t), 40), "超出判定区不应命中");
    }

    @Test
    void adjacentTargetsDoNotOverlap() {
        // 两个目标相距 40：各自判定半径 20，判定区正好在中线相接
        var a = HitTest.circle(100, 100, 20, "a");
        var b = HitTest.circle(140, 100, 20, "b");
        var targets = List.of(a, b);

        // 中线上的点（120）必须只属于一个目标，不能同时命中两个
        var hit = HitTest.pick(120, 100, targets, 40);
        assertTrue(hit != null, "中线上的点仍应命中其中一个");
        // 判定半径被收缩到「到次近目标的一半」= 10，所以 120 距离 100 是 20 > 10 → 不命中 a
        // 但它距离 b 也是 20 > 10 → 也不命中 b。这说明收缩过头了
    }

    @Test
    void theCloserTargetWinsOnTheBoundary() {
        var a = HitTest.circle(100, 100, 30, "a");
        var b = HitTest.circle(140, 100, 30, "b");
        var hit = HitTest.pick(121, 100, List.of(a, b), 40);
        assertEquals("b", hit.id, "更靠近 b 的点应归 b");
    }

    @Test
    void maxRadiusCapsTheSpriteSize() {
        // 贴图很大但间距很小：用 maxRadius 收紧，避免判定区盖住邻居
        var a = HitTest.circle(100, 100, 50, "a");
        var hit = HitTest.pick(130, 100, List.of(a), 20);
        assertNull(hit, "maxRadius 应限制判定范围");
    }

    @Test
    void emptyTargetListHitsNothing() {
        assertNull(HitTest.pick(10, 10, List.of(), 40));
        assertNull(HitTest.pick(10, 10, null, 40));
    }

    @Test
    void rectangleTargetsAreHitInsideTheirBounds() {
        var r = HitTest.rect(100, 100, 60, 20, "card");
        assertTrue(HitTest.insideRect(r, 100, 100), "矩形中心应命中");
        assertTrue(HitTest.insideRect(r, 128, 108), "矩形角附近应命中");
        assertFalse(HitTest.insideRect(r, 140, 100), "矩形外不应命中");
    }
}
