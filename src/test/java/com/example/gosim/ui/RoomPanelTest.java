package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomPanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void showsCodePasswordAndRoleForHost() {
        RoomPanel panel = new RoomPanel(() -> { }, () -> { }, () -> { });
        panel.setRoom("ABC123", "1234", true, 0);

        List<String> texts = texts(panel);
        assertTrue(texts.contains("ABC123"), "room code should be shown: " + texts);
        assertTrue(texts.contains("1234"), "password should be shown: " + texts);
        assertTrue(texts.contains("房主"), "host role should be shown: " + texts);
        assertTrue(texts.stream().anyMatch(v -> v.contains("座位 1")), "seat should be shown: " + texts);
    }

    @Test
    void guestSeesGuestRoleAndOwnSeat() {
        RoomPanel panel = new RoomPanel(() -> { }, () -> { }, () -> { });
        panel.setRoom("XYZ789", "abcd", false, 1);

        List<String> texts = texts(panel);
        assertTrue(texts.contains("客人"), "guest role should be shown: " + texts);
        assertTrue(texts.stream().anyMatch(v -> v.contains("座位 2")), "seat should be shown: " + texts);
    }

    @Test
    void emptyPasswordReadsAsNoPassword() {
        RoomPanel panel = new RoomPanel(() -> { }, () -> { }, () -> { });
        panel.setRoom("ABC123", "", true, 0);
        assertTrue(texts(panel).contains("无密码"));

        panel.setPassword("9999");
        assertTrue(texts(panel).contains("9999"));
    }

    @Test
    void peerCountSwitchesBetweenWaitingAndConnected() {
        RoomPanel panel = new RoomPanel(() -> { }, () -> { }, () -> { });
        panel.setRoom("ABC123", "1", true, 0);

        panel.setPeers(1, 2);
        assertTrue(texts(panel).stream().anyMatch(s -> s.contains("等待加入")),
                "one player should read as waiting: " + texts(panel));

        panel.setPeers(2, 2);
        assertTrue(texts(panel).stream().anyMatch(s -> s.contains("已连接")),
                "two players should read as connected: " + texts(panel));
    }

    private static List<String> texts(Container root) {
        List<String> out = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel label && label.getText() != null) {
                out.add(label.getText().replace("<html><body style='width:290px'>", "")
                        .replace("</body></html>", ""));
            }
            if (c instanceof Container container) {
                out.addAll(texts(container));
            }
        }
        return out;
    }
}
