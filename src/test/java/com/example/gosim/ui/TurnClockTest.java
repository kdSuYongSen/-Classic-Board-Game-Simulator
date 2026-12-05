package com.example.gosim.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TurnClockTest {

    @Test
    void countsDownAndTicksOnlyInTheLastFiveSeconds() {
        TurnClock clock = new TurnClock(30);
        clock.start();

        for (int i = 0; i < 24; i++) {
            assertEquals(TurnClock.Event.NONE, clock.tick(), "second " + (i + 1));
        }
        assertEquals(6, clock.remaining());

        int ticks = 0;
        for (int i = 0; i < 5; i++) {
            if (clock.tick() == TurnClock.Event.TICK) {
                ticks++;
            }
        }
        assertEquals(5, ticks, "five ticks for 5..1");
        assertEquals(1, clock.remaining());

        assertEquals(TurnClock.Event.TIMEOUT, clock.tick());
        assertTrue(clock.expired());
        assertFalse(clock.running());
        assertEquals(0, clock.remaining());
    }

    @Test
    void noEventsAfterTimeoutUntilRestart() {
        TurnClock clock = new TurnClock(3);
        clock.start();
        // 限定 3 秒时全部落在最后 5 秒内，前两秒也应当滴答
        assertEquals(TurnClock.Event.TICK, clock.tick());
        assertEquals(TurnClock.Event.TICK, clock.tick());
        assertEquals(TurnClock.Event.TIMEOUT, clock.tick());

        for (int i = 0; i < 3; i++) {
            assertEquals(TurnClock.Event.NONE, clock.tick());
        }

        clock.start();
        assertEquals(3, clock.remaining());
        assertTrue(clock.running());
        assertEquals(TurnClock.Event.TICK, clock.tick());
    }

    @Test
    void stoppedClockDoesNotCount() {
        TurnClock clock = new TurnClock(10);
        clock.start();
        clock.stop();
        assertEquals(TurnClock.Event.NONE, clock.tick());
        assertEquals(10, clock.remaining());

        clock.start();
        clock.tick();
        assertEquals(9, clock.remaining());
    }

    @Test
    void resetRestoresTheLimit() {
        TurnClock clock = new TurnClock(30);
        clock.start();
        for (int i = 0; i < 10; i++) {
            clock.tick();
        }
        clock.reset();
        assertEquals(30, clock.remaining());
        assertFalse(clock.running());
        assertEquals(30, clock.limit());
    }
}
