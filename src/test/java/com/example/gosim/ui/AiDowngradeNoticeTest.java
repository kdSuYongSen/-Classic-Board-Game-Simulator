package com.example.gosim.ui;

import com.example.gosim.ai.AiEngine;
import com.example.gosim.ai.AiMoveRunner;
import com.example.gosim.ai.Difficulty;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.core.Game;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * 端到端检查：AI 算得慢时界面不能卡、难度要自动降档、状态栏要有提示。
 *
 * <p>做法是把思考预算压到 1 毫秒，让正常速度的内置 AI 也必然「超时」，
 * 从而在真实窗口里跑通「后台计算 → 看门狗 → 保底落子 → 降档提示」整条链路。</p>
 */
class AiDowngradeNoticeTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @AfterEach
    void resetBudget() {
        AiMoveRunner.setBudgetOverrideForTests(null);
    }

    @Test
    void slowAiDowngradesAndTellsThePlayer() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AiMoveRunner.setBudgetOverrideForTests(120);
        AtomicReference<MainFrame> holder = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
            holder.set(frame);
            // 换成「一算就卡住」的引擎：1 毫秒的预算都超，超时必然发生
            frame.setGoEngineForTests(new StuckEngine());
            // 切成人机/机机：让 AI 自动应手，才能触发 performAiMove
            combo(frame, "playModeCombo").setSelectedItem(PlayMode.AI_VS_AI);
        });
        MainFrame frame = holder.get();
        try {
            long deadline = System.currentTimeMillis() + 6000;
            String status = "";
            while (System.currentTimeMillis() < deadline) {
                status = statusText(frame);
                if (status.contains("自动降为")) {
                    break;
                }
                Thread.sleep(60);
            }
            assertTrue(status.contains("自动降为"),
                    "超时后状态栏应提示已降档，实际：" + status);
            assertTrue(status.contains("入门"),
                    "普通档超时应降到「入门」，实际：" + status);
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    @Test
    void edtStaysResponsiveWhileAiThinks() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicReference<MainFrame> holder = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
            holder.set(frame);
            combo(frame, "playModeCombo").setSelectedItem(PlayMode.AI_VS_AI);
        });
        MainFrame frame = holder.get();
        try {
            Thread.sleep(300);   // 让 AI 真正开始想
            long startedAt = System.currentTimeMillis();
            SwingUtilities.invokeAndWait(() -> { });
            long latency = System.currentTimeMillis() - startedAt;
            // 阈值放宽到 1.5s：全量测试并发跑时 CPU 被抢，EDT 偶尔会排到 800ms 上下；
            // 真正的「同步阻塞」会接近 AI 思考预算（数秒），这个阈值仍能抓到。
            assertTrue(latency < 1500, "AI 思考时界面线程应立刻响应，实际排队 " + latency + "ms");
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    /** 故意算很久的引擎：模拟卡死的外部引擎。 */
    private static final class StuckEngine implements AiEngine {
        @Override
        public String name() {
            return "stuck";
        }

        @Override
        public Point chooseMove(Game game, Stone side, Difficulty difficulty) {
            try {
                Thread.sleep(4000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static JComboBox<PlayMode> combo(MainFrame frame, String field) {
        try {
            Field f = MainFrame.class.getDeclaredField(field);
            f.setAccessible(true);
            return (JComboBox<PlayMode>) f.get(frame);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String statusText(MainFrame frame) throws Exception {
        AtomicReference<String> text = new AtomicReference<>("");
        SwingUtilities.invokeAndWait(() -> {
            try {
                Field f = MainFrame.class.getDeclaredField("statusLabel");
                f.setAccessible(true);
                text.set(((JLabel) f.get(frame)).getText());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return text.get();
    }
}
