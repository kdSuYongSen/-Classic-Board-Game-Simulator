package com.example.gosim.checkers;

import com.example.gosim.i18n.I18n;
import com.example.gosim.chess.PieceColor;

import java.util.*;

/**
 * 中国跳棋（双人）：红方家0(+x)→目标家3，黑方家3→目标家0。
 * 每方 10 子；可走相邻空格一步，或跳过相邻任意棋子到其后空格（支持连跳，一步到位）。
 * 先把自己 10 子全部移入对面家者胜。
 */
public final class ChineseCheckersGame {

    /** 一步走法：起点 + 终点（可能经过多跳）。 */
    public record Move(HexBoard.Cell from, HexBoard.Cell to) { }

    private final Map<HexBoard.Cell, PieceColor> pieces = new HashMap<>();
    private PieceColor current = PieceColor.RED;
    private PieceColor winner = null;
    private int round = 0;
    private String lastAction = I18n.t("checkers.log.start", current.label());
    private final Random rnd;
    private final int homeOfRed, homeOfBlack;

    public ChineseCheckersGame(long seed) {
        this.rnd = new Random(seed);
        this.homeOfRed = 0;
        this.homeOfBlack = 3;
        setupPieces();
    }

    public ChineseCheckersGame() { this(System.currentTimeMillis()); }

    private void setupPieces() {
        pieces.clear();
        for (HexBoard.Cell c : HexBoard.home(homeOfRed)) pieces.put(c, PieceColor.RED);
        for (HexBoard.Cell c : HexBoard.home(homeOfBlack)) pieces.put(c, PieceColor.BLACK);
    }

    public void reset() {
        setupPieces();
        current = PieceColor.RED;
        winner = null;
        round = 0;
        lastAction = I18n.t("checkers.log.newGame", current.label());
    }

    /** 目标家编号。 */
    public int targetHome(PieceColor color) {
        return HexBoard.oppositeHome(homeFor(color));
    }

    private int homeFor(PieceColor color) {
        return color == PieceColor.RED ? homeOfRed : homeOfBlack;
    }

    /** 某格棋子的颜色，无子返回 null。 */
    public PieceColor pieceAt(HexBoard.Cell c) { return pieces.get(c); }

    public Map<HexBoard.Cell, PieceColor> pieces() { return Map.copyOf(pieces); }

    /** 相邻空格（走一步的落点）。 */
    private Set<HexBoard.Cell> stepTargets(HexBoard.Cell from) {
        Set<HexBoard.Cell> out = new LinkedHashSet<>();
        for (int d = 0; d < 6; d++) {
            HexBoard.Cell adj = HexBoard.neighbor(from, d);
            if (HexBoard.onBoard(adj) && !pieces.containsKey(adj)) out.add(adj);
        }
        return out;
    }

    /** 跳过相邻一枚棋子后的落点（连跳的每一跳）。 */
    private Set<HexBoard.Cell> jumpTargets(HexBoard.Cell from) {
        Set<HexBoard.Cell> out = new LinkedHashSet<>();
        for (int d = 0; d < 6; d++) {
            HexBoard.Cell adj = HexBoard.neighbor(from, d);
            if (!HexBoard.onBoard(adj) || !pieces.containsKey(adj)) continue;
            HexBoard.Cell beyond = HexBoard.jumpTarget(from, d);
            if (HexBoard.onBoard(beyond) && !pieces.containsKey(beyond)) out.add(beyond);
        }
        return out;
    }

    /**
     * 从 from 出发的所有最终落点（含连跳，一步到位）。
     *
     * <p>一回合只有两种走法：走一格，或者连跳若干次。**跳完不能再走一格**，
     * 所以单步只在起点这一层出现，连跳的 BFS 里只允许继续跳。</p>
     */
    public List<HexBoard.Cell> reachable(HexBoard.Cell from) {
        if (pieces.get(from) != current) return List.of();
        List<HexBoard.Cell> results = new ArrayList<>(stepTargets(from));
        Set<HexBoard.Cell> visited = new HashSet<>();
        Deque<HexBoard.Cell> queue = new ArrayDeque<>();
        visited.add(from);
        for (HexBoard.Cell first : jumpTargets(from)) {
            if (visited.add(first)) {
                results.add(first);
                queue.add(first);
            }
        }
        // 之后每一跳都必须继续跳
        while (!queue.isEmpty()) {
            HexBoard.Cell pos = queue.poll();
            for (HexBoard.Cell next : jumpTargets(pos)) {
                if (!visited.add(next)) continue;
                results.add(next);
                queue.add(next);
            }
        }
        return results;
    }

    /** 执行走子。 */
    public boolean move(HexBoard.Cell from, HexBoard.Cell to) {
        if (winner != null) return false;
        PieceColor p = pieces.get(from);
        if (p == null || p != current) return false;
        if (!reachable(from).contains(to)) return false;
        pieces.remove(from);
        pieces.put(to, p);

        int steps = HexBoard.distance(from, to);
        String fromCell = "(" + from.q() + "," + from.r() + ")";
        String toCell = "(" + to.q() + "," + to.r() + ")";
        lastAction = steps == 1
                ? I18n.t("checkers.log.step", p.label(), fromCell, toCell)
                : I18n.t("checkers.log.jump", p.label(), steps, fromCell, toCell);
        // 胜负：全部 10 子进入目标家
        if (checkWin(p)) {
            winner = p;
            lastAction += I18n.t("checkers.log.win", p.label());
        } else {
            current = current.opposite();
            if (current == PieceColor.RED) round++;
            // 回合上限：避免 AI 贪心卡死导致对局无法结束，按进度判胜
            if (round >= 80) {
                int rp = progress(PieceColor.RED), bp = progress(PieceColor.BLACK);
                winner = rp >= bp ? PieceColor.RED : PieceColor.BLACK;
                lastAction += I18n.t("checkers.log.limit", winner.label());
            }
        }
        return true;
    }

    /** 是否所有 10 子都在该方目标家。 */
    private boolean checkWin(PieceColor color) {
        int target = targetHome(color);
        int count = 0;
        for (Map.Entry<HexBoard.Cell, PieceColor> e : pieces.entrySet()) {
            if (e.getValue() == color && HexBoard.inHome(e.getKey(), target)) count++;
        }
        return count == 10;
    }

    /** 某方在其目标家中的棋子数（用于进度显示）。 */
    public int progress(PieceColor color) {
        int target = targetHome(color);
        int count = 0;
        for (Map.Entry<HexBoard.Cell, PieceColor> e : pieces.entrySet()) {
            if (e.getValue() == color && HexBoard.inHome(e.getKey(), target)) count++;
        }
        return count;
    }

    /** AI 行动：启发式选进度增益最大的走法。 */
    public boolean aiAct() {
        if (winner != null) return false;
        List<Move> candidates = new ArrayList<>();
        for (Map.Entry<HexBoard.Cell, PieceColor> e : pieces.entrySet()) {
            if (e.getValue() != current) continue;
            for (HexBoard.Cell to : reachable(e.getKey())) {
                candidates.add(new Move(e.getKey(), to));
            }
        }
        if (candidates.isEmpty()) return false;
        // 评估：优先进入目标家、靠近目标家、连跳优先
        int target = targetHome(current);
        candidates.sort((a, b) -> {
            int scoreA = moveScore(a, target);
            int scoreB = moveScore(b, target);
            int cmp = Integer.compare(scoreB, scoreA);
            if (cmp != 0) return cmp;
            // 确定性 tie-break（不可用随机，否则违反 comparator 传递性导致 TimSort 异常）
            cmp = Integer.compare(a.to().q(), b.to().q());
            if (cmp != 0) return cmp;
            return Integer.compare(a.to().r(), b.to().r());
        });
        Move best = candidates.get(0);
        return move(best.from(), best.to());
    }

    private int moveScore(Move m, int target) {
        // 到目标家的最小距离（家内为 0）
        int before = minDistToHome(m.from(), target);
        int after = minDistToHome(m.to(), target);
        int score = (before - after) * 2;              // 距离减少越多越好
        if (HexBoard.inHome(m.to(), target)) score += 6;   // 进家加分
        if (HexBoard.inHome(m.from(), target) && !HexBoard.inHome(m.to(), target)) score -= 12; // 别出家
        score += HexBoard.distance(m.from(), m.to()) >= 2 ? 1 : 0;
        return score;
    }

    /** 格子到目标家的最小六角距离（在家内返回 0）。 */
    private int minDistToHome(HexBoard.Cell c, int home) {
        if (HexBoard.inHome(c, home)) return 0;
        int best = Integer.MAX_VALUE;
        for (HexBoard.Cell h : HexBoard.home(home)) {
            best = Math.min(best, HexBoard.distance(c, h));
        }
        return best;
    }

    /** 家的中心格（取该家所有格的平均，四舍五入到最近格）。 */
    private HexBoard.Cell homeCenter(int home) {
        int sq = 0, sr = 0;
        for (HexBoard.Cell c : HexBoard.home(home)) { sq += c.q(); sr += c.r(); }
        int n = 10;
        double aq = (double) sq / n, ar = (double) sr / n;
        HexBoard.Cell best = null;
        double bestD = Double.MAX_VALUE;
        for (HexBoard.Cell c : HexBoard.home(home)) {
            double d = (c.q() - aq) * (c.q() - aq) + (c.r() - ar) * (c.r() - ar);
            if (d < bestD) { bestD = d; best = c; }
        }
        return best;
    }

    public PieceColor current() { return current; }
    public PieceColor winner() { return winner; }
    public int round() { return round; }
    public String lastAction() { return lastAction; }
    public boolean isFinished() { return winner != null; }
    public boolean isPlayerTurn(PieceColor player) { return current == player && winner == null; }
}
