package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;

import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static com.example.gosim.i18n.I18n.t;
import static org.junit.jupiter.api.Assertions.*;

/** 大厅面板的布局与按钮接线（无需真实显示器的离屏检查）。 */
class LobbyPanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void fourPlaquesSitInOneCenteredRow() {
        LobbyPanel panel = new LobbyPanel(() -> { }, () -> { }, () -> { }, () -> { });
        panel.setSize(1200, 676);
        panel.doLayout();

        assertEquals(4, panel.getComponentCount(), "大厅应有四个入口按钮");
        Component first = panel.getComponent(0);
        Component last = panel.getComponent(3);
        for (Component c : panel.getComponents()) {
            assertTrue(c instanceof JButton);
            assertEquals(first.getY(), c.getY(), "四个按钮应在同一行");
            assertTrue(c.getWidth() >= 118, "按钮过窄会被文字撑破");
            assertTrue(c.getWidth() <= 1200 / 2, "按钮过宽会挤在一起");
        }
        assertTrue(last.getX() > first.getX(), "按钮从左到右排列");
        // 居中：左右留白一致
        assertEquals(panel.getWidth() - last.getX() - last.getWidth(), first.getX(), 2);
    }

    @Test
    void plaquesAreLocalizedAndClickable() {
        AtomicInteger started = new AtomicInteger();
        LobbyPanel panel = new LobbyPanel(started::incrementAndGet, () -> { }, () -> { }, () -> { });
        panel.setSize(1200, 676);
        panel.doLayout();

        String[] expected = {t("menu.start"), t("menu.join"), t("menu.settings"), t("menu.github")};
        for (int i = 0; i < expected.length; i++) {
            JButton b = (JButton) panel.getComponent(i);
            assertEquals(expected[i], b.getText(), "第 " + (i + 1) + " 个按钮文案");
        }

        ((JButton) panel.getComponent(0)).doClick();
        assertEquals(1, started.get(), "开始游戏按钮应触发回调");
    }

    @Test
    void prefersSixteenByNine() {
        LobbyPanel panel = new LobbyPanel(() -> { }, () -> { }, () -> { }, () -> { });
        double ratio = panel.getPreferredSize().getWidth() / panel.getPreferredSize().getHeight();
        assertEquals(16.0 / 9.0, ratio, 0.05, "大厅初始比例应与背景图一致");
    }

    /** 悬停要“提亮 + 上浮”，按下要“压暗 + 内凹”，不能只有点击位移。 */
    @Test
    void hoverAndPressAreVisuallyDistinct() throws Exception {
        LobbyPanel panel = new LobbyPanel(() -> { }, () -> { }, () -> { }, () -> { });
        panel.setSize(1200, 676);
        panel.doLayout();
        panel.validate();
        JButton button = (JButton) panel.getComponent(0);

        int idle = brightness(panel, button);

        button.getModel().setRollover(true);
        tick(button, 30);
        int hover = brightness(panel, button);
        assertTrue(hover > idle + 6, "悬停应明显提亮（当前 " + hover + " vs " + idle + "）");

        button.getModel().setArmed(true);
        button.getModel().setPressed(true);
        int press = brightness(panel, button);
        assertTrue(press < hover - 6, "按下应明显压暗（当前 " + press + " vs " + hover + "）");

        button.getModel().setArmed(false);
        button.getModel().setPressed(false);
        button.getModel().setRollover(false);
        tick(button, 30);
        assertEquals(idle, brightness(panel, button), 6, "移开鼠标应回到常态");
    }

    /** 驱动匾额的悬停缓动（PlaqueButton 是私有内部类，这里用反射调它自己的动画步进）。 */
    private static void tick(JButton button, int times) throws Exception {
        Method animate = button.getClass().getDeclaredMethod("animate");
        animate.setAccessible(true);
        for (int i = 0; i < times; i++) {
            animate.invoke(button);
        }
    }

    /** 截取指定按钮区域的平均亮度。 */
    private static int brightness(LobbyPanel panel, JButton button) {
        BufferedImage img = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        panel.paint(g);
        g.dispose();
        Rectangle r = button.getBounds();
        int x0 = r.x + 8, y0 = r.y + 8, x1 = r.x + r.width - 8, y1 = r.y + r.height - 8;
        long sum = 0;
        int n = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int rgb = img.getRGB(x, y);
                int r0 = (rgb >> 16) & 0xFF, g0 = (rgb >> 8) & 0xFF, b0 = rgb & 0xFF;
                sum += (r0 * 299 + g0 * 587 + b0 * 114) / 1000;
                n++;
            }
        }
        return (int) (sum / Math.max(1, n));
    }
}
