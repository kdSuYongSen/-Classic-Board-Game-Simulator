package com.example.gosim.checkers;

import com.example.gosim.i18n.I18n;
import com.example.gosim.chess.PieceColor;

import java.util.*;

/**
 * 国际跳棋（荷兰规则简化版）：10×10 棋盘，深色格可用，每方 20 子。
 * 兵斜走一步前进、斜吃（可进可退）；到底线升王；王斜走任意距离、远程吃。
 * 强制吃子（必须吃，且吃最多子）；无子或无合法走法者负。
 */
public final class InternationalCheckersGame {

    public static final int SIZE = 10;
    /** 四条斜线方向。 */
    private static final int[][] DIAG = {{-1,-1},{-1,1},{1,-1},{1,1}};

    /** 一枚棋子：颜色 + 是否王。 */
    public record Piece(PieceColor color, boolean king) { }

    /** 被吃格坐标（record 保证值相等，使 Move.equals 可用）。 */
    public record Captured(int r, int c) { }

    /** 一步走法：起点、终点、被吃的格子列表。 */
    public record Move(int fr, int fc, int tr, int tc, List<Captured> captured) { }

    private final Piece[][] board = new Piece[SIZE][SIZE];
    private PieceColor current = PieceColor.RED;
    private PieceColor winner = null;
    private int round = 0;
    private String lastAction = I18n.t("checkers.log.start", current.label());
    private final Random rnd;

    public InternationalCheckersGame(long seed) {
        this.rnd = new Random(seed);
        setup();
    }

    public InternationalCheckersGame() { this(System.currentTimeMillis()); }

    private void setup() {
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) board[r][c] = null;
        }
        // 红方在前 4 行深色格 (r+c 为奇数)，黑方后 4 行
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < SIZE; c++) {
                if ((r + c) % 2 == 1) board[r][c] = new Piece(PieceColor.RED, false);
            }
        }
        for (int r = SIZE - 4; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if ((r + c) % 2 == 1) board[r][c] = new Piece(PieceColor.BLACK, false);
            }
        }
    }

    public void reset() {
        setup();
        current = PieceColor.RED;
        winner = null;
        round = 0;
        lastAction = I18n.t("checkers.log.newGame", current.label());
    }

    /** 深色格（可落子格）。 */
    public static boolean playable(int r, int c) {
        return r >= 0 && r < SIZE && c >= 0 && c < SIZE && (r + c) % 2 == 1;
    }

    public Piece at(int r, int c) {
        return r >= 0 && r < SIZE && c >= 0 && c < SIZE ? board[r][c] : null;
    }

    /** 兵的前进方向：红方 +1（向下），黑方 -1。 */
    private int forward(PieceColor color) { return color == PieceColor.RED ? 1 : -1; }

    private boolean canStep(Piece p, PieceColor color, int dr, int dc) {
        if (p.king()) return true; // 王前后都可走
        return dr == forward(color); // 兵只能前进
    }

    /**
     * 从 (r,c) 出发的所有吃子走法（含连跳）。
     * <p>王是「远程吃」：沿斜线找到第一枚敌子，其后的任意空格都可以落脚；
     * 兵必须贴身吃，跳过去紧邻一格。</p>
     */
    private List<Move> captureMovesFrom(int r, int c) {
        Piece p = board[r][c];
        List<Move> results = new ArrayList<>();
        for (int[] t : captureTargets(board, r, c, p)) {
            List<Captured> captured = new ArrayList<>();
            captured.add(new Captured(t[0], t[1]));
            Piece[][] temp = copyBoard();
            temp[r][c] = null;
            temp[t[0]][t[1]] = null;
            temp[t[2]][t[3]] = p;
            exploreCaptures(temp, t[2], t[3], p, captured, results);
        }
        return results;
    }

    /**
     * 在某一格上能吃的目标，返回 {被吃行, 被吃列, 落点行, 落点列}。
     * <p>王每一段可落多格（远程），兵只能紧贴落一格。</p>
     */
    private List<int[]> captureTargets(Piece[][] grid, int r, int c, Piece p) {
        List<int[]> out = new ArrayList<>();
        for (int[] d : DIAG) {
            int step = 1;
            while (true) {
                int mr = r + d[0] * step, mc = c + d[1] * step;
                if (!playable(mr, mc)) break;
                Piece victim = grid[mr][mc];
                if (victim == null) {
                    step++;
                    continue;
                }
                if (victim.color() == p.color()) break;      // 己方棋子挡住去路
                if (!p.king()) {
                    if (step != 1) break;                    // 兵只能吃贴身那一枚
                    int lr = r + d[0] * 2, lc = c + d[1] * 2;
                    if (playable(lr, lc) && grid[lr][lc] == null) {
                        out.add(new int[]{mr, mc, lr, lc});
                    }
                    break;
                }
                int lr = mr + d[0], lc = mc + d[1];
                while (playable(lr, lc) && grid[lr][lc] == null) {
                    out.add(new int[]{mr, mc, lr, lc});
                    lr += d[0];
                    lc += d[1];
                }
                break;
            }
        }
        return out;
    }

    /** 递归连跳：能继续吃就必须继续，吃不动了才把这条路线记成一着。 */
    private void exploreCaptures(Piece[][] temp, int r, int c, Piece p,
                                 List<Captured> captured, List<Move> results) {
        List<int[]> targets = captureTargets(temp, r, c, p);
        if (targets.isEmpty()) {
            results.add(new Move(-1, -1, r, c, List.copyOf(captured)));
            return;
        }
        for (int[] t : targets) {
            Piece[][] next = copyOf(temp);
            next[r][c] = null;
            next[t[0]][t[1]] = null;
            next[t[2]][t[3]] = p;
            List<Captured> cap = new ArrayList<>(captured);
            cap.add(new Captured(t[0], t[1]));
            exploreCaptures(next, t[2], t[3], p, cap, results);
        }
    }

    /** 普通走法（无吃子时）。 */
    private List<Move> simpleMovesFrom(int r, int c) {
        Piece p = board[r][c];
        List<Move> out = new ArrayList<>();
        for (int[] d : DIAG) {
            if (!canStep(p, p.color(), d[0], d[1])) continue;
            if (p.king()) {
                // 王沿斜线走到任意空格
                int step = 1;
                while (true) {
                    int nr = r + d[0] * step, nc = c + d[1] * step;
                    if (!playable(nr, nc) || board[nr][nc] != null) break;
                    out.add(new Move(r, c, nr, nc, List.of()));
                    step++;
                }
            } else {
                int nr = r + d[0], nc = c + d[1];
                if (playable(nr, nc) && board[nr][nc] == null) {
                    out.add(new Move(r, c, nr, nc, List.of()));
                }
            }
        }
        return out;
    }

    /** 当前方所有合法走法（强制吃子：有吃子时只返回吃子走法，且吃最多）。 */
    public List<Move> legalMoves() {
        List<Move> captures = new ArrayList<>();
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                Piece p = board[r][c];
                if (p == null || p.color() != current) continue;
                for (Move m : captureMovesFrom(r, c)) {
                    captures.add(new Move(r, c, m.tr(), m.tc(), m.captured()));
                }
            }
        }
        if (!captures.isEmpty()) {
            int max = captures.stream().mapToInt(m -> m.captured().size()).max().orElse(0);
            return captures.stream().filter(m -> m.captured().size() == max).toList();
        }
        List<Move> simple = new ArrayList<>();
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                Piece p = board[r][c];
                if (p == null || p.color() != current) continue;
                simple.addAll(simpleMovesFrom(r, c));
            }
        }
        return simple;
    }

    /** 执行一步走法。 */
    public boolean play(Move m) {
        if (winner != null) return false;
        if (!legalMoves().contains(m)) return false;
        Piece p = board[m.fr()][m.fc()];
        board[m.fr()][m.fc()] = null;
        for (Captured cap : m.captured()) {
            board[cap.r()][cap.c()] = null;
        }
        board[m.tr()][m.tc()] = p;
        boolean promoted = false;
        if (!p.king()) {
            int lastRow = p.color() == PieceColor.RED ? SIZE - 1 : 0;
            if (m.tr() == lastRow) {
                board[m.tr()][m.tc()] = new Piece(p.color(), true);
                promoted = true;
            }
        }
        lastAction = I18n.t(m.captured().isEmpty() ? "checkers.log.move" : "checkers.log.capture",
                p.color().label(), m.captured().size())
                + (promoted ? I18n.t("checkers.log.promote") : "");
        if (checkWin()) {
            winner = current;
            lastAction += I18n.t("checkers.log.win", current.label());
        } else {
            current = current.opposite();
            if (current == PieceColor.RED) round++;
        }
        return true;
    }

    /** 胜负：对方无子或无合法走法。 */
    private boolean checkWin() {
        int opponentCount = 0;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                Piece p = board[r][c];
                if (p != null && p.color() == current.opposite()) opponentCount++;
            }
        }
        if (opponentCount == 0) return true;
        // 对手是否有走法：临时切换 current 检查
        PieceColor saved = current;
        current = current.opposite();
        boolean hasMove = !legalMoves().isEmpty();
        current = saved;
        return !hasMove;
    }

    /** AI：优先吃最多、其次升王、否则随机。 */
    public boolean aiAct() {
        if (winner != null) return false;
        List<Move> moves = new ArrayList<>(legalMoves());
        if (moves.isEmpty()) return false;
        moves.sort((a, b) -> {
            int cmp = Integer.compare(b.captured().size(), a.captured().size());
            if (cmp != 0) return cmp;
            // 靠近对方底线（升王）
            int advA = current == PieceColor.RED ? a.tr() : (SIZE - 1 - a.tr());
            int advB = current == PieceColor.RED ? b.tr() : (SIZE - 1 - b.tr());
            cmp = Integer.compare(advB, advA);
            if (cmp != 0) return cmp;
            // 确定性 tie-break（不可用随机，否则违反 comparator 契约）
            cmp = Integer.compare(a.tr(), b.tr());
            if (cmp != 0) return cmp;
            return Integer.compare(a.tc(), b.tc());
        });
        return play(moves.get(0));
    }

    private Piece[][] copyBoard() { return copyOf(board); }
    private Piece[][] copyOf(Piece[][] src) {
        Piece[][] out = new Piece[SIZE][SIZE];
        for (int r = 0; r < SIZE; r++) System.arraycopy(src[r], 0, out[r], 0, SIZE);
        return out;
    }

    public PieceColor current() { return current; }
    public PieceColor winner() { return winner; }
    public int round() { return round; }
    public String lastAction() { return lastAction; }
    public boolean isFinished() { return winner != null; }
    public boolean isPlayerTurn(PieceColor player) { return current == player && winner == null; }

    /** 某方棋子数。 */
    public int count(PieceColor color) {
        int n = 0;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                Piece p = board[r][c];
                if (p != null && p.color() == color) n++;
            }
        }
        return n;
    }
}
