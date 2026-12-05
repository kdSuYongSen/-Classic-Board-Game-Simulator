package com.example.gosim.poker;

import com.example.gosim.flight.FlightColor;
import com.example.gosim.flight.FlightGame;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.solitaire.SolitaireGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 引擎不变量压力测试：用固定种子跑大量随机对局，检查筹码/牌数守恒与正常收局。
 * <p>这类测试不验证具体规则，只保证「怎么乱按都不会把状态搞坏」。</p>
 */
class EngineInvariantTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    // ------------------------------------------------------------ 德州扑克

    @Test
    void texasChipsAreConserved() {
        Random rnd = new Random(20261204L);
        TexasHoldemGame.Action[] actions = TexasHoldemGame.Action.values();
        for (int hand = 0; hand < 150; hand++) {
            TexasHoldemGame g = new TexasHoldemGame(3);
            int guard = 0;
            while (g.street() != TexasHoldemGame.Street.SHOWDOWN && guard++ < 150) {
                assertEquals(3000, chipsPlusPot(g), "底池+筹码应恒等于初始总筹码");
                if (g.bettingComplete()) {
                    g.nextStreet();
                    continue;
                }
                int seat = g.turn();
                TexasHoldemGame.Action action = actions[rnd.nextInt(actions.length)];
                g.act(seat, action, g.currentBet() + rnd.nextInt(40));
            }
            assertEquals(TexasHoldemGame.Street.SHOWDOWN, g.street(), "随机对局应在限定步数内收局");
        }
    }

    @Test
    void texasBettingCompletesWithoutStuckTurn() {
        Random rnd = new Random(778899L);
        for (int hand = 0; hand < 80; hand++) {
            TexasHoldemGame g = new TexasHoldemGame(3);
            int guard = 0;
            while (g.street() != TexasHoldemGame.Street.SHOWDOWN && guard++ < 150) {
                if (g.bettingComplete()) {
                    g.nextStreet();
                    continue;
                }
                int seat = g.turn();
                assertTrue(g.isPlayerTurn(seat),
                        "下注未完成时 turn 必须指向一个真正能行动的座位（第 " + hand + " 局）");
                switch (rnd.nextInt(3)) {
                    case 0 -> g.act(seat, TexasHoldemGame.Action.CALL, 0);
                    case 1 -> g.act(seat, TexasHoldemGame.Action.CHECK, 0);
                    default -> g.act(seat, TexasHoldemGame.Action.RAISE, g.currentBet() + 20);
                }
            }
        }
    }

    private static int chipsPlusPot(TexasHoldemGame g) {
        int sum = g.pot();
        for (int i = 0; i < g.seats().size(); i++) {
            sum += g.seat(i).chips();
        }
        return sum;
    }

    // ------------------------------------------------------------ 斗地主

    @Test
    void douDizhuHandsOnlyShrinkAndGamesFinish() {
        for (int seed = 0; seed < 40; seed++) {
            DouDizhuGame g = new DouDizhuGame();
            int bids = 0;
            while (g.phase() == DouDizhuGame.Phase.BIDDING && bids++ < 6) {
                g.bid(g.bidTurn(), g.aiBid(g.bidTurn()));
            }
            assertEquals(DouDizhuGame.Phase.PLAYING, g.phase());
            int[] hands = new int[3];
            for (int i = 0; i < 3; i++) {
                hands[i] = g.seat(i).hand().size();
            }
            int guard = 0;
            while (g.phase() == DouDizhuGame.Phase.PLAYING && guard++ < 300) {
                g.aiAct(g.turn());
                for (int i = 0; i < 3; i++) {
                    assertTrue(g.seat(i).hand().size() <= hands[i],
                            "手牌只能减少，不能凭空增加");
                    hands[i] = g.seat(i).hand().size();
                }
            }
            assertEquals(DouDizhuGame.Phase.FINISHED, g.phase(), "第 " + seed + " 局应能收局");
        }
    }

    // ------------------------------------------------------------ 炸金花

    @Test
    void zhaJinHuaChipsAreConserved() {
        Random rnd = new Random(424242L);
        for (int round = 0; round < 120; round++) {
            ZhaJinHuaGame g = new ZhaJinHuaGame();
            int guard = 0;
            while (g.phase() == ZhaJinHuaGame.Phase.BETTING && guard++ < 80) {
                assertEquals(3000, zjhChipsPlusPot(g), "底池+筹码应恒等于初始总筹码");
                int seat = g.turn();
                switch (rnd.nextInt(4)) {
                    case 0 -> g.call(seat);
                    case 1 -> g.raise(seat, Math.min(ZhaJinHuaGame.MAX_BET, g.currentBet() + 10));
                    case 2 -> g.fold(seat);
                    default -> g.compare(seat, (seat + 1 + rnd.nextInt(2)) % 3);
                }
            }
            assertTrue(g.phase() == ZhaJinHuaGame.Phase.FINISHED
                            || g.phase() == ZhaJinHuaGame.Phase.SHOWDOWN,
                    "随机对局应在限定步数内结束");
        }
    }

    private static int zjhChipsPlusPot(ZhaJinHuaGame g) {
        int sum = g.pot();
        for (ZhaJinHuaGame.Seat s : g.seats()) {
            sum += s.chips();
        }
        return sum;
    }

    // ------------------------------------------------------------ 接龙

    @Test
    void solitaireKeepsExactlyOneDeck() {
        Random rnd = new Random(999L);
        for (int seed = 0; seed < 60; seed++) {
            SolitaireGame g = new SolitaireGame(seed, rnd.nextBoolean() ? 1 : 3);
            for (int step = 0; step < 200; step++) {
                assertEquals(SolitaireGame.DECK_SIZE, totalCards(g),
                        "任何时候桌面上的牌都必须是完整的一副（seed=" + seed + ", step=" + step + "）");
                List<SolitaireGame.Move> moves = g.legalMoves();
                if (moves.isEmpty()) {
                    break;
                }
                g.apply(moves.get(rnd.nextInt(moves.size())));
            }
            assertEquals(SolitaireGame.DECK_SIZE, totalCards(g));
        }
    }

    private static int totalCards(SolitaireGame g) {
        int n = g.stock().size() + g.waste().size() + g.foundationCards();
        for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
            n += g.pileSize(SolitaireGame.Pile.TABLEAU, i);
        }
        return n;
    }

    // ------------------------------------------------------------ 飞行棋

    @Test
    void flightGamesAlwaysFinish() {
        Random rnd = new Random(31415L);
        for (int seed = 0; seed < 40; seed++) {
            FlightGame g = new FlightGame(seed);
            int guard = 0;
            while (!g.isFinished() && guard++ < 4000) {
                g.aiAct();
            }
            assertTrue(g.isFinished(), "第 " + seed + " 局应在限定步数内分出胜负");
            assertEquals(4, g.finishedCount(g.winner()));
            // 已到达终点的飞机不能再被撞回基地
            for (FlightColor c : FlightColor.values()) {
                for (FlightGame.Plane p : g.planes(c)) {
                    assertTrue(p.progress() <= FlightGame.FINISH);
                }
            }
        }
    }
}
