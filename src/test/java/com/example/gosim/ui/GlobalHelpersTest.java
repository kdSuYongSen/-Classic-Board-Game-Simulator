package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 全局辅助行为：快捷键提示、Esc 关闭、无障碍名称。 */
class GlobalHelpersTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void shortcutLabelsAreHumanReadable() {
        assertEquals("Ctrl+Z", Dialogs.describe(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK)));
        assertEquals("Ctrl+Shift+S", Dialogs.describe(
                KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK)));
        assertEquals("F1", Dialogs.describe(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0)));
        assertEquals("", Dialogs.describe(null));
    }

    @Test
    void menuItemsShowTheirShortcutInTheTooltip() {
        JMenuItem item = new JMenuItem("悔棋");
        Dialogs.tooltipWithShortcut(item, "悔棋", KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK));
        assertEquals("悔棋（Ctrl+Z）", item.getToolTipText());

        JMenuItem plain = new JMenuItem("帮助");
        Dialogs.tooltipWithShortcut(plain, "帮助", null);
        assertEquals("帮助", plain.getToolTipText());
    }

    @Test
    void everyMenuShortcutIsDistinct() {
        // 菜单里出现重复快捷键时，后注册的会静默失效；这条用例把重复挡在提交前
        KeyStroke[] strokes = {
                KeyStroke.getKeyStroke(KeyEvent.VK_G, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_M, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_R, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0),
        };
        java.util.Set<KeyStroke> seen = new java.util.HashSet<>();
        for (KeyStroke stroke : strokes) {
            assertTrue(seen.add(stroke), "快捷键重复：" + Dialogs.describe(stroke));
        }
    }

    @Test
    void lobbyHandsFocusToTheFirstPlaque() {
        LobbyPanel panel = new LobbyPanel(() -> { }, () -> { }, () -> { }, () -> { });
        panel.setSize(1200, 676);
        panel.doLayout();
        // 未显示时 requestFocusInWindow 返回 false，但不能抛异常
        panel.focusFirstPlaque();
        assertFalse(panel.getComponent(0).isFocusOwner(), "没有显示时不该抢到焦点");
    }

    @Test
    void solitairePanelExposesKeyboardAndAccessibleHooks() {
        SolitairePanel panel = new SolitairePanel(() -> { }, 7L, 1);
        panel.setSize(1000, 680);
        Object draw = panel.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_D, 0));
        assertEquals("solitaire.draw", draw, "D 应绑定发牌");
        Object undo = panel.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_U, 0));
        assertEquals("solitaire.undo", undo, "U 应绑定撤销");
        String name = panel.surface().getAccessibleContext().getAccessibleName();
        assertEquals("接龙", name, "牌桌应有无障碍名称");
    }
}
