package com.example.gosim.net;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class NetMessageTest {

    @Test
    void roundTripsTypeAndArgs() {
        NetMessage original = NetMessage.of("MOVE", "0", "board|3|3");
        NetMessage parsed = NetMessage.decode(original.encode());

        assertEquals("MOVE", parsed.type());
        assertEquals(List.of("0", "board|3|3"), parsed.args());
    }

    @Test
    void sanitizesTabsAndNewlinesSoOneMessageStaysOneLine() {
        NetMessage message = NetMessage.of("KEY", "a\tb\nc");
        String encoded = message.encode();

        assertEquals(-1, encoded.indexOf('\n'));
        assertEquals(1, encoded.chars().filter(c -> c == '\t').count());
        assertEquals("a b c", NetMessage.decode(encoded).arg(0));
    }

    @Test
    void keepsEmptyArgs() {
        NetMessage parsed = NetMessage.decode("WELCOME\t1\tABC123\t\t2\t");
        assertEquals("1", parsed.arg(0));
        assertEquals("ABC123", parsed.arg(1));
        assertEquals("", parsed.arg(2));
    }

    @Test
    void rejectsMalformedLines() {
        assertNull(NetMessage.decode(null));
        assertNull(NetMessage.decode("   "));
        assertNull(NetMessage.decode("\t\t"));
    }

    @Test
    void intArgFallsBackForJunk() {
        NetMessage parsed = NetMessage.of("MOVE", "abc");
        assertEquals(-1, parsed.intArg(0, -1));
        assertEquals(7, parsed.intArg(5, 7));
    }
}
