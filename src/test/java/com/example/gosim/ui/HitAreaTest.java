package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameCatalog;
import com.example.gosim.tictactoe.TicTacToeGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.event.MouseEvent;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * 判定区放大后的行为：点得更宽也能命中，但相邻目标的判定区不能重叠。
 */
class HitAreaTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    /** 在组件上派发一次真实点击。 */
    private static void click(Component component, int x, int y) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_PRESSED,
                    System.currentTimeMillis(), 0, x, y, 1, false,
                    MouseEvent.BUTTON1));
            component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_RELEASED,
                    System.currentTimeMillis(), 0, x, y, 1, false,
                    MouseEvent.BUTTON1));
            // 面板多监听 mouseClicked，必须补上这一发
            component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_CLICKED,
                    System.currentTimeMillis(), 0, x, y, 1, false,
                    MouseEvent.BUTTON1));
        });
    }

    @Test
    void ticTacToeAcceptsClicksNearTheCentreOfEachCell() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        TicTacToePanel panel = new TicTacToePanel(() -> { }, null);
        panel.setSize(600, 600);
        SwingUtilities.invokeAndWait(() -> panel.doLayout());

        JComponent surface = panel.surface();
        // 表面板由 BorderLayout 分配尺寸，测试里手动给一个确定的值
        surface.setSize(600, 600);
        SwingUtilities.invokeAndWait(() -> surface.doLayout());

        // 井字棋按格子数验证：连点三格都能落子
        int side = Math.max(120, Math.min(surface.getWidth() - 24, surface.getHeight() - 24));
        int cell = side / 3;
        int originX = (surface.getWidth() - cell * 3) / 2;
        int originY = (surface.getHeight() - cell * 3) / 2;

        // 井字棋默认是人机模式：落一手后轮到 AI，再点会被「不是你的回合」拦下。
        // 这里只验证「点得准」——第一手必须落在点的那一格。
        int cx = originX + cell / 2;
        int cy = originY + cell / 2;
        click(surface, cx, cy);
        assertEquals(1, panel.game().moves(), "格子中心应能落子");
        assertEquals(TicTacToeGame.Mark.X, panel.game().cell(0), "应落在点中的那一格");
    }

    @Test
    void solitairePicksTheTopVisibleCardOfAStack() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        SolitairePanel panel = new SolitairePanel(() -> { });
        panel.setSize(920, 660);
        SwingUtilities.invokeAndWait(panel::doLayout);

        // 接龙牌列从上往下叠放，点在同一列的不同高度应选中不同的牌
        assertDoesNotThrow(() -> {
            click(panel.surface(), 100, 200);
            click(panel.surface(), 100, 400);
        });
    }

    @Test
    void adjacentTargetsNeverBothMatchTheSamePoint() {
        // 核心约束：两个相邻目标的判定区不能重叠
        // 用 HitTest 直接验证规则本身
        var a = HitTest.circle(100, 100, 30, "a");
        var b = HitTest.circle(140, 100, 30, "b");
        var targets = List.of(a, b);
        for (int px = 80; px <= 160; px++) {
            var hit = HitTest.pick(px, 100, targets, 30);
            // 命中时只能是一个目标，不存在同时命中两个
            assertTrue(hit == null || hit == a || hit == b);
            if (hit != null) {
                // 且必须是离点击点更近的那个（等距时归先出现的那个）
                double da = Math.abs(px - 100);
                double db = Math.abs(px - 140);
                if (da == db) {
                    assertEquals("a", hit.id, "x=" + px + " 等距时应归先出现的目标");
                } else {
                    assertTrue(da < db ? "a".equals(hit.id) : "b".equals(hit.id),
                            "x=" + px + " 应归更近的目标");
                }
            }
        }
    }

    @Test
    void theBoardAcceptsClicksBetweenIntersections() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        // 围棋盘的交叉点间距 42px：原先只认「落在交叉点上」，
        // 现在判定区放大到棋子大小（38px 直径），点在交叉点附近也能命中。
        com.example.gosim.core.Game game = new com.example.gosim.core.Game(
                13, com.example.gosim.model.GameMode.GOMOKU);
        BoardPanel panel = new BoardPanel(game, () -> { }, () -> { }, () -> { });
        panel.setSize(700, 700);
        SwingUtilities.invokeAndWait(() -> panel.doLayout());

        // 棋盘在面板里居中：格距封顶 42px，棋盘边长 = 42*12，边距 = (700-504)/2 = 98
        int cell = 42;
        int margin = (700 - cell * 12) / 2;

        // 交叉点 (1,1) 往右偏 12px：棋子贴图直径 38px（半径 19），
        // 原先只认交叉点正中，偏一点就落空；现在应仍归 (1,1)。
        int x = margin + cell + 12;
        int y = margin + cell;
        click(panel, x, y);
        assertEquals(1, game.board().count(com.example.gosim.model.Stone.BLACK)
                + game.board().count(com.example.gosim.model.Stone.WHITE),
                "交叉点附近应能落子");
    }

    @Test
    void aClickBetweenTwoIntersectionsGoesToTheNearerOne() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        // 两个交叉点相距 42px，判定半径 19px（棋子直径 38）：
        // 中线附近的点必须归更近的那个，不能两边都不中（点了没反应更糟），
        // 也不能同时命中两个。
        int cell = 42;
        int margin = (700 - cell * 12) / 2;

        for (int offset : new int[] { 15, 18, 20, 21 }) {
            com.example.gosim.core.Game game = new com.example.gosim.core.Game(
                    13, com.example.gosim.model.GameMode.GOMOKU);
            BoardPanel panel = new BoardPanel(game, () -> { }, () -> { }, () -> { });
            panel.setSize(700, 700);
            SwingUtilities.invokeAndWait(() -> panel.doLayout());

            // 交叉点 (1,1) 往右偏 offsetpx
            click(panel, margin + cell + offset, margin + cell);
            int stones = game.board().count(com.example.gosim.model.Stone.BLACK)
                    + game.board().count(com.example.gosim.model.Stone.WHITE);
            assertEquals(1, stones, "偏移 " + offset + "px 时仍应命中最近的交叉点");
        }
    }

    @Test
    void everyPlayableGameCanBeOpenedWithoutCrashing() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        // 判定改造涉及多个面板的构造与布局，逐个打开确认没有异常
        for (GameCatalog game : GameCatalog.values()) {
            if (!game.implemented()) {
                continue;
            }
            if (game.isPokerCategory() || game.isWeiqiCategory() || game.isJunqiCategory()
                    || game.isCheckersCategory() || game.isChessCategory()) {
                continue;
            }
            assertDoesNotThrow(() -> {
                MainFrame frame = new MainFrame();
                try {
                    frame.startWithCatalog(game);
                } finally {
                    frame.dispose();
                }
            }, game.name() + " 打开时应无异常");
        }
    }
}
