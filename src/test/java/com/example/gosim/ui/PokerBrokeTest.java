package com.example.gosim.ui;

import com.example.gosim.poker.PokerVariant;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/** 验证扑克「筹码输光才弹回」的判定：单局结束但筹码够时不算输光。 */
class PokerBrokeTest {

    private void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void blackjackBrokeOnlyWhenBankrollLow() throws Exception {
        PokerPanel p = new PokerPanel(PokerVariant.BLACKJACK, () -> {});
        Field bf = PokerPanel.class.getDeclaredField("blackjack");
        bf.setAccessible(true);
        com.example.gosim.poker.BlackjackGame g =
                (com.example.gosim.poker.BlackjackGame) bf.get(p);
        g.placeBet(10);
        g.stand(); // 本局结束
        assertTrue(p.isFinished(), "本局应结束");
        setField(g, "bankroll", 500); // 筹码充足
        assertFalse(p.isBroke(), "筹码充足不应弹回");
        setField(g, "bankroll", 3);   // 低于最小注 5
        assertTrue(p.isBroke(), "筹码输光应弹回");
    }

    @Test
    void zhaJinHuaBrokeOnlyWhenChipsLow() throws Exception {
        PokerPanel p = new PokerPanel(PokerVariant.ZHAJINHUA, () -> {});
        Field zf = PokerPanel.class.getDeclaredField("zjh");
        zf.setAccessible(true);
        com.example.gosim.poker.ZhaJinHuaGame g =
                (com.example.gosim.poker.ZhaJinHuaGame) zf.get(p);
        g.showdown(); // 本局结束
        assertTrue(p.isFinished());
        // 座位0筹码充足
        var s0 = g.seat(0);
        var rich = new com.example.gosim.poker.ZhaJinHuaGame.Seat(
                s0.name(), s0.cards(), 500, s0.folded(), s0.looked());
        setSeat(g, 0, rich);
        assertFalse(p.isBroke());
        var poor = new com.example.gosim.poker.ZhaJinHuaGame.Seat(
                s0.name(), s0.cards(), 2, s0.folded(), s0.looked());
        setSeat(g, 0, poor);
        assertTrue(p.isBroke());
    }

    @Test
    void notBrokeWhenRoundOngoing() throws Exception {
        PokerPanel p = new PokerPanel(PokerVariant.BLACKJACK, () -> {});
        Field bf = PokerPanel.class.getDeclaredField("blackjack");
        bf.setAccessible(true);
        com.example.gosim.poker.BlackjackGame g =
                (com.example.gosim.poker.BlackjackGame) bf.get(p);
        // 起手 Blackjack 会直接结束本局，重试直到进入玩家回合
        int guard = 0;
        do {
            if (g.isFinished()) g.newRound();
            g.placeBet(10);
        } while (g.isFinished() && guard++ < 30);
        assertFalse(g.isFinished(), "应进入进行中的牌局");
        setField(g, "bankroll", 1); // 筹码极低但本局进行中
        assertFalse(p.isBroke(), "本局未结束不应弹回");
    }

    @SuppressWarnings("unchecked")
    private void setSeat(com.example.gosim.poker.ZhaJinHuaGame g, int idx,
                         com.example.gosim.poker.ZhaJinHuaGame.Seat seat) throws Exception {
        Field f = com.example.gosim.poker.ZhaJinHuaGame.class.getDeclaredField("seats");
        f.setAccessible(true);
        ((java.util.List<com.example.gosim.poker.ZhaJinHuaGame.Seat>) f.get(g)).set(idx, seat);
    }
}
