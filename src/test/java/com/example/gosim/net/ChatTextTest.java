package com.example.gosim.net;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 聊天文本清洗：协议分隔符、控制字符、长度上限。 */
class ChatTextTest {

    @Test
    void tabsAndNewlinesBecomeSpaces() {
        assertEquals("a b c", ChatText.sanitize("a\tb\nc"));
        assertEquals("hi there", ChatText.sanitize("hi\r\nthere"));
    }

    @Test
    void controlCharactersAreDropped() {
        assertEquals("ab", ChatText.sanitize("a\u0000\u0007b"));
    }

    @Test
    void longTextIsTruncatedToTheLimit() {
        String longText = "字".repeat(ChatText.MAX_LENGTH + 50);
        assertEquals(ChatText.MAX_LENGTH, ChatText.sanitize(longText).length());
    }

    @Test
    void blankTextIsNotSendable() {
        assertFalse(ChatText.isSendable(null));
        assertFalse(ChatText.isSendable("   "));
        assertFalse(ChatText.isSendable("\n\t"));
        assertTrue(ChatText.isSendable("hi"));
    }

    @Test
    void trimmingHappensAfterSanitising() {
        assertEquals("hi", ChatText.sanitize("  hi  "));
        assertEquals("a b", ChatText.sanitize(" a\nb "));
    }
}
