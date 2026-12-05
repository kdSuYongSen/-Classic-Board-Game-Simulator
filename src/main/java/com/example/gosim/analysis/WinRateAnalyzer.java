package com.example.gosim.analysis;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.core.Game;
import com.example.gosim.model.Board;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.Move;
import com.example.gosim.model.Stone;
import com.example.gosim.rules.CaptureRule;
import com.example.gosim.rules.TerritoryScorer;

/**
 * 胜率分析工具：用局面启发式评分映射到 0-100 胜率。
 * 纯静态评估，不调用任何搜索引擎，适合实时显示。
 */
public final class WinRateAnalyzer {

    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private WinRateAnalyzer() {
    }

    public record AnalysisResult(double blackRate, double whiteRate, String detail, String suggestion) {
    }

    public static AnalysisResult analyze(Game game) {
        double raw = evaluate(game);
        double blackRate = 100.0 / (1.0 + Math.exp(-raw / 80.0));
        blackRate = Math.round(blackRate * 10.0) / 10.0;
        double whiteRate = Math.round((100.0 - blackRate) * 10.0) / 10.0;
        return new AnalysisResult(blackRate, whiteRate, describe(game, raw), suggest(game));
    }

    /** 正值黑优，负值白优。 */
    private static double evaluate(Game game) {
        Board board = game.board();
        double firstMoveBonus = game.currentPlayer() == Stone.BLACK ? 15.0 : -15.0;
        return switch (game.mode()) {
            case GOMOKU -> shapeScore(board, Stone.BLACK) - shapeScore(board, Stone.WHITE) + firstMoveBonus;
            case CAPTURE -> (game.blackCaptures() - game.whiteCaptures()) * 150.0
                    + (board.count(Stone.BLACK) - board.count(Stone.WHITE)) * 8.0 + firstMoveBonus;
            case TERRITORY -> game.currentScore().margin() * 10.0 + firstMoveBonus;
        };
    }

    /** 扫描所有方向的连续同色段，按活四/眠三等形状累加权重。供 AI 决策复用。 */
    public static double shapeScore(Board board, Stone color) {
        double total = 0;
        int size = board.size();
        for (int[] dir : DIRECTIONS) {
            int dr = dir[0];
            int dc = dir[1];
            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    if (board.get(r, c) != color) {
                        continue;
                    }
                    int prevRow = r - dr;
                    int prevCol = c - dc;
                    if (board.inBounds(prevRow, prevCol) && board.get(prevRow, prevCol) == color) {
                        continue; // 只从连续段的起点计一次
                    }
                    int length = 0;
                    int endRow = r;
                    int endCol = c;
                    while (board.inBounds(endRow, endCol) && board.get(endRow, endCol) == color) {
                        length++;
                        endRow += dr;
                        endCol += dc;
                    }
                    boolean frontOpen = !board.inBounds(prevRow, prevCol)
                            || board.get(prevRow, prevCol) == Stone.EMPTY;
                    boolean backOpen = !board.inBounds(endRow, endCol)
                            || board.get(endRow, endCol) == Stone.EMPTY;
                    int open = (frontOpen ? 1 : 0) + (backOpen ? 1 : 0);
                    total += shapeValue(length, open);
                }
            }
        }
        return total;
    }

    /**
     * 只累加「经过某个交叉点」的四条线上的棋形分值。
     *
     * <p>在 (row,col) 落一子只可能改变经过它的这四条线，别处的连续段前后完全一样、
     * 相减时自然抵消。所以「落子后 - 落子前」用这个函数算，与全盘
     * {@link #shapeScore} 相减的结果完全相等，却只要扫 4 条线——AI 逐点试算时
     * 这一步是最大的热点。</p>
     */
    public static double linesThroughScore(Board board, Stone color, int row, int col) {
        double total = 0;
        for (int[] dir : DIRECTIONS) {
            int dr = dir[0];
            int dc = dir[1];
            int r = row;
            int c = col;
            while (board.inBounds(r - dr, c - dc)) {   // 退到这条线的线头，保证从段首开始数
                r -= dr;
                c -= dc;
            }
            while (board.inBounds(r, c)) {
                if (board.get(r, c) != color) {
                    r += dr;
                    c += dc;
                    continue;
                }
                int prevRow = r - dr;
                int prevCol = c - dc;
                if (board.inBounds(prevRow, prevCol) && board.get(prevRow, prevCol) == color) {
                    r += dr;      // 已在连续段中间，等段首那次统一结算
                    c += dc;
                    continue;
                }
                int length = 0;
                while (board.inBounds(r, c) && board.get(r, c) == color) {
                    length++;
                    r += dr;
                    c += dc;
                }
                boolean frontOpen = !board.inBounds(prevRow, prevCol)
                        || board.get(prevRow, prevCol) == Stone.EMPTY;
                boolean backOpen = !board.inBounds(r, c) || board.get(r, c) == Stone.EMPTY;
                total += shapeValue(length, (frontOpen ? 1 : 0) + (backOpen ? 1 : 0));
            }
        }
        return total;
    }

    private static double shapeValue(int length, int open) {
        if (length >= 5) {
            return 100000;
        }
        return switch (length) {
            case 4 -> open == 2 ? 12000 : open == 1 ? 1200 : 0;
            case 3 -> open == 2 ? 1500 : open == 1 ? 150 : 0;
            case 2 -> open == 2 ? 180 : open == 1 ? 18 : 0;
            case 1 -> 3;
            default -> 0;
        };
    }

    private static String describe(Game game, double raw) {
        String situation;
        if (raw > 2000) {
            situation = t("analysis.situation.blackStrong");
        } else if (raw > 200) {
            situation = t("analysis.situation.blackSlight");
        } else if (raw < -2000) {
            situation = t("analysis.situation.whiteStrong");
        } else if (raw < -200) {
            situation = t("analysis.situation.whiteSlight");
        } else {
            situation = t("analysis.situation.even");
        }

        String detail = switch (game.mode()) {
            case GOMOKU -> t("analysis.detail.gomoku",
                    String.format("%.0f", shapeScore(game.board(), Stone.BLACK)),
                    String.format("%.0f", shapeScore(game.board(), Stone.WHITE)));
            case CAPTURE -> t("analysis.detail.capture",
                    game.blackCaptures(), game.whiteCaptures(), Game.CAPTURE_TARGET);
            case TERRITORY -> {
                TerritoryScorer.Score score = game.currentScore();
                yield t("analysis.detail.territory", score.blackTotal(), score.whiteTotal());
            }
        };
        return situation + t("analysis.sep") + detail;
    }

    private static String suggest(Game game) {
        if (game.status() != Game.Status.ONGOING) {
            return t("analysis.finished");
        }
        Stone player = game.currentPlayer();
        Board board = game.board();

        if (game.mode() == GameMode.GOMOKU) {
            double before = shapeScore(board, player);
            double best = -1;
            Move bestMove = null;
            for (int r = 0; r < board.size(); r++) {
                for (int c = 0; c < board.size(); c++) {
                    if (!board.isEmpty(r, c)) {
                        continue;
                    }
                    board.place(r, c, player);
                    double gain = shapeScore(board, player) - before;
                    board.remove(r, c);
                    if (gain > best) {
                        best = gain;
                        bestMove = new Move(r, c, player);
                    }
                }
            }
            if (bestMove == null) {
                return t("analysis.boardFull");
            }
            return best > 1000 ? t("analysis.suggest.strong", bestMove.notation())
                    : t("analysis.suggest.consider", bestMove.notation());
        }

        if (game.mode() == GameMode.CAPTURE || game.mode() == GameMode.TERRITORY) {
            int bestCapture = 0;
            Move bestMove = null;
            for (int r = 0; r < board.size(); r++) {
                for (int c = 0; c < board.size(); c++) {
                    if (!board.isEmpty(r, c)) {
                        continue;
                    }
                    Board trial = board.copy();
                    int captured = CaptureRule.placeAndCapture(trial, r, c, player);
                    if (captured > bestCapture) {
                        bestCapture = captured;
                        bestMove = new Move(r, c, player);
                    }
                }
            }
            if (bestCapture > 0 && bestMove != null) {
                return t("analysis.suggest.capture", bestMove.notation(), bestCapture);
            }
            return t(game.mode() == GameMode.CAPTURE
                    ? "analysis.suggest.noCapture" : "analysis.suggest.edge");
        }
        return t("analysis.suggest.continue");
    }
}
