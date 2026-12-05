package com.example.gosim.chess;

import com.example.gosim.ai.AiTiming;
import com.example.gosim.ai.Difficulty;
import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 内置棋类 AI：alpha-beta 极小化极大搜索 + 子力评估，按难度调整搜索深度与随机性。
 * 不依赖外部引擎，响应快；如需更强棋力可切换到 Stockfish 适配器。
 *
 * <p>搜索采用「迭代加深 + 时间上限」：先算完第 1 层拿到可用着法，再逐层加深；
 * 一旦超过预算就停下并沿用上一层的完整结果。这样既不会出现「算到一半没有着法」，
 * 也不会因为局面复杂而把界面拖住——深度只是期望值，时间才是硬约束。</p>
 */
public final class BuiltinChessAi implements ChessAiEngine {

    private static final Random RANDOM = new Random();
    private static final int MATE = 1_000_000;
    /** 单步搜索的时间上限占难度预算的比例：留给界面与保底方案的余量。 */
    private static final double TIME_SHARE = 0.7;

    @Override
    public String name() {
        return I18n.t("chess.ai.builtin");
    }

    @Override
    public ChessMove chooseMove(ChessGame game, PieceColor side, Difficulty difficulty) {
        return chooseMove(game, side, difficulty, (long) (AiTiming.budgetMs(difficulty) * TIME_SHARE));
    }

    /** 带显式时间上限的版本，便于超时降档时二次调用。 */
    public ChessMove chooseMove(ChessGame game, PieceColor side, Difficulty difficulty, long timeLimitMs) {
        List<ChessMove> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return null;
        }
        double noise = noiseFor(difficulty);
        Search search = new Search(game.variant(), game.board(), game.castling(),
                System.currentTimeMillis() + Math.max(20, timeLimitMs));

        List<Scored> best = rank(search, moves, side, 1, noise);
        int maxDepth = depthFor(difficulty);
        for (int depth = 2; depth <= maxDepth; depth++) {
            if (search.expired()) {
                break;
            }
            List<Scored> deeper = rank(search, moves, side, depth, noise);
            if (deeper == null) {
                break;   // 这一层没算完，丢掉半截结果，沿用上一层
            }
            best = deeper;
        }
        if (best == null || best.isEmpty()) {
            return moves.get(0);   // 理论上到不了；宁可走第一手合法着法
        }
        // 低难度从前若干名随机选
        int pool = Math.min(poolFor(difficulty), best.size());
        return best.subList(0, pool).get(RANDOM.nextInt(pool)).move();
    }

    private record Scored(ChessMove move, double score) { }

    /** 对根节点的每个着法做一次搜索，返回按分数降序的结果；中途超时返回 null。 */
    private List<Scored> rank(Search search, List<ChessMove> moves, PieceColor side,
                              int depth, double noise) {
        List<Scored> scored = new ArrayList<>(moves.size());
        for (ChessMove m : moves) {
            if (search.expired() && depth > 1) {
                return null;
            }
            double s = search.afterMove(m, side, depth) + (RANDOM.nextDouble() - 0.5) * noise;
            scored.add(new Scored(m, s));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed());
        return scored;
    }

    private static int depthFor(Difficulty d) {
        return switch (d) {
            case EASY, NORMAL -> 1;
            case MEDIUM, HARD -> 2;
            case EXPERT -> 3;
        };
    }

    private static int poolFor(Difficulty d) {
        return switch (d) {
            case EASY -> 6;
            case NORMAL -> 3;
            case MEDIUM -> 2;
            default -> 1;
        };
    }

    private static double noiseFor(Difficulty d) {
        return switch (d) {
            case EASY -> 250;
            case NORMAL -> 80;
            case MEDIUM -> 20;
            default -> 0;
        };
    }

    /** 一次搜索的上下文：棋盘快照、截止时间与「已超时」标记。 */
    private static final class Search {
        private final ChessVariant variant;
        private final PieceBoard root;
        private final Castling castling;
        private final long deadline;
        private boolean timedOut;

        private Search(ChessVariant variant, PieceBoard root, Castling castling, long deadline) {
            this.variant = variant;
            this.root = root;
            this.castling = castling;
            this.deadline = deadline;
        }

        boolean expired() {
            if (timedOut) {
                return true;
            }
            if (System.currentTimeMillis() >= deadline) {
                timedOut = true;
            }
            return timedOut;
        }

        /** 走完第一手后递归搜索，返回 side（AI 方）视角分数。 */
        double afterMove(ChessMove first, PieceColor side, int depth) {
            PieceBoard nb;
            Castling ncs = castling;
            if (variant == ChessVariant.INTERNATIONAL) {
                ChessRules.Applied ap = ChessRules.apply(root, first, castling);
                nb = ap.board();
                ncs = ap.castling();
            } else {
                nb = XiangqiRules.apply(root, first).board();
            }
            // 走完后轮到对手；取负值得到 AI 方视角
            return -negamax(nb, side.opposite(), depth - 1, -MATE, MATE, ncs);
        }

        /** negamax：始终从当前走子方视角返回分数。 */
        private double negamax(PieceBoard b, PieceColor sideToMove,
                               int depth, double alpha, double beta, Castling cs) {
            if (depth == 0) {
                double s = ChessEvaluator.evaluate(b, variant); // 红视角分
                return sideToMove == PieceColor.RED ? s : -s;   // 转为当前走子方视角
            }
            if (expired()) {
                return 0;   // 半截结果：本轮会被整体丢弃，这里只为尽快退出
            }
            List<ChessMove> moves = variant == ChessVariant.INTERNATIONAL
                    ? ChessRules.legalMoves(b, sideToMove, cs)
                    : XiangqiRules.legalMoves(b, sideToMove);
            if (moves.isEmpty()) {
                // 将死判负，逼和判和
                boolean checked = variant == ChessVariant.INTERNATIONAL
                        ? ChessRules.inCheck(b, sideToMove)
                        : XiangqiRules.inCheck(b, sideToMove);
                return checked ? -MATE : 0;
            }
            moves.sort(Comparator.comparingInt((ChessMove m) -> captureValue(b, m)).reversed());

            double best = -Double.MAX_VALUE;
            for (ChessMove m : moves) {
                PieceBoard nb;
                Castling ncs = cs;
                if (variant == ChessVariant.INTERNATIONAL) {
                    ChessRules.Applied ap = ChessRules.apply(b, m, cs);
                    nb = ap.board();
                    ncs = ap.castling();
                } else {
                    nb = XiangqiRules.apply(b, m).board();
                }
                double score = -negamax(nb, sideToMove.opposite(), depth - 1,
                        -beta, -alpha, ncs);
                best = Math.max(best, score);
                alpha = Math.max(alpha, score);
                if (alpha >= beta) break; // 剪枝
            }
            return best;
        }
    }

    private static int captureValue(PieceBoard b, ChessMove m) {
        Piece victim = b.get(m.to().row(), m.to().col());
        return victim == null ? 0 : victim.kind().value();
    }
}
