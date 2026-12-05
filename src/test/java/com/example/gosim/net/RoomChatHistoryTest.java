package com.example.gosim.net;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 服务端聊天缓存：只保留最近一段，避免房间开久了无限增长。 */
class RoomChatHistoryTest {

    @Test
    void keepsOnlyTheLatestMessages() {
        RoomServer server = new RoomServer("ttt", 2, "", "Host", List.of());
        for (int i = 0; i < 60; i++) {
            server.recordChat("消息 " + i);
        }
        List<ChatEntry> history = server.chatHistory();
        assertEquals(RoomServer.CHAT_HISTORY_LIMIT, history.size());
        assertEquals("消息 10", history.get(0).text(), "最老的 10 条应被裁掉");
        assertEquals("消息 59", history.get(history.size() - 1).text());
    }

    @Test
    void blankMessagesAreNotCached() {
        RoomServer server = new RoomServer("ttt", 2, "", "Host", List.of());
        server.recordChat("   ");
        server.recordChat("hi");
        assertEquals(1, server.chatHistory().size());
        assertEquals("hi", server.chatHistory().get(0).text());
        assertEquals("Host", server.chatHistory().get(0).name());
        assertTrue(server.chatHistory().get(0).seat() == 0, "房主是 0 号座位");
    }
}
