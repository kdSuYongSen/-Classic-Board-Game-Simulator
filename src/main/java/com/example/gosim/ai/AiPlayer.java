package com.example.gosim.ai;

import com.example.gosim.i18n.I18n;
import com.example.gosim.analysis.WinRateAnalyzer;
import com.example.gosim.core.Game;
import com.example.gosim.model.Board;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import com.example.gosim.rules.CaptureRule;
import com.example.gosim.rules.GomokuRule;
import com.example.gosim.rules.TerritoryScorer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * AI 对手：基于启发式评分选择落子点。
 * 五子棋兼顾进攻（己方棋形增益）与防守（封堵对方棋形）；
 * 吃子/目数模式优先提子与地域收益。
 * 难度通过候选池大小、防守权重与随机噪声体现。
 *
 * <p>性能上有三处关键取舍，都是为了把单步耗时压到毫秒级、避免界面卡顿：</p>
 * <ol>
 *   <li><b>邻域剪枝</b>：只试算已有棋子周围两格内的空点。五子棋的任何胜负手都必与
 *       己方或对方棋子相邻，超出这个范围的点不可能立即成五或封堵。</li>
 *   <li><b>棋盘复用</b>：整轮试算共用一块草稿棋盘，用 {@link Board#copyFrom} 复位，
 *       不再为每个候选点 new 一块棋盘（旧写法单步要分配上千个数组）。</li>
 *   <li><b>按线增量评分</b>：落子只影响经过它的四条线，直接用
 *       {@link WinRateAnalyzer#linesThroughScore} 求差值，不必全盘重扫。</li>
 * </ol>
 */
public final class AiPlayer {

    private static final Random RANDOM = new Random();
    /** 立即获胜 / 必须防守的分数阈值，超过它的候选不参与难度随机。 */
    private static final double CRITICAL_SCORE = 500_000;
    /** 候选点搜索半径（切比雪夫距离）：两格足够覆盖所有连五与活四封堵点。 */
    private static final int NEIGHBORHOOD = 2;
    /** 目数模式下额外精算地域收益的候选数——全盘算地域是 BFS，只舍得给最有希望的几个点。 */
    private static final int TERRITORY_REFINE = 24;

    private AiPlayer() {
    }

    /** 决策结果，便于 UI 展示 AI 的思考依据。 */
    public record Decision(Point point, double score, String reason) {
    }

    /** 默认决策（中等难度），保持向后兼容。 */
    public static Point bestMove(Game game, Stone side) {
        return bestMove(game, side, Difficulty.MEDIUM);
    }

    public static Decision decide(Game game, Stone side) {
        return decide(game, side, Difficulty.MEDIUM);
    }

    public static Point bestMove(Game game, Stone side, Difficulty difficulty) {
        Decision decision = decide(game, side, difficulty);
        return decision == null ? null : decision.point();
    }

    /** 按难度为指定一方选择落子点。 */
    public static Decision decide(Game game, Stone side, Difficulty difficulty) {
        Board board = game.board();
        if (game.status() != Game.Status.ONGOING) {
            return null;
        }
        Stone opponent = side.opposite();
        DifficultyProfile profile = DifficultyProfile.of(difficulty);
        List<Point> candidates = candidates(board, game.mode());
        if (candidates.isEmpty()) {
            return null;
        }

        Board scratch = board.copy();   // 整轮只分配一次
        List<ScoredPoint> scored = new ArrayList<>(candidates.size());
        int ticks = 0;
        for (Point point : candidates) {
            // 被超时放弃的搜索要尽快退出，别继续占着工作线程
            if ((++ticks & 31) == 0 && Thread.currentThread().isInterrupted()) {
                return null;
            }
            double score = evaluatePlacement(game, board, scratch, point.row(), point.col(),
                    side, opponent, profile);
            if (!Double.isFinite(score)) {
                continue;
            }
            // 低难度加入噪声，使其偶尔走出次优手
            if (profile.noise() > 0) {
                score += (RANDOM.nextDouble() - 0.5) * profile.noise();
            }
            scored.add(new ScoredPoint(point, score));
        }
        if (scored.isEmpty()) {
            return null;
        }

        scored.sort(Comparator.comparingDouble(ScoredPoint::score).reversed());
        if (game.mode() == GameMode.TERRITORY) {
            refineTerritory(game, board, scratch, scored, side, opponent, profile);
        }

        double bestScore = scored.get(0).score();
        List<ScoredPoint> top;
        if (bestScore >= CRITICAL_SCORE) {
            // 关键胜负手（立即获胜/必须防守）：锁定最高分候选，任何难度都不随机掉落
            top = scored.stream().filter(p -> p.score() >= bestScore * 0.99).toList();
        } else {
            int pool = Math.min(profile.candidatePool(), scored.size());
            top = new ArrayList<>(scored.subList(0, pool));
        }
        ScoredPoint chosen = top.get(RANDOM.nextInt(top.size()));
        return new Decision(chosen.point(), chosen.score(),
                reason(game, side, chosen.score(), difficulty));
    }

    /**
     * 候选落点。
     *
     * <p>五子棋/吃子的胜负手一定贴着已有棋子，取邻域即可；目数（围棋）则要靠围空，
     * 远离棋子的空旷处也可能是好点，所以不剪枝——它的逐点开销本来就被「只精算前若干名」
     * 压住了。空盘只给中腹一小片，棋盘下满时退回全盘扫描。</p>
     */
    private static List<Point> candidates(Board board, GameMode mode) {
        if (mode == GameMode.TERRITORY) {
            return allEmpty(board);
        }
        int size = board.size();
        boolean[] taken = new boolean[size * size];
        List<Point> out = new ArrayList<>();
        boolean hasStone = false;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (board.get(r, c) == Stone.EMPTY) {
                    continue;
                }
                hasStone = true;
                collectAround(board, taken, out, r, c);
            }
        }
        if (!hasStone) {
            int mid = size / 2;
            collectAround(board, taken, out, mid, mid);
        }
        if (out.isEmpty()) {
            return allEmpty(board);
        }
        return out;
    }

    private static List<Point> allEmpty(Board board) {
        List<Point> out = new ArrayList<>();
        for (int r = 0; r < board.size(); r++) {
            for (int c = 0; c < board.size(); c++) {
                if (board.isEmpty(r, c)) {
                    out.add(new Point(r, c));
                }
            }
        }
        return out;
    }

    private static void collectAround(Board board, boolean[] taken, List<Point> out, int row, int col) {
        int size = board.size();
        for (int dr = -NEIGHBORHOOD; dr <= NEIGHBORHOOD; dr++) {
            for (int dc = -NEIGHBORHOOD; dc <= NEIGHBORHOOD; dc++) {
                int r = row + dr;
                int c = col + dc;
                if (!board.inBounds(r, c) || board.get(r, c) != Stone.EMPTY) {
                    continue;
                }
                int index = r * size + c;
                if (taken[index]) {
                    continue;
                }
                taken[index] = true;
                out.add(new Point(r, c));
            }
        }
    }

    private record ScoredPoint(Point point, double score) {
    }

    /** 每档难度的行为参数。 */
    private record DifficultyProfile(int candidatePool, double defenseWeight, double noise) {
        static DifficultyProfile of(Difficulty d) {
            return switch (d) {
                case EASY -> new DifficultyProfile(8, 0.2, 900);
                case NORMAL -> new DifficultyProfile(3, 0.6, 200);
                case MEDIUM -> new DifficultyProfile(2, 0.9, 0);
                case HARD -> new DifficultyProfile(1, 1.1, 0);
                case EXPERT -> new DifficultyProfile(1, 1.3, 0);
            };
        }
    }

    /**
     * 试算一个落点的分数。{@code scratch} 是复用的草稿棋盘，每次进来先复位，
     * 调用方不必关心它被改成什么样。
     */
    private static double evaluatePlacement(Game game, Board board, Board scratch, int r, int c,
                                            Stone side, Stone opponent, DifficultyProfile profile) {
        if (game.mode() == GameMode.GOMOKU) {
            scratch.copyFrom(board);
            scratch.place(r, c, side);
            if (GomokuRule.isWin(scratch, r, c, side)) {
                return 1_000_000.0; // 立即获胜：任何难度都不放过
            }
            double attack = lineGain(scratch, board, r, c, side);

            scratch.copyFrom(board);
            scratch.place(r, c, opponent);
            if (GomokuRule.isWin(scratch, r, c, opponent)) {
                return 900_000.0; // 必须封堵：固定分，保证低于立即获胜分
            }
            double defense = lineGain(scratch, board, r, c, opponent);
            return attack + defense * profile.defenseWeight() + centerBonus(r, c, board.size());
        }

        scratch.copyFrom(board);
        int captured = CaptureRule.placeAndCapture(scratch, r, c, side);
        if (captured < 0) {
            return Double.NEGATIVE_INFINITY; // 禁自杀
        }
        if (game.mode() == GameMode.CAPTURE && game.blackCaptures() + captured >= Game.CAPTURE_TARGET
                && side == Stone.BLACK) {
            return 1_000_000.0;
        }
        if (game.mode() == GameMode.CAPTURE && game.whiteCaptures() + captured >= Game.CAPTURE_TARGET
                && side == Stone.WHITE) {
            return 1_000_000.0;
        }
        double attack = lineGain(scratch, board, r, c, side);
        return captured * 5000.0 + attack * 0.2 + centerBonus(r, c, board.size());
    }

    /** 只在经过 (r,c) 的四条线上比较落子前后的棋形分，等价于全盘相减但便宜得多。 */
    private static double lineGain(Board after, Board before, int r, int c, Stone color) {
        return WinRateAnalyzer.linesThroughScore(after, color, r, c)
                - WinRateAnalyzer.linesThroughScore(before, color, r, c);
    }

    /**
     * 目数模式补算地域收益：地域分要 BFS 围空，只给初排前 {@link #TERRITORY_REFINE} 名算，
     * 其余候选保持「提子 + 棋形」的粗分，避免一步棋扫上百次全盘。
     */
    private static void refineTerritory(Game game, Board board, Board scratch, List<ScoredPoint> scored,
                                        Stone side, Stone opponent, DifficultyProfile profile) {
        TerritoryScorer.Score before = TerritoryScorer.score(board,
                game.blackCaptures(), game.whiteCaptures());
        int limit = Math.min(TERRITORY_REFINE, scored.size());
        List<ScoredPoint> refined = new ArrayList<>(scored.size());
        for (int i = 0; i < scored.size(); i++) {
            ScoredPoint candidate = scored.get(i);
            if (i >= limit) {
                refined.add(candidate);
                continue;
            }
            Point point = candidate.point();
            scratch.copyFrom(board);
            int captured = CaptureRule.placeAndCapture(scratch, point.row(), point.col(), side);
            if (captured < 0) {
                continue;
            }
            TerritoryScorer.Score after = TerritoryScorer.score(scratch,
                    game.blackCaptures() + (side == Stone.BLACK ? captured : 0),
                    game.whiteCaptures() + (side == Stone.WHITE ? captured : 0));
            int beforeScore = side == Stone.BLACK ? before.blackTotal() : before.whiteTotal();
            int afterScore = side == Stone.BLACK ? after.blackTotal() : after.whiteTotal();
            double territoryGain = (afterScore - beforeScore) * 5.0;
            refined.add(new ScoredPoint(point, candidate.score() + territoryGain * profile.defenseWeight()));
        }
        scored.clear();
        scored.addAll(refined);
        scored.sort(Comparator.comparingDouble(ScoredPoint::score).reversed());
    }

    /** 中心附近优先，避免 AI 总是贴边落子。 */
    private static double centerBonus(int r, int c, int size) {
        double mid = (size - 1) / 2.0;
        double distance = Math.abs(r - mid) + Math.abs(c - mid);
        return (size - distance) * 2.0;
    }

    private static String reason(Game game, Stone side, double score, Difficulty difficulty) {
        String who = side.displayName();
        if (score >= 900_000) {
            return I18n.t("ai.reason.decisive", who);
        }
        if (score >= 5000) {
            return I18n.t("ai.reason.capture", who);
        }
        return I18n.t("ai.reason.shape", who, difficulty.label(), String.format("%.0f", score));
    }
}
