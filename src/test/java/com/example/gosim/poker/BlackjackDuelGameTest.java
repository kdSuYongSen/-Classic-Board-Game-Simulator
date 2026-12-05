package com.example.gosim.poker;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 双人对战 21 点的回合推进。
 *
 * <p>这里的 bug 不会抛异常，只会「按钮点不动」——一方爆牌后回合没交出去，
 * 双方都动不了，一局就此僵死。所以用属性测试：无论怎么乱按，
 * 要么结算，要么轮到对方，且筹码始终守恒。</p>
 */
class BlackjackDuelGameTest {

    @Test
    void bustedSeatHandsTheTurnToTheOtherSide() {
        boolean sawBust = false;
        for (long seed = 0; seed < 400 && !sawBust; seed++) {
            BlackjackDuelGame game = new BlackjackDuelGame(seed, true);
            game.startRound();
            game.placeBet(0, 50);
            game.placeBet(1, 50);
            if (game.isFinished()) {
                continue;   // 双方天牌，发牌即结算
            }
            int seat = game.turn();
            int guard = 0;
            while (!game.isFinished() && game.turn() == seat
                    && game.seat(seat).result() == BlackjackDuelGame.Result.NONE && guard++ < 12) {
                game.hit(seat);
            }
            if (game.seat(seat).result() == BlackjackDuelGame.Result.BUST && !game.isFinished()) {
                sawBust = true;
                assertEquals(1 - seat, game.turn(), "爆牌后必须把回合交给对家");
                assertTrue(game.isPlayerTurn(1 - seat), "对家应能行动");
                // 对家也要能真的走完这一局
                int other = 1 - seat;
                int steps = 0;
                while (!game.isFinished() && steps++ < 20) {
                    game.stand(other);
                    other = game.turn();
                    if (game.isFinished()) {
                        break;
                    }
                }
                assertTrue(game.isFinished(), "对家停牌后必须结算");
                assertEquals(BlackjackDuelGame.INITIAL_BANKROLL * 2,
                        game.seat(0).chips() + game.seat(1).chips(), "结开后筹码必须守恒");
            }
        }
        assertTrue(sawBust, "400 个固定牌靴里应当出现至少一次爆牌，否则这条用例没测到东西");
    }

    @Test
    void stoodHandCannotDrawAgain() {
        for (long seed = 0; seed < 300; seed++) {
            BlackjackDuelGame game = new BlackjackDuelGame(seed, true);
            game.startRound();
            game.placeBet(0, 50);
            game.placeBet(1, 50);
            if (game.isFinished()) {
                continue;
            }
            int seat = game.turn();
            if (!game.seat(seat).stood()) {
                continue;   // 找一个天牌停牌的座位
            }
            int before = game.seat(seat).cards().size();
            game.hit(seat);
            assertEquals(before, game.seat(seat).cards().size(), "已停牌的手不能再要牌");
            game.doubleDown(seat);
            assertEquals(before, game.seat(seat).cards().size(), "已停牌的手不能加倍");
            return;
        }
    }

    @Test
    void randomPlayAlwaysReachesSettlement() {
        Random random = new Random(20261204L);
        for (long seed = 0; seed < 600; seed++) {
            BlackjackDuelGame game = new BlackjackDuelGame(seed, true);
            game.startRound();
            game.placeBet(0, 50);
            game.placeBet(1, 50);
            int guard = 0;
            while (!game.isFinished() && guard++ < 80) {
                int turn = game.turn();
                assertTrue(game.isPlayerTurn(turn), "player_turn 阶段必须有一方可以行动");
                if (random.nextBoolean()) {
                    game.hit(turn);
                } else {
                    game.stand(turn);
                }
            }
            assertTrue(game.isFinished(), "seed " + seed + " 没能结算，phase=" + game.phase());
            assertEquals(BlackjackDuelGame.INITIAL_BANKROLL * 2,
                    game.seat(0).chips() + game.seat(1).chips(), "seed " + seed + " 筹码不守恒");
            assertFalse(game.seat(0).cards().isEmpty(), "结算后手牌应保留以便复盘");
        }
    }
}
