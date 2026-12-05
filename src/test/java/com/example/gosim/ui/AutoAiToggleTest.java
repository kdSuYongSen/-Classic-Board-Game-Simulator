package com.example.gosim.ui;

import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 「AI 行动」按钮点一次常开、再点停止的行为。 */
class AutoAiToggleTest {

    @Test
    void toggleKeepsSteppingUntilClickedAgain() throws Exception {
        AtomicInteger steps = new AtomicInteger();
        AtomicBoolean canStep = new AtomicBoolean(true);
        AtomicReference<AutoAiToggle> toggle = new AtomicReference<>();
        JButton button = new JButton("AI Action");

        SwingUtilities.invokeAndWait(() -> toggle.set(new AutoAiToggle(
                button, canStep::get, () -> {
            steps.incrementAndGet();
            // 面板每次走完都会 refresh，持续模式在这里续上下一步
            toggle.get().refresh(true);
        }, 20)));

        SwingUtilities.invokeAndWait(() -> toggle.get().setOn(true));
        assertTrue(toggle.get().isOn());
        await(() -> steps.get() >= 3);

        SwingUtilities.invokeAndWait(() -> toggle.get().setOn(false));
        assertFalse(toggle.get().isOn());
        int stoppedAt = steps.get();
        Thread.sleep(120);
        assertEquals(stoppedAt, steps.get(), "停止后不应继续自动走棋");
    }

    @Test
    void offButtonIgnoresAiTurnsUntilTurnedOn() throws Exception {
        AtomicInteger steps = new AtomicInteger();
        AtomicReference<AutoAiToggle> toggle = new AtomicReference<>();
        JButton button = new JButton("AI Action");
        SwingUtilities.invokeAndWait(() -> toggle.set(new AutoAiToggle(
                button, () -> true, steps::incrementAndGet, 20)));

        SwingUtilities.invokeAndWait(() -> toggle.get().refresh(true));
        Thread.sleep(80);
        assertEquals(0, steps.get(), "未打开时即使轮到 AI 也不该走");
    }

    private static void await(BooleanCondition condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!condition.get() && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
        assertTrue(condition.get(), "等待自动走子超时");
    }

    @FunctionalInterface
    private interface BooleanCondition {
        boolean get();
    }
}
