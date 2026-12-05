package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.solitaire.SolitaireGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 接龙面板：离屏绘制、鼠标选牌落牌、键盘发牌与撤销。 */
class SolitairePanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static SolitairePanel panel() {
        SolitairePanel panel = new SolitairePanel(() -> { }, 42L, 1);
        panel.setSize(1000, 680);
        layoutAll(panel);
        return panel;
    }

    @Test
    void paintsCardTableOffscreen() {
        SolitairePanel panel = panel();
        BufferedImage img = new BufferedImage(1000, 680, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        // 桌面应是绿毡：绿色分量明显高于红蓝的像素要占相当比例
        int felt = 0;
        int cards = 0;
        for (int x = 0; x < img.getWidth(); x += 4) {
            for (int y = 0; y < img.getHeight(); y += 4) {
                int rgb = img.getRGB(x, y);
                int red = (rgb >> 16) & 0xFF;
                int green = (rgb >> 8) & 0xFF;
                int blue = rgb & 0xFF;
                if (green > red + 12 && green > blue + 12) {
                    felt++;
                } else if (red > 200 && green > 200 && blue > 200) {
                    cards++;
                }
            }
        }
        int samples = (img.getWidth() / 4) * (img.getHeight() / 4);
        assertTrue(felt > samples / 4, "接龙桌面应是大片绿色毡面，实际 " + felt + "/" + samples);
        assertTrue(cards > 100, "牌桌上应画出牌面（白色像素过少：" + cards + "）");
        // 发牌堆位置应是牌背（蓝多于红）
        Point stock = panel.surface().slotCenter(SolitaireGame.Pile.STOCK, 0);
        int rgb = img.getRGB(stock.x, stock.y);
        assertTrue((rgb & 0xFF) > ((rgb >> 16) & 0xFF), "发牌堆应是偏蓝的牌背，实际 " + Integer.toHexString(rgb));
    }

    @Test
    void clickingStockDrawsACard() {
        SolitairePanel panel = panel();
        int before = panel.game().waste().size();
        Point p = panel.surface().slotCenter(SolitaireGame.Pile.STOCK, 0);
        click(panel, p);
        assertEquals(before + 1, panel.game().waste().size(), "点发牌堆应翻出一张牌");
        assertEquals(23, panel.game().stock().size());
    }

    @Test
    void clickingAroundKeepsExactlyFiftyTwoCards() {
        SolitairePanel panel = panel();
        click(panel, panel.surface().slotCenter(SolitaireGame.Pile.STOCK, 0));
        click(panel, panel.surface().slotCenter(SolitaireGame.Pile.STOCK, 0));
        // 乱点几处：牌永远不会凭空消失或多出来
        click(panel, panel.surface().slotCenter(SolitaireGame.Pile.TABLEAU, 3));
        click(panel, panel.surface().slotCenter(SolitaireGame.Pile.TABLEAU, 0));
        click(panel, panel.surface().slotCenter(SolitaireGame.Pile.WASTE, 0));
        click(panel, panel.surface().slotCenter(SolitaireGame.Pile.FOUNDATION, 0));
        assertEquals(52, totalCards(panel), "任何时候桌面都应是 52 张牌");
    }

    private static int totalCards(SolitairePanel panel) {
        SolitaireGame game = panel.game();
        int n = game.stock().size() + game.waste().size() + game.foundationCards();
        for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
            n += game.pileSize(SolitaireGame.Pile.TABLEAU, i);
        }
        return n;
    }

    @Test
    void keyboardShortcutsDrawAndUndo() {
        SolitairePanel panel = panel();
        trigger(panel, KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_D, 0));
        assertEquals(1, panel.game().waste().size(), "按 D 应发一张牌");
        boolean undone = panel.undo();
        assertTrue(undone, "撤销应成功");
        assertEquals(0, panel.game().waste().size(), "撤销后弃牌堆应清空");
        assertEquals(24, panel.game().stock().size());
    }

    @Test
    void hintDoesNotChangeTheBoard() {
        SolitairePanel panel = panel();
        long key = panel.game().stateKey();
        panel.hint();
        assertEquals(key, panel.game().stateKey(), "提示只是高亮，不应改动牌局");
    }

    @Test
    void newDealResetsTheBoard() {
        SolitairePanel panel = panel();
        trigger(panel, KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_D, 0));
        assertTrue(panel.game().moveCount() > 0);
        panel.restart();
        assertEquals(0, panel.game().moveCount(), "重开本局应回到起手状态");
        assertFalse(panel.isWon());
    }

    @Test
    void winIsPromptedExactlyOnce() {
        // 种子 1 的快进路线能打通；离屏时不会真的弹窗，只记录「已提示」
        SolitairePanel panel = new SolitairePanel(() -> { }, 1L, 1);
        com.example.gosim.solitaire.SolitaireAi.AutoPlayer ai =
                new com.example.gosim.solitaire.SolitaireAi.AutoPlayer(panel.game());
        int guard = 0;
        while (guard++ < 600 && !panel.isWon() && ai.next() != null) {
            // 一路走到通关
        }
        assertTrue(panel.isWon(), "种子 1 应能打通");
        assertTrue(panel.onWinReached(), "通关后应触发一次结束提示");
        assertFalse(panel.onWinReached(), "同一个牌局不应反复弹提示");
    }

    @Test
    void redealAllowsPromptAgain() {
        SolitairePanel panel = new SolitairePanel(() -> { }, 1L, 1);
        com.example.gosim.solitaire.SolitaireAi.AutoPlayer ai =
                new com.example.gosim.solitaire.SolitaireAi.AutoPlayer(panel.game());
        int guard = 0;
        while (guard++ < 600 && !panel.isWon() && ai.next() != null) {
            // 打到通关
        }
        assertTrue(panel.onWinReached());
        panel.restart();
        assertFalse(panel.isWon(), "重开后回到起手状态");
        assertFalse(panel.onWinReached(), "没通关时不该弹提示");
    }

    private static void click(SolitairePanel panel, Point point) {
        MouseEvent event = new MouseEvent(panel.surface(), MouseEvent.MOUSE_PRESSED,
                System.currentTimeMillis(), 0, point.x, point.y, 1, false, MouseEvent.BUTTON1);
        panel.surface().dispatchEvent(event);
    }

    private static void trigger(SolitairePanel panel, KeyStroke stroke) {
        Object key = panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(stroke);
        assertNotNull(key, "应绑定了快捷键 " + stroke);
        Object action = panel.getActionMap().get(key);
        assertNotNull(action);
        ((AbstractAction) action).actionPerformed(new java.awt.event.ActionEvent(panel, 0, ""));
    }

    private static void layoutAll(java.awt.Component c) {
        if (!(c instanceof java.awt.Container container)) {
            return;
        }
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            layoutAll(child);
        }
    }
}
