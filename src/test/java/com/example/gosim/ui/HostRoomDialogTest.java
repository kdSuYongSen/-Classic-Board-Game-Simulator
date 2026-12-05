package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameCatalog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** 建房对话框：玩家数可选范围跟着玩法容量走，所有玩法都注明 6 个观战位。 */
class HostRoomDialogTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void playerChoicesFollowTheGameCapacity() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "需要图形环境");
        SwingUtilities.invokeAndWait(() -> {
            JoinGameDialog dialog = new JoinGameDialog(new JFrame());
            try {
                dialog.showScreen("host");
                JComboBox<GameCatalog> games = field(dialog, "gameBox");
                JComboBox<Integer> players = field(dialog, "playersBox");

                games.setSelectedItem(GameCatalog.MAHJONG);
                assertEquals(11, players.getItemCount(), "麻将可选 2~12 人");
                assertEquals(2, players.getItemAt(0));
                assertEquals(12, players.getItemAt(10));
                assertTrue(players.isEnabled(), "麻将可以调人数");

                games.setSelectedItem(GameCatalog.GOMOKU);
                assertEquals(1, players.getItemCount(), "两人对局只有 2 一个选项");
                assertEquals(2, players.getItemAt(0));
                assertFalse(players.isEnabled(), "上桌人数由玩法容量决定，不能硬调");
            } finally {
                dialog.dispose();
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
