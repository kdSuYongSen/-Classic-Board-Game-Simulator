package com.example.gosim.tictactoe;

import com.example.gosim.ai.Difficulty;

import java.util.List;
import java.util.Random;

/**
 * 井字棋 AI：九宫格状态空间很小，直接用极小化极大搜索（带 alpha-beta 剪枝）算到终局。
 * <p>{@link #bestMove} 返回当前局面下的最佳手（也是「提示」的答案）；
 * {@link #choose} 按难度掺入随机手：EASY 会犯蠢，HARD/EXPERT 不可战胜。</p>
 */
public final class TicTacToeAi {

    /** 先试中心、再角、最后边——同样分数时选更有压迫感的位置。 */
    private static final int[] MOVE_ORDER = {4, 0, 2, 6, 8, 1, 3, 5, 7};
    private static final int MIN = -1000;
    private static final int MAX = 1000;

    private TicTacToeAi() {
    }

    /** 当前局面下的最佳落点；棋局结束返回 -1。 */
    public static int bestMove(TicTacToeGame game) {
        if (game.isFinished()) {
            return -1;
        }
        TicTacToeGame.Mark root = game.currentPlayer();
        int best = -1;
        int bestScore = MIN;
        for (int index : MOVE_ORDER) {
            if (!game.canPlay(index)) {
                continue;
            }
            TicTacToeGame child = game.copy();
            child.play(index);
            int score = minimax(child, root, 1, false, MIN, MAX);
            if (score > bestScore) {
                bestScore = score;
                best = index;
            }
        }
        return best;
    }

    /** 按难度选一手；EASY 常走随机手，HARD/EXPERT 永远走最优手。 */
    public static int choose(TicTacToeGame game, Difficulty difficulty, Random random) {
        List<Integer> legal = game.legalMoves();
        if (legal.isEmpty()) {
            return -1;
        }
        double optimalRate = switch (difficulty) {
            case EASY -> 0.25;
            case NORMAL -> 0.60;
            case MEDIUM -> 0.85;
            case HARD, EXPERT -> 1.0;
        };
        if (random.nextDouble() < optimalRate) {
            return bestMove(game);
        }
        return legal.get(random.nextInt(legal.size()));
    }

    /**
     * 以「根玩家」的视角评分：赢为 10-depth，输为 depth-10，和为 0。
     * <p>引擎在成三连时不切换 current，所以终局的 winner 才是刚落子的人；
     * 这里显式比较 winner 与 root，避免把符号搞反。</p>
     */
    private static int minimax(TicTacToeGame game, TicTacToeGame.Mark root, int depth,
                               boolean maximizing, int alpha, int beta) {
        if (game.isFinished()) {
            TicTacToeGame.Mark winner = game.winner();
            if (winner == null) {
                return 0;
            }
            return winner == root ? 10 - depth : depth - 10;
        }
        if (maximizing) {
            int best = MIN;
            for (int index : MOVE_ORDER) {
                if (!game.canPlay(index)) {
                    continue;
                }
                TicTacToeGame child = game.copy();
                child.play(index);
                best = Math.max(best, minimax(child, root, depth + 1, false, alpha, beta));
                alpha = Math.max(alpha, best);
                if (alpha >= beta) {
                    break;
                }
            }
            return best;
        }
        int best = MAX;
        for (int index : MOVE_ORDER) {
            if (!game.canPlay(index)) {
                continue;
            }
            TicTacToeGame child = game.copy();
            child.play(index);
            best = Math.min(best, minimax(child, root, depth + 1, true, alpha, beta));
            beta = Math.min(beta, best);
            if (alpha >= beta) {
                break;
            }
        }
        return best;
    }
}
