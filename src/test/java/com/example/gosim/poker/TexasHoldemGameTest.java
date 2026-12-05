package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class TexasHoldemGameTest {

    /** 这些用例断言中文文案，先把语言固定为简中，避免受用户偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void dealsTwoHoleCardsAndAnte() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        assertEquals(3, g.seats().size());
        for (TexasHoldemGame.Seat s : g.seats()) assertEquals(2, s.hole().size());
        assertEquals(15, g.pot());
        assertEquals(TexasHoldemGame.Street.PRE_FLOP, g.street());
        assertTrue(g.community().isEmpty());
    }

    @Test
    void streetsAddCommunityCards() {
        TexasHoldemGame g = new TexasHoldemGame(2);
        g.nextStreet(); // flop
        assertEquals(TexasHoldemGame.Street.FLOP, g.street());
        assertEquals(3, g.community().size());
        g.nextStreet(); // turn
        assertEquals(4, g.community().size());
        g.nextStreet(); // river
        assertEquals(5, g.community().size());
        String r = g.nextStreet(); // showdown
        assertEquals(TexasHoldemGame.Street.SHOWDOWN, g.street());
        assertNotNull(g.result());
        assertTrue(g.winner() >= 0);
    }

    @Test
    void foldWinsPot() {
        TexasHoldemGame g = new TexasHoldemGame(2);
        int folder = g.turn();               // 两人桌翻牌前由小盲（dealer）先行动
        int winner = (folder + 1) % 2;
        int before = g.seat(winner).chips();
        g.act(folder, TexasHoldemGame.Action.FOLD, 0);
        assertEquals(TexasHoldemGame.Street.SHOWDOWN, g.street());
        assertEquals(winner, g.winner());
        assertTrue(g.seat(winner).chips() > before, "赢家得底池");
    }

    @Test
    void evaluate7WithCommunityCards() {
        TexasHoldemGame g = new TexasHoldemGame(2);
        g.nextStreet(); g.nextStreet(); g.nextStreet(); // 5 公共牌
        List<Card> seven = new ArrayList<>(g.seat(0).hole());
        seven.addAll(g.community());
        assertEquals(7, seven.size());
        assertNotNull(HandEvaluator.evaluate7(seven));
    }


    @Test
    void blindsArePosted() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        int posted = 0;
        for (TexasHoldemGame.Seat s : g.seats()) {
            if (s.chips() < 1000) posted++;
        }
        assertEquals(2, posted, "大小盲两家已下注");
        assertEquals(TexasHoldemGame.SMALL_BLIND + TexasHoldemGame.BIG_BLIND, g.pot());
        assertNotNull(g.lastAction());
    }

    @Test
    void bettingActionsWork() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        // 找到玩家座位能否行动
        while (g.street() == TexasHoldemGame.Street.PRE_FLOP && !g.isPlayerTurn()
                && g.street() != TexasHoldemGame.Street.SHOWDOWN) {
            g.aiAct(g.turn());
        }
        if (g.isPlayerTurn()) {
            int potBefore = g.pot();
            String r = g.act(0, TexasHoldemGame.Action.CALL, 0);
            assertFalse(r.contains("不能"));
            assertTrue(g.pot() >= potBefore);
        }
    }

    @Test
    void allInIsSupported() {
        TexasHoldemGame g = new TexasHoldemGame(2);
        while (!g.isPlayerTurn() && g.street() != TexasHoldemGame.Street.SHOWDOWN) {
            g.aiAct(g.turn());
        }
        if (g.isPlayerTurn()) {
            String r = g.act(0, TexasHoldemGame.Action.ALL_IN, 0);
            assertTrue(r.contains("全下"));
            assertTrue(g.seat(0).allIn());
            assertEquals(0, g.seat(0).chips());
        }
    }

    @Test
    void rejectsInvalidPlayerCount() {
        assertThrows(IllegalArgumentException.class, () -> new TexasHoldemGame(1));
        assertThrows(IllegalArgumentException.class, () -> new TexasHoldemGame(7));
    }
}
