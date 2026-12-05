package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.poker.PokerVariant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/** 扑克面板：四种玩法都能离屏绘制，手牌牌数正确且重叠排列。 */
class PokerPanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void everyVariantPaintsWithoutError() {
        for (PokerVariant v : PokerVariant.values()) {
            PokerPanel panel = new PokerPanel(v, () -> { });
            panel.setSize(1000, 660);
            layoutAll(panel);
            BufferedImage img = new BufferedImage(1000, 660, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            assertDoesNotThrow(() -> panel.paint(g), v + " 应能正常绘制");
            g.dispose();
            // 牌桌背景应为绿色毡面：中心偏绿
            int rgb = img.getRGB(200, 330);
            int green = (rgb >> 8) & 0xFF;
            assertTrue(green > 40 && green > (rgb & 0xFF), v + " 背景应是绿色毡面，实际 " + Integer.toHexString(rgb));
        }
    }

    @Test
    void doudizhuHandIsFannedWhenCrowded() throws Exception {
        PokerPanel panel = new PokerPanel(PokerVariant.DOUDIZHU, () -> { });
        panel.setSize(1000, 660);
        layoutAll(panel);

        JPanel hand = handFan(panel);
        assertEquals(17, hand.getComponentCount(), "斗地主起手 17 张");

        Component first = hand.getComponent(0);
        Component second = hand.getComponent(1);
        int step = second.getX() - first.getX();
        assertTrue(step < first.getWidth(), "牌多时应重叠排列（step=" + step + "）");
        assertTrue(step >= 20, "每张至少露出角标（step=" + step + "）");
    }

    @Test
    void handfulOfCardsAreCentred() throws Exception {
        PokerPanel panel = new PokerPanel(PokerVariant.TEXAS_HOLDEM, () -> { });
        panel.setSize(1000, 660);
        layoutAll(panel);

        JPanel hand = handFan(panel);
        assertEquals(2, hand.getComponentCount(), "德州起手 2 张");
        Component first = hand.getComponent(0);
        Component last = hand.getComponent(1);
        int leftGap = first.getX();
        int rightGap = hand.getWidth() - (last.getX() + last.getWidth());
        assertTrue(Math.abs(leftGap - rightGap) <= 4, "两张牌应水平居中（左 " + leftGap + " / 右 " + rightGap + "）");
    }

    private static JPanel handFan(PokerPanel panel) throws Exception {
        Field f = PokerPanel.class.getDeclaredField("handFan");
        f.setAccessible(true);
        return (JPanel) f.get(panel);
    }

    private static void layoutAll(Component c) {
        if (!(c instanceof java.awt.Container container)) return;
        container.doLayout();
        for (Component child : container.getComponents()) {
            layoutAll(child);
        }
    }
}
