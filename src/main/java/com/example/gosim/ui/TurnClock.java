package com.example.gosim.ui;

/**
 * 回合读秒状态机：界面每秒调用一次 {@link #tick()}。
 * <p>不涉及规则：超时只返回事件，由界面决定提示方式（当前是显示「超时」，不代玩家走子）。</p>
 */
final class TurnClock {

    enum Event {
        NONE, TICK, TIMEOUT
    }

    private final int limit;
    private int remaining;
    private boolean running;

    TurnClock(int seconds) {
        this.limit = Math.max(1, seconds);
        this.remaining = limit;
    }

    void start() {
        if (remaining <= 0) {
            remaining = limit;
        }
        running = true;
    }

    void stop() {
        running = false;
    }

    void reset() {
        remaining = limit;
        running = false;
    }

    /** 走一秒：最后 5 秒返回 TICK，归零返回 TIMEOUT。 */
    Event tick() {
        if (!running) {
            return Event.NONE;
        }
        remaining--;
        if (remaining <= 0) {
            remaining = 0;
            running = false;
            return Event.TIMEOUT;
        }
        return remaining <= 5 ? Event.TICK : Event.NONE;
    }

    int remaining() {
        return remaining;
    }

    int limit() {
        return limit;
    }

    boolean running() {
        return running;
    }

    boolean expired() {
        return remaining <= 0;
    }
}
