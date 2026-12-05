package com.example.gosim.flight;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlightGameTest {

    /** 断言中文文案，固定简中避免受用户语言偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void setupHas4Colors4Planes() {
        FlightGame g = new FlightGame(1);
        for (FlightColor c : FlightColor.values()) {
            assertEquals(4, g.planes(c).length);
            for (FlightGame.Plane p : g.planes(c)) assertTrue(p.inBase());
        }
        assertEquals(FlightColor.RED, g.current());
    }

    @Test
    void onlySixCanTakeOff() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane inBase = g.plane(FlightColor.RED, 0);
        FlightGame.Plane flying = g.plane(FlightColor.RED, 1);
        flying.setProgress(10);
        g.roll(3);
        assertTrue(g.canMove(flying), "飞行中的飞机可以走 3 格");
        assertFalse(g.canMove(inBase), "3 点不能让基地里的飞机起飞");
        assertTrue(g.move(flying));
        assertEquals(0, g.dice(), "走完清空骰点");
    }

    @Test
    void sixTakesOffAndKeepsTheTurn() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane p = g.plane(FlightColor.RED, 0);
        g.roll(6);
        assertTrue(g.canMove(p), "6 点可以起飞");
        assertTrue(g.move(p));
        assertEquals(0, p.progress());
        assertEquals(FlightColor.RED, g.current(), "掷6起飞后仍轮到红方（可再掷）");
    }

    @Test
    void cannotRerollBeforeMoving() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane p = g.plane(FlightColor.RED, 0);
        p.setProgress(5);
        g.roll(2);
        assertEquals(2, g.dice());
        // 已掷出 2 还没走，此时再掷必须被拒绝，否则玩家可以一直重掷挑点数
        assertEquals(0, g.roll(6), "掷完未走时不能重掷");
        assertEquals(2, g.dice(), "骰点不能被第二次掷骰覆盖");
        assertTrue(g.move(p), "仍应按原来的 2 点走子");
        assertEquals(7, p.progress());
    }

    @Test
    void moveAdvancesPlane() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane p = g.plane(FlightColor.RED, 0);
        p.setProgress(6); // 6+3=9，不踩跳跃格(9%4!=0)
        g.roll(3);
        assertTrue(g.canMove(p));
        assertTrue(g.move(p));
        assertEquals(9, p.progress());
        assertEquals(FlightColor.YELLOW, g.current(), "非6点移动后换手");
    }

    @Test
    void jumpOnOwnColorCell() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane p = g.plane(FlightColor.RED, 0);
        p.setProgress(1); // 掷3 → progress 4 (4%4==0) 应跳到 8
        g.roll(3);
        assertTrue(g.move(p));
        assertEquals(8, p.progress(), "踩同色格应额外跳4格");
    }

    @Test
    void captureSendsOpponentHome() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane red = g.plane(FlightColor.RED, 0);
        FlightGame.Plane yellow = g.plane(FlightColor.YELLOW, 0);
        // 红起点0，黄起点13。红飞到环形格13需 progress=13；黄在起点 progress=0 → 环形13
        red.setProgress(10);
        yellow.setProgress(0); // 环形13
        g.roll(3); // 红 progress 13 → 环形13，撞黄
        assertTrue(g.move(red));
        assertEquals(-1, yellow.progress(), "被撞应回基地");
    }

    @Test
    void mustReachFinishExactly() {
        FlightGame g = new FlightGame(1);
        FlightGame.Plane p = g.plane(FlightColor.RED, 0);
        p.setProgress(55);
        g.roll(4);                      // 55+4=59>57，红方无子可动 → 自动轮空
        assertNotEquals(FlightColor.RED, g.current());
        for (int i = 0; i < 4 && g.current() != FlightColor.RED; i++) {
            g.endTurn();                // 其余三方依次轮空，回到红方
        }
        assertEquals(FlightColor.RED, g.current());
        g.roll(2);
        assertTrue(g.canMove(p));
        assertTrue(g.move(p));
        assertTrue(p.finished());
    }

    @Test
    void winWhenAllFourFinish() {
        FlightGame g = new FlightGame(1);
        for (int i = 0; i < 3; i++) g.plane(FlightColor.RED, i).setProgress(57);
        FlightGame.Plane last = g.plane(FlightColor.RED, 3);
        last.setProgress(56);
        g.roll(1);
        assertTrue(g.move(last));
        assertEquals(FlightColor.RED, g.winner());
        assertEquals(4, g.finishedCount(FlightColor.RED));
    }

    @Test
    void aiCanAct() {
        FlightGame g = new FlightGame(1);
        assertTrue(g.aiAct());
        assertTrue(g.lastAction().contains("掷出") || g.lastAction().contains("轮到"),
                "AI 应有掷骰/走子动作: " + g.lastAction());
    }
}
