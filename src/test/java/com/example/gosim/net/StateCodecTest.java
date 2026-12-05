package com.example.gosim.net;

import com.example.gosim.flight.FlightGame;
import com.example.gosim.junqi.JunqiGame;
import com.example.gosim.poker.BlackjackGame;
import com.example.gosim.poker.DouDizhuGame;
import com.example.gosim.poker.TexasHoldemGame;
import com.example.gosim.poker.ZhaJinHuaGame;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 状态编解码器：各引擎的往返一致性与按路径抹除隐藏信息。 */
class StateCodecTest {

    /** 编解码后应完全等价：把两边再编码一次，结果必须逐字相同。 */
    private static void assertRoundTrip(Object original, Object restored) {
        assertEquals(StateCodec.encode(original), StateCodec.encode(restored));
    }

    @Test
    void blackjackSurvivesTheRoundTrip() {
        BlackjackGame game = new BlackjackGame();
        game.placeBet(50);
        game.hit();
        game.hit();

        String state = StateCodec.encode(game);
        BlackjackGame copy = StateCodec.parse(state, BlackjackGame.class);

        assertEquals(game.bankroll(), copy.bankroll());
        assertEquals(game.dealerScore(), copy.dealerScore());
        assertEquals(game.dealerCards(), copy.dealerCards());
        assertEquals(game.hands().size(), copy.hands().size());
        assertEquals(game.hands().get(0).cards(), copy.hands().get(0).cards());
        assertEquals(game.phase(), copy.phase());
        assertRoundTrip(game, copy);
    }

    @Test
    void zhaJinHuaSurvivesTheRoundTrip() {
        ZhaJinHuaGame game = new ZhaJinHuaGame();
        game.betFor(0);
        game.call(0);

        ZhaJinHuaGame copy = StateCodec.parse(StateCodec.encode(game), ZhaJinHuaGame.class);
        assertEquals(game.pot(), copy.pot());
        assertEquals(game.turn(), copy.turn());
        assertEquals(game.seat(0).chips(), copy.seat(0).chips());
        assertEquals(game.seat(0).cards(), copy.seat(0).cards());
        assertRoundTrip(game, copy);
    }

    @Test
    void douDizhuSurvivesTheRoundTrip() {
        DouDizhuGame game = new DouDizhuGame();
        game.bid(0, 2);
        game.bid(1, 0);
        game.bid(2, 0);

        DouDizhuGame copy = StateCodec.parse(StateCodec.encode(game), DouDizhuGame.class);
        assertEquals(game.landlord(), copy.landlord());
        assertEquals(game.highestBid(), copy.highestBid());
        assertEquals(game.seat(0).hand(), copy.seat(0).hand());
        assertEquals(game.bottomCards(), copy.bottomCards());
        assertRoundTrip(game, copy);
    }

    @Test
    void texasHoldemSurvivesTheRoundTrip() {
        TexasHoldemGame game = new TexasHoldemGame(3);
        game.act(0, TexasHoldemGame.Action.CALL, 0);
        game.act(1, TexasHoldemGame.Action.RAISE, 40);

        TexasHoldemGame copy = StateCodec.parse(StateCodec.encode(game), TexasHoldemGame.class);
        assertEquals(game.pot(), copy.pot());
        assertEquals(game.street(), copy.street());
        assertEquals(game.seat(0).hole(), copy.seat(0).hole());
        assertEquals(game.community(), copy.community());
        assertRoundTrip(game, copy);
    }

    @Test
    void junqiSurvivesTheRoundTrip() {
        JunqiGame game = new JunqiGame(JunqiGame.Mode.FANQI, 7L);
        game.flip(0, 0);

        JunqiGame copy = StateCodec.parse(StateCodec.encode(game), JunqiGame.class);
        assertEquals(game.mode(), copy.mode());
        assertEquals(game.current(), copy.current());
        assertEquals(game.round(), copy.round());
        assertEquals(game.board().count(com.example.gosim.chess.PieceColor.RED),
                copy.board().count(com.example.gosim.chess.PieceColor.RED));
        assertRoundTrip(game, copy);
    }

    @Test
    void flightSurvivesTheRoundTrip() {
        FlightGame game = new FlightGame(11L);
        game.roll(6);
        game.move(game.plane(com.example.gosim.flight.FlightColor.RED, 0));

        FlightGame copy = StateCodec.parse(StateCodec.encode(game), FlightGame.class);
        assertEquals(game.dice(), copy.dice());
        assertEquals(game.current(), copy.current());
        assertEquals(game.plane(com.example.gosim.flight.FlightColor.RED, 0).progress(),
                copy.plane(com.example.gosim.flight.FlightColor.RED, 0).progress());
        assertRoundTrip(game, copy);
    }

    @Test
    void mutatorCanHideTheOpponentsCards() {
        ZhaJinHuaGame game = new ZhaJinHuaGame();
        game.betFor(0);

        // 客人的视角：把 1、2 号座位的暗牌抹掉
        ZhaJinHuaGame view = StateCodec.parse(StateCodec.encode(game), ZhaJinHuaGame.class,
                (path, value) -> {
                    // 精确匹配整组手牌，不能用 startsWith：那样连牌面里的路径也会被替换
                    if (path.equals("seats[1].cards") || path.equals("seats[2].cards")) {
                        return java.util.List.of();
                    }
                    return value;
                });

        assertTrue(view.seat(0).cards().size() > 0, "自己的牌要留着");
        assertTrue(view.seat(1).cards().isEmpty(), "对手的暗牌必须看不到");
        assertTrue(view.seat(2).cards().isEmpty());
    }

    @Test
    void transportWrapsStateForTheLineProtocol() {
        String state = StateCodec.encode(new FlightGame(3L));
        String wire = StateCodec.toTransport(state);
        assertTrue(!wire.contains("\n") && !wire.contains("\t"), "协议按行传输，状态必须先编码");
        assertEquals(state, StateCodec.fromTransport(wire));
    }

    @Test
    void unknownEnumIsRejectedInsteadOfGuessing() {
        assertNotNull(StateCodec.encode(new FlightGame(1L)));
        // 编码里塞一个不存在的枚举名，解码必须报错而不是悄悄解错
        String broken = StateCodec.encode(new FlightGame(1L)).replace("RED", "XXX");
        boolean threw = false;
        try {
            StateCodec.parse(broken, FlightGame.class);
        } catch (RuntimeException e) {
            threw = true;
        }
        assertTrue(threw, "未知枚举应当报错");
    }
}
