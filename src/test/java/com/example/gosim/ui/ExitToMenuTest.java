package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameCatalog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * 退出路径：窗口 X / 菜单退出在任意对局里都必须先回主菜单，而不是把程序连同对局一起关掉。
 * <p>这里直接派发 {@code WINDOW_CLOSING}，走的是真实的窗口关闭监听，而不是反射调用私有方法。</p>
 */
class ExitToMenuTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    /** 主窗口里所有「真正能开局」的玩法（排除分类入口）。 */
    private static List<GameCatalog> playable() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (!game.implemented()) {
                continue;
            }
            if (game.isPokerCategory() || game.isWeiqiCategory() || game.isJunqiCategory()
                    || game.isCheckersCategory() || game.isChessCategory()) {
                continue;
            }
            out.add(game);
        }
        return out;
    }

    @Test
    void closingTheWindowInAnyGameReturnsToTheMainMenu() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        List<String> stuck = new ArrayList<>();

        for (GameCatalog game : playable()) {
            AtomicReference<String> problem = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                MainFrame frame = new MainFrame();
                try {
                    frame.startWithCatalog(game);
                    if (frame.getJMenuBar() == null) {
                        problem.set("没有进入对局界面");
                        return;
                    }
                    frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
                    if (frame.getJMenuBar() != null) {
                        problem.set("关窗后仍停在对局界面");
                    } else if (!I18n.t("lobby.title").equals(frame.getTitle())) {
                        problem.set("标题没切回大厅：" + frame.getTitle());
                    } else if (!frame.isDisplayable()) {
                        problem.set("关窗把窗口销毁了，而不是回大厅");
                    }
                } catch (RuntimeException e) {
                    problem.set("抛异常：" + e);
                } finally {
                    frame.dispose();
                }
            });
            if (problem.get() != null) {
                stuck.add(game.name() + " → " + problem.get());
            }
        }
        assertTrue(stuck.isEmpty(), "以下玩法关窗后没回到主菜单：" + stuck);
    }

    @Test
    void closingTheWindowInARoomLeavesTheRoomFirst() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicBoolean roomClosed = new AtomicBoolean();
        AtomicBoolean backToLobby = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            try {
                java.lang.reflect.Method host = MainFrame.class
                        .getDeclaredMethod("hostRoom", GameCatalog.class, String.class);
                host.setAccessible(true);
                host.invoke(frame, GameCatalog.TIC_TAC_TOE, "");
                frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
                Field roomField = MainFrame.class.getDeclaredField("room");
                roomField.setAccessible(true);
                roomClosed.set(roomField.get(frame) == null);
                backToLobby.set(frame.getJMenuBar() == null);
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                frame.dispose();
            }
        });
        assertTrue(backToLobby.get(), "关窗后应回到大厅");
        assertTrue(roomClosed.get(), "关窗时应先把房间关掉，不能留下幽灵房间");
    }

    @Test
    void closingTheWindowInTheLobbyQuitsTheApp() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicInteger quits = new AtomicInteger();
        AtomicBoolean stillThere = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            try {
                Field quitField = MainFrame.class.getDeclaredField("quitAction");
                quitField.setAccessible(true);
                quitField.set(frame, (Runnable) quits::incrementAndGet);
                frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
                stillThere.set(frame.isDisplayable());
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                frame.dispose();
            }
        });
        assertEquals(1, quits.get(), "大厅里点 X 才真正退出，且只触发一次");
        assertTrue(stillThere.get(), "退出动作由 exitApp 负责，测试里只替换成计数");
    }

    @Test
    void menuExitUsesTheSamePath() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicInteger quits = new AtomicInteger();
        AtomicBoolean inGameAfter = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            try {
                Field quitField = MainFrame.class.getDeclaredField("quitAction");
                quitField.setAccessible(true);
                quitField.set(frame, (Runnable) quits::incrementAndGet);
                frame.startWithCatalog(GameCatalog.SOLITAIRE);
                frame.requestExit();
                inGameAfter.set(frame.getJMenuBar() != null);
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                frame.dispose();
            }
        });
        assertEquals(0, quits.get(), "对局中选退出应先回主菜单，不该直接关程序");
        assertFalse(inGameAfter.get());
    }

    @Test
    void leavingAGameClearsEveryModeFlag() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        List<String> leftovers = new ArrayList<>();
        List<String> flags = List.of("pokerMode", "junqiMode", "checkersMode", "flightMode",
                "solitaireMode", "tictactoeMode");
        for (GameCatalog game : playable()) {
            AtomicReference<String> problem = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                MainFrame frame = new MainFrame();
                try {
                    frame.startWithCatalog(game);
                    frame.requestExit();
                    for (String flag : flags) {
                        Field field = MainFrame.class.getDeclaredField(flag);
                        field.setAccessible(true);
                        if (field.getBoolean(frame)) {
                            problem.set(flag + " 仍为 true");
                            break;
                        }
                    }
                    Field chess = MainFrame.class.getDeclaredField("chessGame");
                    chess.setAccessible(true);
                    if (problem.get() == null && chess.get(frame) != null) {
                        problem.set("chessGame 未清空");
                    }
                } catch (Exception e) {
                    problem.set("抛异常：" + e);
                } finally {
                    frame.dispose();
                }
            });
            if (problem.get() != null) {
                leftovers.add(game.name() + " → " + problem.get());
            }
        }
        assertTrue(leftovers.isEmpty(), "退出后残留状态：" + leftovers);
    }
}
