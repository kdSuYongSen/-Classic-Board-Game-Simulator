package com.example.gosim.ai;

import com.example.gosim.checkers.ChineseCheckersGame;
import com.example.gosim.checkers.InternationalCheckersGame;
import com.example.gosim.chess.BuiltinChessAi;
import com.example.gosim.chess.ChessGame;
import com.example.gosim.chess.ChessMove;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.core.Game;
import com.example.gosim.flight.FlightGame;
import com.example.gosim.junqi.JunqiGame;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.poker.BlackjackGame;
import com.example.gosim.poker.DouDizhuGame;
import com.example.gosim.poker.TexasHoldemGame;
import com.example.gosim.poker.ZhaJinHuaGame;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 覆盖检查：每个已实现的玩法都必须真的能由 AI 走一步。
 * <p>这类测试不追求棋力，只保证「AI 入口没坏、能产出合法动作」，
 * 避免某个玩法悄悄退化成只能手动走。</p>
 */
class AiCoverageTest {

    @Test
    void everyBoardRuleHasAnAiMove() {
        for (GameMode mode : new GameMode[]{GameMode.GOMOKU, GameMode.CAPTURE, GameMode.TERRITORY}) {
            Game game = new Game(9, mode, PlayMode.HUMAN_VS_AI);
            AiPlayer.Decision decision = AiPlayer.decide(game, game.currentPlayer(), Difficulty.NORMAL);
            assertNotNull(decision, mode + " should offer an AI move");
            assertTrue(decision.point().row() >= 0 && decision.point().row() < 9, mode + " row in range");
            assertTrue(game.play(decision.point().row(), decision.point().col()).ok(), mode + " AI move must be legal");
        }
    }

    @Test
    void bothChessVariantsHaveAnAiMove() {
        BuiltinChessAi ai = new BuiltinChessAi();
        for (ChessVariant variant : ChessVariant.values()) {
            ChessGame game = new ChessGame(variant, PlayMode.HUMAN_VS_AI);
            ChessMove move = ai.chooseMove(game, game.currentPlayer(), Difficulty.NORMAL);
            assertNotNull(move, variant + " should offer an AI move");
            assertTrue(game.play(move).ok(), variant + " AI move must be legal");
        }
    }

    @Test
    void allJunqiModesHaveAnAiAction() {
        for (JunqiGame.Mode mode : JunqiGame.Mode.values()) {
            JunqiGame game = new JunqiGame(mode, 7L);
            JunqiGame.MoveResult result = game.aiAct();
            assertTrue(result.ok(), mode + " AI should act: " + result.message());
        }
    }

    @Test
    void bothCheckersVariantsHaveAnAiAction() {
        ChineseCheckersGame chinese = new ChineseCheckersGame(7L);
        assertTrue(chinese.aiAct(), "Chinese checkers AI should move");
        assertFalse(chinese.lastAction().isBlank());

        InternationalCheckersGame international = new InternationalCheckersGame(7L);
        assertTrue(international.aiAct(), "International checkers AI should move");
        assertFalse(international.lastAction().isBlank());
    }

    @Test
    void flightAiRollsAndActs() {
        FlightGame game = new FlightGame(7L);
        assertTrue(game.aiAct(), "flight AI should act");
        assertFalse(game.lastAction().isBlank());
    }

    @Test
    void pokerVariantsHaveAiSeats() {
        ZhaJinHuaGame zjh = new ZhaJinHuaGame();
        assertFalse(zjh.aiAct(1).isBlank(), "Zha Jin Hua AI should act");

        TexasHoldemGame holdem = new TexasHoldemGame(3);
        assertFalse(holdem.aiAct(holdem.turn()).isBlank(), "Texas Holdem AI should act");

        DouDizhuGame ddz = new DouDizhuGame();
        int guard = 0;
        while (guard++ < 12 && ddz.phase() == DouDizhuGame.Phase.BIDDING) {
            int seat = ddz.bidTurn();
            int bid = ddz.aiBid(seat);
            assertTrue(bid >= 0 && bid <= 3, "bid in range");
            ddz.bid(seat, bid);
        }
        if (ddz.phase() == DouDizhuGame.Phase.PLAYING) {
            assertFalse(ddz.aiAct(ddz.turn()).isBlank(), "Dou Dizhu AI should play");
        }

        BlackjackGame blackjack = new BlackjackGame();
        blackjack.placeBet(10);
        assertNotEquals(BlackjackGame.Phase.BETTING, blackjack.phase(), "betting should deal cards");
        blackjack.stand();
        assertTrue(blackjack.dealerScore() > 0, "dealer (AI) should draw to a score");
    }
}
