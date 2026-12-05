package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 扑克规则引擎的健壮性回归：轮次校验、全下后的行动权、非法牌索引。
 *
 * <p>这些漏洞单机界面点不出来（按钮只在轮到自己时显示），但联机权威层会直接把
 * 客人发来的动作字符串转给引擎，一条伪造的动作就能连下三注或替别人弃牌。</p>
 */
class PokerRobustnessTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    // ------------------------------------------------------------ 德州扑克

    @Test
    void allInHandsTheTurnToTheNextSeat() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        int seat = g.turn();
        g.act(seat, TexasHoldemGame.Action.ALL_IN, 0);

        assertTrue(g.seat(seat).allIn(), "该座位应已全下");
        assertNotEquals(seat, g.turn(), "全下后行动权必须交给下一位，否则牌桌卡死");
        assertTrue(g.isPlayerTurn(g.turn()) || g.bettingComplete(),
                "下一位应能行动，或本街下注已完成");
    }

    @Test
    void outOfTurnActionsAreRejected() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        int acting = g.turn();
        int other = (acting + 1) % 3;
        int potBefore = g.pot();
        int chipsBefore = g.seat(other).chips();

        g.act(other, TexasHoldemGame.Action.CALL, 0);

        assertFalse(g.seat(other).folded(), "非轮次座位不应被改变");
        assertEquals(potBefore, g.pot(), "非轮次动作不应动底池");
        assertEquals(chipsBefore, g.seat(other).chips(), "非轮次动作不应扣筹码");
    }

    @Test
    void foldedPlayerCannotActAgain() {
        TexasHoldemGame g = new TexasHoldemGame(3);
        int seat = g.turn();
        g.act(seat, TexasHoldemGame.Action.FOLD, 0);
        int potBefore = g.pot();

        g.act(seat, TexasHoldemGame.Action.CALL, 0);

        assertEquals(potBefore, g.pot(), "已弃牌者不能再投钱");
    }

    @Test
    void headsUpPostFlopBigBlindActsFirst() {
        TexasHoldemGame g = new TexasHoldemGame(2);
        int bb = (g.dealer() + 1) % 2;   // 两人桌：dealer 是小盲，另一位是大盲
        g.act(g.turn(), TexasHoldemGame.Action.CALL, 0);
        g.act(g.turn(), TexasHoldemGame.Action.CHECK, 0);
        g.nextStreet();
        assertEquals(TexasHoldemGame.Street.FLOP, g.street(), "本街下注已完成");
        assertEquals(bb, g.turn(), "两人桌翻牌后应由大盲先行动");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shortStackRaiseDoesNotInflateTheBet() throws Exception {
        TexasHoldemGame g = new TexasHoldemGame(3);
        int seat = g.turn();
        // 把该座位压到只剩 25：加注到 200 时实际只能投 25
        java.lang.reflect.Field field = TexasHoldemGame.class.getDeclaredField("seats");
        field.setAccessible(true);
        List<TexasHoldemGame.Seat> seats = (List<TexasHoldemGame.Seat>) field.get(g);
        TexasHoldemGame.Seat s = seats.get(seat);
        seats.set(seat, new TexasHoldemGame.Seat(s.name(), s.hole(), 25, s.folded(), s.allIn()));

        g.act(seat, TexasHoldemGame.Action.RAISE, 200);

        assertEquals(25, g.committed(seat), "短码只能投进全部筹码");
        assertTrue(g.seat(seat).allIn());
        assertTrue(g.currentBet() <= g.committed(seat),
                "注额不能高于实际投入：currentBet=" + g.currentBet()
                        + " committed=" + g.committed(seat));
    }

    // ------------------------------------------------------------ 斗地主

    @Test
    void duplicateCardIndicesAreRejected() {
        DouDizhuGame g = new DouDizhuGame();
        g.bid(0, 3);                     // 座位 0 当地主，20 张手牌
        int handBefore = g.seat(0).hand().size();

        String r = g.play(0, List.of(0, 0));

        assertEquals(handBefore, g.seat(0).hand().size(),
                "重复索引不能让同一张牌被当成一对出掉：" + r);
        assertTrue(r.contains("索引") || r.contains("不合法"), "应明确拒绝重复索引：" + r);
    }

    // ------------------------------------------------------------ 炸金花

    @Test
    void zhaJinHuaRejectsOutOfTurnActions() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        int acting = g.turn();
        int other = (acting + 1) % 3;
        int potBefore = g.pot();

        g.call(other);

        assertEquals(potBefore, g.pot(), "非轮次跟注不应生效");
    }

    @Test
    void zhaJinHuaCompareRejectsUnknownSeat() {
        ZhaJinHuaGame g = new ZhaJinHuaGame();
        String r = g.compare(0, 99);
        assertTrue(r.contains("无效"), "越界比牌对象应返回错误而不是抛异常：" + r);
    }
}
