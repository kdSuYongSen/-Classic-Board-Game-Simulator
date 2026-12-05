package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.net.ChatText;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 聊天框：发送、清洗、长度限制、断线禁用。 */
class ChatPanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static ChatPanel panel(List<String> sent) {
        ChatPanel panel = new ChatPanel(sent::add);
        panel.setSize(340, 190);
        panel.doLayout();
        return panel;
    }

    @Test
    void sendsTrimmedTextAndClearsTheInput() {
        List<String> sent = new ArrayList<>();
        ChatPanel panel = panel(sent);
        panel.sendForTest("  你好  ");
        assertEquals(List.of("你好"), sent);
        assertEquals("", panel.inputText(), "发完应清空输入框");
    }

    @Test
    void blankMessageIsIgnored() {
        List<String> sent = new ArrayList<>();
        ChatPanel panel = panel(sent);
        panel.sendForTest("   ");
        panel.sendForTest("");
        assertTrue(sent.isEmpty());
    }

    @Test
    void longInputIsClippedBeforeSending() {
        List<String> sent = new ArrayList<>();
        ChatPanel panel = panel(sent);
        panel.sendForTest("字".repeat(ChatText.MAX_LENGTH + 80));
        assertEquals(1, sent.size());
        assertEquals(ChatText.MAX_LENGTH, sent.get(0).length());
    }

    @Test
    void appendedMessagesShowTheSenderName() {
        ChatPanel panel = panel(new ArrayList<>());
        panel.append("房主", "hello\nworld", false);
        assertTrue(panel.logText().contains("房主：hello world"), panel.logText());
    }

    @Test
    void disabledInputDoesNotSendAnything() {
        List<String> sent = new ArrayList<>();
        ChatPanel panel = panel(sent);
        panel.setInputEnabled(false);
        panel.sendForTest("are you there?");
        assertTrue(sent.isEmpty(), "断线后不该还能发出去");
    }

    @Test
    void clearRestoresTheWelcomeLine() {
        ChatPanel panel = panel(new ArrayList<>());
        panel.append("对手", "hi", false);
        panel.clear();
        assertFalse(panel.logText().contains("hi"), "清屏后不该留下旧消息");
        assertTrue(panel.logText().contains(I18n.t("room.chatWelcome")));
        assertTrue(panel.inputEnabled(), "换房间后输入应重新可用");
    }
}
