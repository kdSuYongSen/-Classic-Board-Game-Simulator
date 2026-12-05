package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;

import javax.swing.AbstractButton;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.MouseEvent;

/**
 * 全局按钮点击音。
 * <p>装在 AWT 事件层而不是逐个按钮里挂监听：主窗口、弹窗、菜单、对话框里的按钮都能覆盖，
 * 以后新增按钮也不用逐个记得加。只响应鼠标释放，键盘触发不响。</p>
 */
final class UiSounds {

    private static boolean installed;

    private UiSounds() {
    }

    static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        AWTEventListener listener = event -> {
            if (!(event instanceof MouseEvent mouse) || mouse.getID() != MouseEvent.MOUSE_RELEASED) {
                return;
            }
            if (!(mouse.getSource() instanceof Component source)) {
                return;
            }
            Component candidate = source;
            while (candidate != null && !(candidate instanceof AbstractButton)) {
                candidate = candidate.getParent();
            }
            if (candidate instanceof AbstractButton button && button.isEnabled() && button.isShowing()) {
                SoundController.get().play(SoundEffect.CLICK);
            }
        };
        try {
            Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK);
        } catch (RuntimeException ignored) {
            // 受限环境没有事件监听权限时静默跳过，不影响按钮本身
        }
    }
}
