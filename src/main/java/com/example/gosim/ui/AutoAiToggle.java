package com.example.gosim.ui;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.AbstractButton;
import javax.swing.Timer;
import java.util.function.BooleanSupplier;

/**
 * 「AI 行动」按钮的持续模式：点一次打开，之后每次轮到 AI 都自动走；再点一次停止。
 *
 * <p>用一次性 Timer 串起每一步，步与步之间留一点间隔，既看得清落子也不会卡住 EDT。
 * 面板在每次 refresh 时调用 {@link #refresh(boolean)}，按钮打开且轮到 AI 时会自动续上。</p>
 */
final class AutoAiToggle {

    private static final int STEP_DELAY_MS = 500;

    private final AbstractButton button;
    private final BooleanSupplier canStep;
    private final Runnable step;
    private final Timer timer;
    private final String offText;
    private boolean on;

    AutoAiToggle(AbstractButton button, BooleanSupplier canStep, Runnable step) {
        this(button, canStep, step, STEP_DELAY_MS);
    }

    /** 测试用：可缩短步长间隔，避免测试等待半秒。 */
    AutoAiToggle(AbstractButton button, BooleanSupplier canStep, Runnable step, int delayMs) {
        this.button = button;
        this.canStep = canStep;
        this.step = step;
        this.offText = button.getText();
        this.timer = new Timer(delayMs, e -> {
            if (on && canStep.getAsBoolean()) {
                step.run();
            }
        });
        this.timer.setRepeats(false);
        button.addActionListener(e -> setOn(!on));
        syncText();
    }

    boolean isOn() { return on; }

    /** 打开/关闭持续模式；打开时若正轮到 AI，立刻排一步。 */
    void setOn(boolean value) {
        if (on != value) {
            on = value;
            syncText();
        }
        if (on) {
            schedule();
        } else {
            timer.stop();
        }
    }

    /**
     * 面板状态变化后同步按钮可用性，并按需要续上下一步。
     *
     * @param canClick 关闭状态下是否允许点击（即当前是否轮到 AI）
     */
    void refresh(boolean canClick) {
        // 打开状态下始终可点，方便随时停；关闭时只在 AI 回合可点。
        button.setEnabled(on || canClick);
        schedule();
    }

    /** 切换玩法/离开房间时停止计时，避免旧面板继续走棋。 */
    void stop() {
        timer.stop();
    }

    private void schedule() {
        if (on && canStep.getAsBoolean() && !timer.isRunning()) {
            timer.restart();
        }
    }

    private void syncText() {
        button.setText(on ? t("ai.autoRunning") : offText);
        button.setSelected(on);
    }
}
