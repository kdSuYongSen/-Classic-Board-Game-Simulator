package com.example.gosim.ui;

import com.example.gosim.ai.AiTiming;
import com.example.gosim.ai.Difficulty;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * 设置里的「AI 思考时限」必须真的写到配置上，否则玩家改了以为生效、其实还在用默认值。
 * <p>用不上模态对话框的自动化，所以直接驱动抽出来的控件构建 + 保存两步。</p>
 */
class AiTimeoutSettingsTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @AfterEach
    void cleanup() {
        AiTiming.resetToDefaults();
    }

    @Test
    void spinnersStartFromCurrentConfigAndSaveBack() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AiTiming.saveBudgets(new int[]{400, 900, 1600, 2600, 4000});
        AtomicReference<MainFrame> holder = new AtomicReference<>();
        Map<Difficulty, JSpinner> spinners = new EnumMap<>(Difficulty.class);
        AtomicReference<JPanel> row = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            holder.set(frame);
            row.set(frame.buildAiTimeoutControls(spinners));
        });
        MainFrame frame = holder.get();
        try {
            assertEquals(Difficulty.values().length, spinners.size(), "五档都要有控件");
            assertEquals(0.9, ((Number) spinners.get(Difficulty.NORMAL).getValue()).doubleValue(), 1e-9,
                    "控件初值应等于当前配置");
            assertEquals(12, row.get().getComponentCount(),
                    "五组「档位名 + 微调框」共 10 个组件，加分隔与恢复默认按钮共 12 个");

            SwingUtilities.invokeAndWait(() -> {
                spinners.get(Difficulty.EXPERT).setValue(6.0);
                spinners.get(Difficulty.HARD).setValue(3.5);
                frame.saveAiTimeouts(spinners);
            });
            assertEquals(6000, AiTiming.budgetMs(Difficulty.EXPERT));
            assertEquals(3500, AiTiming.budgetMs(Difficulty.HARD));
            assertEquals(900, AiTiming.budgetMs(Difficulty.NORMAL), "没动的档位应保持原值");
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    @Test
    void savingRejectsAnImpossibleLadder() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicReference<MainFrame> holder = new AtomicReference<>();
        Map<Difficulty, JSpinner> spinners = new EnumMap<>(Difficulty.class);
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            holder.set(frame);
            frame.buildAiTimeoutControls(spinners);
        });
        MainFrame frame = holder.get();
        try {
            SwingUtilities.invokeAndWait(() -> {
                // 把入门拖到 5 秒、大师拖到 0.5 秒：存下去应被抬成不减序列
                spinners.get(Difficulty.EASY).setValue(5.0);
                for (Difficulty d : new Difficulty[]{Difficulty.NORMAL, Difficulty.MEDIUM,
                        Difficulty.HARD, Difficulty.EXPERT}) {
                    spinners.get(d).setValue(0.5);
                }
                frame.saveAiTimeouts(spinners);
            });
            assertEquals(5000, AiTiming.budgetMs(Difficulty.EASY));
            assertEquals(5000, AiTiming.budgetMs(Difficulty.EXPERT), "高档不该比低档还短");
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }
}
