package com.example.gosim.tictactoe;

import com.example.gosim.ai.Difficulty;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 井字棋规则与 AI：三连、和局、撤销、最优手、不败性。 */
class TicTacToeGameTest {

    @Test
    void startsEmptyWithCrossToMove() {
        TicTacToeGame game = new TicTacToeGame();
        assertEquals(TicTacToeGame.Status.ONGOING, game.status());
        assertEquals(TicTacToeGame.Mark.X, game.currentPlayer());
        assertEquals(9, game.legalMoves().size());
        assertEquals(0, game.moves());
        assertFalse(game.canUndo());
        assertFalse(game.isFinished());
    }

    @Test
    void detectsRowsColumnsAndDiagonals() {
        int[][] wins = {
                {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
                {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
                {0, 4, 8}, {2, 4, 6}
        };
        for (int[] line : wins) {
            TicTacToeGame game = new TicTacToeGame();
            // X 走 line[0]/line[2]，O 走无关格；最后 X 落在 line[1] 成三连
            int filler = firstFree(line);
            assertTrue(game.play(line[0]));
            assertTrue(game.play(filler));
            int filler2 = firstFree(line[0], line[1], line[2], filler);
            assertTrue(game.play(line[2]));
            assertTrue(game.play(filler2));
            assertTrue(game.play(line[1]));
            assertEquals(TicTacToeGame.Status.X_WON, game.status(), "赢线 " + line[0] + "," + line[1] + "," + line[2]);
            assertEquals(TicTacToeGame.Mark.X, game.winner());
            int[] expected = line.clone();
            assertArrayEquals(expected, game.winningLine());
        }
    }

    @Test
    void fullBoardWithoutWinnerIsDraw() {
        // X O X / X O O / O X X  —— 没有三连
        int[] order = {0, 1, 2, 4, 3, 5, 7, 6, 8};
        TicTacToeGame game = new TicTacToeGame();
        for (int index : order) {
            assertTrue(game.play(index), "第 " + index + " 手应合法");
        }
        assertEquals(TicTacToeGame.Status.DRAW, game.status());
        assertTrue(game.isFinished());
        assertNull(game.winner());
        assertEquals(0, game.winningLine().length);
        assertTrue(game.legalMoves().isEmpty());
    }

    @Test
    void illegalMoveDoesNotChangeState() {
        TicTacToeGame game = new TicTacToeGame();
        assertTrue(game.play(4));
        long before = game.stateKey();
        assertFalse(game.play(4), "已占用的格子不能再下");
        assertFalse(game.play(-1), "越界不能下");
        assertFalse(game.play(9), "越界不能下");
        assertEquals(before, game.stateKey());
        assertEquals(1, game.moves());
    }

    @Test
    void undoRestoresStatusAndWinningLine() {
        TicTacToeGame game = new TicTacToeGame();
        for (int i : new int[]{0, 3, 1, 4, 2}) {
            assertTrue(game.play(i));
        }
        assertEquals(TicTacToeGame.Status.X_WON, game.status());
        assertEquals(3, game.winningLine().length);
        long won = game.stateKey();

        assertTrue(game.undo());
        assertEquals(TicTacToeGame.Status.ONGOING, game.status());
        assertEquals(0, game.winningLine().length);
        assertEquals(TicTacToeGame.Mark.X, game.currentPlayer(), "撤销制胜手后轮到 X 重下");
        assertNotEquals(won, game.stateKey());

        while (game.undo()) {
            // 一路撤回开局
        }
        assertEquals(0, game.moves());
        assertEquals(TicTacToeGame.Mark.X, game.currentPlayer());
        assertEquals(9, game.legalMoves().size());
    }

    @Test
    void aiTakesImmediateWinAndBlocksOpponent() {
        TicTacToeGame win = new TicTacToeGame();
        // 轮到 O：O 已有 6,7 可直接在 8 成三连；X 已有 0,1 威胁 2
        for (int i : new int[]{0, 6, 1, 7, 3}) {
            win.play(i);
        }
        assertEquals(8, TicTacToeAi.bestMove(win), "AI 应直接连成三连");

        TicTacToeGame block = new TicTacToeGame();
        // X: 0,1 已有两子，2 必须堵
        for (int i : new int[]{0, 4, 1}) {
            block.play(i);
        }
        assertEquals(2, TicTacToeAi.bestMove(block), "AI 必须先堵住对手的三连");
    }

    @Test
    void perfectPlayFromBothSidesIsAlwaysDraw() {
        for (int first = 0; first < 9; first++) {
            TicTacToeGame game = new TicTacToeGame();
            game.play(first);
            while (!game.isFinished()) {
                int move = TicTacToeAi.bestMove(game);
                assertTrue(move >= 0 && game.play(move));
            }
            assertEquals(TicTacToeGame.Status.DRAW, game.status(),
                    "双方最优手时首手 " + first + " 应为和局");
        }
    }

    @Test
    void hardAiNeverLosesAgainstRandomOpponent() {
        for (int seed = 0; seed < 40; seed++) {
            TicTacToeGame game = new TicTacToeGame();
            Random random = new Random(seed);
            while (!game.isFinished()) {
                int move;
                if (game.currentPlayer() == TicTacToeGame.Mark.X) {
                    List<Integer> legal = game.legalMoves();
                    move = legal.get(random.nextInt(legal.size()));
                } else {
                    move = TicTacToeAi.choose(game, Difficulty.HARD, random);
                }
                assertTrue(game.play(move));
            }
            assertFalse(game.winner() == TicTacToeGame.Mark.X, "种子 " + seed + " AI 不该输给随机手");
        }
    }

    @Test
    void easyAiStillReturnsLegalMove() {
        TicTacToeGame game = new TicTacToeGame();
        for (int i = 0; i < 3; i++) {
            int move = TicTacToeAi.choose(game, Difficulty.EASY, new Random(i));
            assertNotNull(game.legalMoves());
            assertTrue(game.canPlay(move), "EASY 也必须给出合法手");
            game.play(move);
        }
    }

    private static int firstFree(int... taken) {
        for (int i = 0; i < 9; i++) {
            boolean used = false;
            for (int t : taken) {
                if (t == i) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                return i;
            }
        }
        throw new IllegalStateException("没有空格");
    }

    private static void assertNotEquals(Object a, Object b) {
        org.junit.jupiter.api.Assertions.assertNotEquals(a, b);
    }
}
