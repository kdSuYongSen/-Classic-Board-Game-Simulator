package com.example.gosim.ai;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 执行器：不能卡界面，超时要降档并给出一手保底棋。
 *
 * <p>这些用例用「睡很久的假引擎」模拟 KataGo 卡住，把预算压到几十毫秒，
 * 检查三件事：请求立刻返回、超时后立刻有棋可走、降档状态能传递到界面。</p>
 */
class AiMoveRunnerTest {

    @AfterEach
    void clearOverride() {
        AiMoveRunner.setBudgetOverrideForTests(null);
    }

    @Test
    void easierWalksDownToEasyAndStops() {
        assertEquals(Difficulty.NORMAL, Difficulty.MEDIUM.easier());
        assertEquals(Difficulty.MEDIUM, Difficulty.HARD.easier());
        assertEquals(Difficulty.EASY, Difficulty.EASY.easier());
        assertTrue(Difficulty.EASY.isLowest());
        for (Difficulty d : Difficulty.values()) {
            assertTrue(d.budgetMs() > 0, d + " 必须有思考预算");
        }
        // 预算随档位递增：高档允许想更久
        assertTrue(Difficulty.EXPERT.budgetMs() > Difficulty.EASY.budgetMs());
    }

    @Test
    void fastEngineDeliversNormallyWithoutDowngrade() throws Exception {
        try (AiMoveRunner runner = new AiMoveRunner("test-fast")) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<AiMoveRunner.Delivery<String>> got = new AtomicReference<>();
            runner.request(Difficulty.HARD, () -> "move", () -> "rescue", delivery -> {
                got.set(delivery);
                latch.countDown();
            });
            assertTrue(latch.await(3, TimeUnit.SECONDS), "快引擎应正常交付");
            assertEquals(AiMoveRunner.Outcome.NORMAL, got.get().outcome());
            assertEquals("move", got.get().value());
            assertEquals(Difficulty.HARD, got.get().level());
            assertNull(runner.downgradedTo(), "没超时就不该降档");
        }
    }

    @Test
    void slowEngineTimesOutWithRescueMoveAndDowngrade() throws Exception {
        AiMoveRunner.setBudgetOverrideForTests(80);
        try (AiMoveRunner runner = new AiMoveRunner("test-slow")) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<AiMoveRunner.Delivery<String>> got = new AtomicReference<>();
            long startedAt = System.currentTimeMillis();
            runner.request(Difficulty.MEDIUM,
                    () -> {
                        Thread.sleep(5000);   // 模拟卡住的外部引擎
                        return "slow";
                    },
                    () -> "rescue",
                    delivery -> {
                        got.set(delivery);
                        latch.countDown();
                    });
            long submitCost = System.currentTimeMillis() - startedAt;
            assertTrue(submitCost < 200, "request 必须立刻返回，实际 " + submitCost + "ms");

            assertTrue(latch.await(2, TimeUnit.SECONDS), "超时后应立刻交付保底棋");
            assertEquals(AiMoveRunner.Outcome.DOWNGRADED, got.get().outcome());
            assertEquals("rescue", got.get().value());
            assertEquals(Difficulty.MEDIUM.easier(), got.get().level(), "应降一档");
            assertEquals(Difficulty.NORMAL, runner.downgradedTo());
        }
    }

    @Test
    void downgradeCarriesIntoNextMoveUntilReset() throws Exception {
        AiMoveRunner.setBudgetOverrideForTests(60);
        try (AiMoveRunner runner = new AiMoveRunner("test-carry")) {
            CountDownLatch first = new CountDownLatch(1);
            runner.request(Difficulty.HARD,
                    () -> { Thread.sleep(4000); return "slow"; },
                    () -> "rescue",
                    d -> first.countDown());
            assertTrue(first.await(2, TimeUnit.SECONDS));
            assertEquals(Difficulty.MEDIUM, runner.downgradedTo(), "HARD 超时应降到 MEDIUM");

            // 之后的请求即使玩家仍选 HARD，也按降档后的档位算
            assertEquals(Difficulty.MEDIUM, runner.effective(Difficulty.HARD));
            // 玩家主动调到更低档时尊重玩家
            assertEquals(Difficulty.EASY, runner.effective(Difficulty.EASY));

            runner.resetLevel();
            assertNull(runner.downgradedTo(), "开新局/改难度后应复位");
            assertEquals(Difficulty.HARD, runner.effective(Difficulty.HARD));
        }
    }

    @Test
    void errorFromEngineIsReportedNotSwallowed() throws Exception {
        try (AiMoveRunner runner = new AiMoveRunner("test-error")) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<AiMoveRunner.Delivery<String>> got = new AtomicReference<>();
            runner.request(Difficulty.NORMAL,
                    () -> { throw new IllegalStateException("boom"); },
                    () -> "rescue",
                    delivery -> {
                        got.set(delivery);
                        latch.countDown();
                    });
            assertTrue(latch.await(3, TimeUnit.SECONDS));
            assertEquals(AiMoveRunner.Outcome.ERROR, got.get().outcome());
            assertNotNull(got.get().error());
            assertEquals("boom", got.get().error().getMessage());
        }
    }

    @Test
    void workerThreadIsNotPoisonedByEarlierTimeout() throws Exception {
        // 超时会 cancel(true) 打断工作线程；若清理不干净，残留的中断标记会让
        // 下一次请求刚开算就自我中止——表现为「AI 突然不下棋了」，很难排查。
        AiMoveRunner.setBudgetOverrideForTests(50);
        try (AiMoveRunner runner = new AiMoveRunner("test-recover")) {
            CountDownLatch first = new CountDownLatch(1);
            runner.request(Difficulty.NORMAL,
                    () -> {
                        // 故意忽略中断地空转，模拟外部引擎：中断标记会真的留在这一线程上
                        long end = System.nanoTime() + 200_000_000L;
                        long sink = 0;
                        while (System.nanoTime() < end) {
                            sink += System.nanoTime() & 1;
                        }
                        return sink == 0 ? "spin" : "spin-done";
                    },
                    () -> "rescue",
                    d -> first.countDown());
            assertTrue(first.await(2, TimeUnit.SECONDS), "第一手应超时并交付保底");

            Thread.sleep(500);   // 等那个空转线程回到池里
            AiMoveRunner.setBudgetOverrideForTests(3000);

            CountDownLatch second = new CountDownLatch(1);
            AtomicReference<AiMoveRunner.Delivery<String>> got = new AtomicReference<>();
            runner.request(Difficulty.NORMAL,
                    () -> Thread.currentThread().isInterrupted() ? "poisoned" : "clean",
                    () -> "rescue",
                    delivery -> {
                        got.set(delivery);
                        second.countDown();
                    });
            assertTrue(second.await(3, TimeUnit.SECONDS));
            assertEquals(AiMoveRunner.Outcome.NORMAL, got.get().outcome(),
                    "第二手不该被上一次的中断标记拖累");
            assertEquals("clean", got.get().value());
        }
    }

    @Test
    void cancelDropsLateResult() throws Exception {
        AiMoveRunner.setBudgetOverrideForTests(5000);   // 不会因超时提前交付
        try (AiMoveRunner runner = new AiMoveRunner("test-cancel")) {
            CountDownLatch latch = new CountDownLatch(1);
            runner.request(Difficulty.NORMAL,
                    () -> { Thread.sleep(300); return "late"; },
                    () -> "rescue",
                    d -> latch.countDown());
            runner.cancel();
            assertFalse(latch.await(1200, TimeUnit.MILLISECONDS), "取消后不该再交付结果");
            assertFalse(runner.isBusy());
        }
    }
}
