package com.example.gosim.ai;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 看门狗时限的配置：默认值、可调、单调、可复位。
 *
 * <p>这些值会写进用户偏好，所以每个用例结束都要复位，别把测试数字留在真机上。</p>
 */
class AiTimingTest {

    @AfterEach
    void cleanup() {
        AiTiming.setBudgetOverrideForTests(null);
        AiTiming.resetToDefaults();
    }

    @Test
    void defaultsMatchDifficultyTable() {
        AiTiming.resetToDefaults();
        for (Difficulty d : Difficulty.values()) {
            assertEquals(d.budgetMs(), AiTiming.budgetMs(d), d + " 默认时限应取难度表");
        }
    }

    @Test
    void savedValueTakesEffectImmediately() {
        AiTiming.saveBudgets(new int[]{600, 1200, 2000, 3000, 5000});
        assertEquals(600, AiTiming.budgetMs(Difficulty.EASY));
        assertEquals(5000, AiTiming.budgetMs(Difficulty.EXPERT));
    }

    @Test
    void lowerLevelsNeverOutlastHigherOnes() {
        // 手滑把入门设成 5 秒、其余设成 0.2 秒：结果必须是「越往上越不短」
        AiTiming.saveBudgets(new int[]{5000, 200, 200, 200, 200});
        int previous = Integer.MIN_VALUE;
        for (Difficulty d : Difficulty.values()) {
            int value = AiTiming.budgetMs(d);
            assertTrue(value >= previous, d + " 的时限不该比低档更短");
            previous = value;
        }
        assertEquals(5000, AiTiming.budgetMs(Difficulty.EASY));
        assertEquals(5000, AiTiming.budgetMs(Difficulty.EXPERT));
    }

    @Test
    void outOfRangeValuesAreClamped() {
        AiTiming.saveBudgets(new int[]{1, 1, 1, 1, 1});
        for (Difficulty d : Difficulty.values()) {
            assertEquals(AiTiming.MIN_MS, AiTiming.budgetMs(d), d + " 应被抬到下限");
        }
        AiTiming.saveBudgets(new int[]{999_999, 999_999, 999_999, 999_999, 999_999});
        for (Difficulty d : Difficulty.values()) {
            assertEquals(AiTiming.MAX_MS, AiTiming.budgetMs(d), d + " 应被压到上限");
        }
    }

    @Test
    void resetRestoresFactoryValues() {
        AiTiming.saveBudgets(new int[]{500, 500, 500, 500, 500});
        assertEquals(500, AiTiming.budgetMs(Difficulty.EXPERT));
        AiTiming.resetToDefaults();
        assertEquals(Difficulty.EXPERT.budgetMs(), AiTiming.budgetMs(Difficulty.EXPERT));
    }

    @Test
    void testOverrideBeatsSavedConfig() {
        AiTiming.saveBudgets(new int[]{3000, 3000, 3000, 3000, 3000});
        AiTiming.setBudgetOverrideForTests(80);
        assertEquals(80, AiTiming.budgetMs(Difficulty.EASY));
        AiTiming.setBudgetOverrideForTests(null);
        assertEquals(3000, AiTiming.budgetMs(Difficulty.EASY));
    }

    @Test
    void secondsAndMillisRoundTrip() {
        assertEquals(400, AiTiming.toMillis(0.4));
        assertEquals(1.6, AiTiming.toSeconds(1600), 1e-9);
        assertEquals(0.9, AiTiming.toSeconds(900), 1e-9);
        // 设置界面按 0.1 秒步进，来回换算不应漂移
        for (int ms = 200; ms <= 5000; ms += 100) {
            assertEquals(ms, AiTiming.toMillis(AiTiming.toSeconds(ms)), "往返换算 " + ms);
        }
    }

    @Test
    void nullDifficultyFallsBackToNormal() {
        AiTiming.resetToDefaults();
        assertEquals(Difficulty.NORMAL.budgetMs(), AiTiming.budgetMs(null));
    }
}
