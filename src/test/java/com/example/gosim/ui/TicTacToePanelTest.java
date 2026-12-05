package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.tictactoe.TicTacToeGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import javax.swing.KeyStroke;
import java.awt.event.MouseEvent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 井字棋面板：离屏绘制、鼠标/键盘落子、撤销、提示、AI 应手与通关提示。 */
class TicTacToePanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static TicTacToePanel panel() {
        TicTacToePanel panel = new TicTacToePanel(() -> { }, null);
        panel.setSize(680, 620);
        layoutAll(panel);
        return panel;
    }

    @Test
    void paintsBoardOffscreen() {
        TicTacToePanel panel = panel();
        BufferedImage img = new BufferedImage(680, 620, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        int rgb = img.getRGB(340, 310);
        assertTrue(((rgb >> 16) & 0xFF) > 100, "棋盘应是浅木色，实际 " + Integer.toHexString(rgb));
    }

    @Test
    void clickingACellPlacesCross() {
        TicTacToePanel panel = panel();
        Point centre = cellCentre(panel, 0, 0);
        MouseEvent click = new java.awt.event.MouseEvent(panel.surface(),
                java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                0, centre.x, centre.y, 1, false, java.awt.event.MouseEvent.BUTTON1);
        panel.surface().dispatchEvent(click);
        assertEquals(TicTacToeGame.Mark.X, panel.game().cell(0), "点左上角应落 X");
        assertEquals(1, panel.game().moves());
    }

    @Test
    void numberKeysPlaceIntoMatchingCells() {
        TicTacToePanel panel = panel();
        trigger(panel, KeyStroke.getKeyStroke(KeyEvent.VK_5, 0));
        assertEquals(TicTacToeGame.Mark.X, panel.game().cell(4), "按 5 应落在中心");
        trigger(panel, KeyStroke.getKeyStroke(KeyEvent.VK_9, 0));
        assertNull(panel.game().cell(8), "AI 回合时玩家不能抢下");
        panel.aiStep();
        assertEquals(2, panel.game().moves(), "AI 应手后共两手");
    }

    @Test
    void hintDoesNotChangeBoard() {
        TicTacToePanel panel = panel();
        long key = panel.game().stateKey();
        panel.hint();
        assertEquals(key, panel.game().stateKey(), "提示只高亮不改局面");
    }

    @Test
    void aiStepAnswersAsCircle() {
        TicTacToePanel panel = panel();
        panel.place(0);
        assertEquals(TicTacToeGame.Mark.O, panel.game().currentPlayer());
        panel.aiStep();
        assertEquals(2, panel.game().moves(), "AI 应下一手");
        int circles = 0;
        for (int i = 0; i < 9; i++) {
            if (panel.game().cell(i) == TicTacToeGame.Mark.O) {
                circles++;
            }
        }
        assertEquals(1, circles, "AI 应恰好落一枚 O");
    }

    @Test
    void undoReturnsToHumanTurn() {
        TicTacToePanel panel = panel();
        panel.place(4);
        panel.aiStep();
        assertEquals(2, panel.game().moves());
        assertTrue(panel.undo());
        assertEquals(0, panel.game().moves(), "人机模式下撤销应退回玩家回合");
        assertEquals(TicTacToeGame.Mark.X, panel.game().currentPlayer());
    }

    @Test
    void hotSeatModeLetsBothPlayersPlace() {
        TicTacToePanel panel = panel();
        panel.toggleMode();
        panel.place(0);
        panel.place(1);
        assertEquals(TicTacToeGame.Mark.X, panel.game().cell(0));
        assertEquals(TicTacToeGame.Mark.O, panel.game().cell(1));
    }

    @Test
    void winIsPromptedExactlyOnce() {
        TicTacToePanel panel = panel();
        panel.toggleMode();   // 双人：自己走完一整局
        for (int i : new int[]{0, 3, 1, 4, 2}) {
            panel.place(i);
        }
        assertTrue(panel.game().isWon());
        assertTrue(panel.winPrompted(), "最后一手落下时就应触发结束提示");
        assertFalse(panel.onWinReached(), "同一局不应重复弹窗");
    }

    /** 测试用联机链路：记录发出去的每一手。 */
    private static final class FakeLink implements RemoteLink {
        final java.util.List<String> sent = new java.util.ArrayList<>();
        boolean myTurn;
        boolean host;
        int resets;

        FakeLink(boolean host, boolean myTurn) {
            this.host = host;
            this.myTurn = myTurn;
        }

        @Override
        public boolean myTurn() {
            return myTurn;
        }

        @Override
        public void sendMove(String payload) {
            sent.add(payload);
        }

        @Override
        public void sendReset(String prefix) {
            resets++;
        }

        @Override
        public boolean isHost() {
            return host;
        }
    }

    @Test
    void remoteModeBlocksMovesWhenItIsNotYourTurn() {
        TicTacToePanel panel = new TicTacToePanel(() -> { }, null);
        FakeLink link = new FakeLink(false, false);
        panel.setRemoteLink(link);

        panel.place(0);
        assertEquals(0, panel.game().moves(), "对手回合不能落子");
        assertTrue(link.sent.isEmpty());

        link.myTurn = true;
        panel.place(0);
        assertEquals(1, panel.game().moves());
        assertEquals(java.util.List.of("ttt|0"), link.sent, "本地这一手要发给对面");
    }

    @Test
    void remoteMoveDoesNotEchoBackToTheSender() {
        TicTacToePanel panel = new TicTacToePanel(() -> { }, null);
        FakeLink link = new FakeLink(false, false);
        panel.setRemoteLink(link);

        assertTrue(panel.applyRemoteMove(4));
        assertEquals(TicTacToeGame.Mark.X, panel.game().cell(4));
        assertTrue(link.sent.isEmpty(), "收到对方的手不能再发回去，否则会来回弹");
    }

    @Test
    void remoteGuestCannotUndoOrStartANewGame() {
        TicTacToePanel panel = new TicTacToePanel(() -> { }, null);
        FakeLink link = new FakeLink(false, true);
        panel.setRemoteLink(link);

        panel.place(4);
        assertFalse(panel.undo(), "联机里单边悔棋会让两端分叉");
        assertEquals(1, panel.game().moves());

        panel.newGame();
        assertEquals(1, panel.game().moves(), "客人不能自己清盘");
        assertEquals(0, link.resets);
    }

    @Test
    void remoteHostResetIsBroadcastAndClearsBothSides() {
        TicTacToePanel panel = new TicTacToePanel(() -> { }, null);
        FakeLink link = new FakeLink(true, true);
        panel.setRemoteLink(link);

        panel.place(4);
        panel.newGame();
        assertEquals(0, panel.game().moves(), "房主开新局自己先清盘");
        assertEquals(1, link.resets, "并广播给对面");

        panel.place(0);
        panel.applyRemoteReset();
        assertEquals(0, panel.game().moves(), "收到重置也要清盘");
    }

    @Test
    void winTextsMatchTheMode() {
        // 键名和语义必须一致：人机模式说「你 / AI」，双人同屏说 X / O。
        // 之前这两组文案的值被写反，双人模式下 O 赢会显示「AI 赢了」。
        assertTrue(I18n.t("ttt.youWon").contains("你"), "人机模式人赢：你赢了");
        assertTrue(I18n.t("ttt.aiWon").contains("AI"), "人机模式 AI 赢：AI 赢了");
        assertTrue(I18n.t("ttt.xWon").contains("X"), "双人模式 X 赢：X 方获胜");
        assertTrue(I18n.t("ttt.oWon").contains("O"), "双人模式 O 赢：O 方获胜");
        assertFalse(I18n.t("ttt.xWon").contains("你"), "双人模式的 X 获胜不该说「你赢了」");
        assertFalse(I18n.t("ttt.oWon").contains("AI"), "双人模式的 O 获胜不该说「AI 赢了」");
    }

    @Test
    void hotSeatScoreDoesNotMentionAI() {
        assertFalse(I18n.t("ttt.scoreHotSeat", 0, 1, 0).contains("AI"),
                "双人同屏的比分不该出现 AI");
        assertTrue(I18n.t("ttt.score", 0, 1, 0).contains("AI"), "人机模式的比分要有 AI");
    }

    private static void trigger(TicTacToePanel panel, KeyStroke stroke) {
        Object key = panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(stroke);
        assertNotNull(key, "应绑定 " + stroke);
        Object action = panel.getActionMap().get(key);
        assertNotNull(action);
        ((AbstractAction) action).actionPerformed(new ActionEvent(panel, 0, ""));
    }

    private static Point cellCentre(TicTacToePanel panel, int row, int col) {
        TicTacToePanel.BoardSurface surface = panel.surface();
        // 用反射读取几何，避免为测试暴露布局细节
        try {
            java.lang.reflect.Field cellField = TicTacToePanel.BoardSurface.class.getDeclaredField("cell");
            java.lang.reflect.Field xField = TicTacToePanel.BoardSurface.class.getDeclaredField("originX");
            java.lang.reflect.Field yField = TicTacToePanel.BoardSurface.class.getDeclaredField("originY");
            cellField.setAccessible(true); xField.setAccessible(true); yField.setAccessible(true);
            java.lang.reflect.Method measure = TicTacToePanel.BoardSurface.class.getDeclaredMethod("measure");
            measure.setAccessible(true); measure.invoke(surface);
            int cell = (int) cellField.get(surface);
            int ox = (int) xField.get(surface);
            int oy = (int) yField.get(surface);
            return new Point(ox + col * cell + cell / 2, oy + row * cell + cell / 2);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static void layoutAll(Component c) {
        if (!(c instanceof Container container)) {
            return;
        }
        container.doLayout();
        for (Component child : container.getComponents()) {
            layoutAll(child);
        }
    }
}
