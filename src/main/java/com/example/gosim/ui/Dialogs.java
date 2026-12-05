package com.example.gosim.ui;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JMenuItem;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

/**
 * 全局辅助小工具：各对话框统一的「Esc 关闭」与菜单快捷键提示。
 * <p>这些行为集中在这里，是为了让所有弹窗表现一致——键盘用户不需要去摸右上角的关闭按钮，
 * 鼠标用户把光标停在菜单项上就能看到对应的快捷键。</p>
 */
final class Dialogs {

    private Dialogs() {
    }

    /**
     * 让对话框支持 Esc 关闭（等价于点关闭/取消）。
     * <p>用 WHEN_IN_FOCUSED_WINDOW 绑定，焦点在表格、输入框里也照样生效。</p>
     */
    static void closeOnEscape(JDialog dialog) {
        JRootPane root = dialog.getRootPane();
        String action = "close-on-escape";
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), action);
        root.getActionMap().put(action, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialog.dispose();
            }
        });
    }

    /** 把快捷键写进菜单项提示（例如「悔棋（Ctrl+Z）」），鼠标悬停即可看到。 */
    static void tooltipWithShortcut(JMenuItem item, String text, KeyStroke accelerator) {
        if (accelerator == null) {
            item.setToolTipText(text);
            return;
        }
        item.setToolTipText(text + "（" + describe(accelerator) + "）");
    }

    /** 把 KeyStroke 描述成 Ctrl+Z 这种人类看得懂的写法。 */
    static String describe(KeyStroke stroke) {
        if (stroke == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int modifiers = stroke.getModifiers();
        if ((modifiers & InputEvent.CTRL_DOWN_MASK) != 0) {
            sb.append("Ctrl+");
        }
        if ((modifiers & InputEvent.ALT_DOWN_MASK) != 0) {
            sb.append("Alt+");
        }
        if ((modifiers & InputEvent.SHIFT_DOWN_MASK) != 0) {
            sb.append("Shift+");
        }
        int code = stroke.getKeyCode();
        if (code >= KeyEvent.VK_0 && code <= KeyEvent.VK_Z) {
            sb.append((char) code);
        } else {
            sb.append(KeyEvent.getKeyText(code));
        }
        return sb.toString();
    }
}
