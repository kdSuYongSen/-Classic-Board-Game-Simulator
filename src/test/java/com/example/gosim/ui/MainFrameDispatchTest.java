package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameCatalog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * 开局分发集成检查：专用玩法必须真正切到对局界面。
 * <p>只核对数据表的测试抓不到「分支写在 showGameView() 之前」这种接线错误——
 * 那会让标题变了、菜单却还停在大厅。</p>
 */
class MainFrameDispatchTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void ticTacToeEntersGameView() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicReference<String> title = new AtomicReference<>();
        AtomicReference<Boolean> hasMenu = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            frame.startWithCatalog(GameCatalog.TIC_TAC_TOE);
            title.set(frame.getTitle());
            hasMenu.set(frame.getJMenuBar() != null);
            frame.dispose();
        });
        assertTrue(title.get().contains("井字棋"), "标题应切到井字棋，实际 " + title.get());
        assertTrue(hasMenu.get(), "必须切到对局界面（大厅没有菜单栏）");
    }

    @Test
    void guestRoomKeyEntersGameView() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        // 客人按房间里的玩法标识开局：不能只把棋盘建好、界面却还停在大厅
        for (String key : new String[]{"ttt", "checkers|CHINESE", "checkers|INTERNATIONAL"}) {
            AtomicReference<Boolean> hasMenu = new AtomicReference<>();
            AtomicReference<String> title = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                MainFrame frame = new MainFrame();
                try {
                    java.lang.reflect.Method start = MainFrame.class
                            .getDeclaredMethod("startGameFromKey", String.class);
                    start.setAccessible(true);
                    start.invoke(frame, key);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                hasMenu.set(frame.getJMenuBar() != null);
                title.set(frame.getTitle());
                frame.dispose();
            });
            assertTrue(hasMenu.get(), key + " 进房后必须切到对局界面");
            assertTrue(title.get().contains("—"), key + " 标题应变成对局标题，实际 " + title.get());
        }
    }

    @Test
    void solitaireStillEntersGameView() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicReference<Boolean> hasMenu = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            frame.startWithCatalog(GameCatalog.SOLITAIRE);
            hasMenu.set(frame.getJMenuBar() != null);
            frame.dispose();
        });
        assertNotNull(hasMenu.get());
        assertTrue(hasMenu.get(), "接龙也应切到对局界面");
    }

    @Test
    void mahjongEntersGameView() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        AtomicReference<String> title = new AtomicReference<>();
        AtomicReference<Boolean> hasMenu = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            frame.startWithCatalog(GameCatalog.MAHJONG);
            title.set(frame.getTitle());
            hasMenu.set(frame.getJMenuBar() != null);
            frame.dispose();
        });
        assertTrue(title.get().contains("麻将"), "标题应切到麻将，实际 " + title.get());
        assertTrue(hasMenu.get(), "麻将也应切到对局界面");
    }
}
