package com.example.gosim.junqi;

import com.example.gosim.i18n.I18n;
import com.example.gosim.chess.PieceColor;

import java.util.*;

/**
 * 军棋对局：支持三种玩法。
 * OPEN 明棋：标准布局全可见，轮流走子吃子。
 * SETUP 布阵暗棋：双方先布阵，对对方棋子不可见，接触才翻开比较。
 * FANQI 翻棋：全部棋子背面朝上，翻到己方获得并走一步，翻到敌方则换手。
 */
public final class JunqiGame {

    public enum Mode { OPEN, SETUP, FANQI }
    public enum Phase { SETUP, PLAYING, FINISHED }

    public record MoveResult(boolean ok, String message, JunqiRules.AttackResult attack) {
        static MoveResult fail(String msg) { return new MoveResult(false, msg, null); }
        static MoveResult ok(String msg, JunqiRules.AttackResult a) { return new MoveResult(true, msg, a); }
    }

    private final Mode mode;
    private JunqiBoard board;
    private PieceColor current = PieceColor.RED;
    private Phase phase = Phase.PLAYING;
    private PieceColor winner = null;
    private int round = 0;
    private String lastAction = "";
    private final Random rnd;

    public JunqiGame(Mode mode, long seed) {
        this.mode = mode;
        this.rnd = new Random(seed);
        switch (mode) {
            case OPEN -> {
                board = JunqiSetup.standardBoard(seed);
                // 明棋：全部翻开
                for (int r = 0; r < JunqiBoard.ROWS; r++) {
                    for (int c = 0; c < JunqiBoard.COLS; c++) {
                        JunqiPiece p = board.get(r, c);
                        if (p != null) p.reveal();
                    }
                }
                phase = Phase.PLAYING;
                lastAction = I18n.t("junqi.log.openGame", current.label());
            }
            case SETUP -> {
                board = new JunqiBoard();
                phase = Phase.SETUP;
                // 自动为双方布阵（玩家可后续通过 rearrange 调整）
                JunqiSetup.apply(board, PieceColor.RED, JunqiSetup.standard(PieceColor.RED, seed));
                JunqiSetup.apply(board, PieceColor.BLACK, JunqiSetup.standard(PieceColor.BLACK, seed + 1));
                phase = Phase.PLAYING; // 自动布阵完成即进入对弈
                lastAction = I18n.t("junqi.log.setupDone", current.label());
            }
            case FANQI -> {
                board = JunqiSetup.flippedBoard(seed);
                phase = Phase.PLAYING;
                lastAction = I18n.t("junqi.log.fanqiStart", current.label());
            }
        }
    }

    public JunqiGame(Mode mode) { this(mode, System.currentTimeMillis()); }

    /** 翻棋：翻开一枚背面棋子。 */
    public MoveResult flip(int r, int c) {
        if (mode != Mode.FANQI) return MoveResult.fail(I18n.t("junqi.log.cannotFlip"));
        if (phase != Phase.PLAYING) return MoveResult.fail(I18n.t("junqi.log.notPlaying"));
        JunqiPiece p = board.get(r, c);
        if (p == null) return MoveResult.fail(I18n.t("junqi.log.noPiece"));
        if (p.revealed()) return MoveResult.fail(I18n.t("junqi.log.alreadyRevealed"));
        p.reveal();
        if (p.color() == current) {
            lastAction = I18n.t("junqi.log.flipOwn", current.label(), p.detail());
            return MoveResult.ok(lastAction, null); // 己方棋子，继续走
        } else {
            PieceColor gained = p.color();
            lastAction = I18n.t("junqi.log.flipEnemy", current.label(), p.detail(), gained.label());
            current = gained; // 换手
            round++;
            return MoveResult.ok(lastAction, null);
        }
    }

    /** 走子/吃子。 */
    public MoveResult move(int fr, int fc, int tr, int tc) {
        if (phase != Phase.PLAYING) return MoveResult.fail(I18n.t("junqi.log.notPlaying"));
        JunqiPiece p = board.get(fr, fc);
        if (p == null) return MoveResult.fail(I18n.t("junqi.log.noStartPiece"));
        if (p.color() != current) return MoveResult.fail(I18n.t("junqi.log.turn", current.label()));
        if (mode == Mode.FANQI && !p.revealed()) return MoveResult.fail(I18n.t("junqi.log.mustReveal"));
        if (!JunqiRules.canMove(p)) return MoveResult.fail(I18n.t("junqi.log.cannotMove", p.kind().label()));
        if (!JunqiRules.isLegalMove(board, fr, fc, tr, tc)) return MoveResult.fail(I18n.t("junqi.log.illegalMove"));

        JunqiPiece target = board.get(tr, tc);
        if (target == null) {
            lastAttackResult = null;
            board.remove(fr, fc);
            board.place(tr, tc, p);
            lastAction = I18n.t("junqi.log.moved", current.label(), p.kind().label(), tr, tc);
        } else {
            JunqiRules.AttackResult ar = JunqiRules.attack(p, target, tr, tc, board);
            lastAttackResult = ar;
            if (ar == JunqiRules.AttackResult.ILLEGAL) return MoveResult.fail(I18n.t("junqi.log.cannotAttack"));
            board.remove(fr, fc);
            switch (ar) {
                case ATTACKER_WINS, FLAG_CAPTURED -> board.place(tr, tc, p);
                case DEFENDER_WINS -> { /* 攻方阵亡，守方留存 */ }
                case BOTH_DIE -> board.remove(tr, tc);
                default -> { }
            }
            lastAction = I18n.t("junqi.log.attack", current.label(), p.kind().label(),
                    target.kind().label(), describeAttack(ar));
            // 暗棋模式下接触后双方翻开
            if (mode != Mode.FANQI) { p.reveal(); target.reveal(); }
        }
        // 每一步走完都要判胜负：对方可能只剩地雷和军旗，一步不吃也会输
        winner = JunqiRules.winner(board);
        if (winner != null) {
            phase = Phase.FINISHED;
        } else {
            current = current.opposite();
            round++;
        }
        JunqiRules.AttackResult reported = null;
        if (target != null) {
            // 用缓存的攻击结果（棋子已移位，不能重新判定）
            reported = lastAttackResult;
        }
        return MoveResult.ok(lastAction, reported);
    }

    /** 最近一次攻击判定结果（避免移位后重复调用）。 */
    private JunqiRules.AttackResult lastAttackResult;
    private static String describeAttack(JunqiRules.AttackResult ar) {
        return I18n.t("junqi.attack." + ar.name());
    }

    /** AI 行动：翻棋模式优先翻子，否则选一个可达的攻击/移动。 */
    public MoveResult aiAct() {
        if (phase != Phase.PLAYING) return MoveResult.fail(I18n.t("junqi.log.notPlaying"));
        int[] best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int r = 0; r < JunqiBoard.ROWS; r++) {
            for (int c = 0; c < JunqiBoard.COLS; c++) {
                JunqiPiece p = board.get(r, c);
                if (p == null || p.color() != current) continue;
                if (mode == Mode.FANQI && !p.revealed()) continue;
                for (int[] to : JunqiRules.reachable(board, r, c)) {
                    JunqiPiece t = board.get(to[0], to[1]);
                    int score = 0;
                    if (t != null && t.color() != current) {
                        JunqiRules.AttackResult ar = JunqiRules.attack(p, t, to[0], to[1], board);
                        if (ar == JunqiRules.AttackResult.ILLEGAL) continue;  // 行营里的子吃不得
                        score = switch (ar) {
                            case FLAG_CAPTURED -> 1000;
                            case ATTACKER_WINS -> 100 + p.kind().rank() - t.kind().rank();
                            case BOTH_DIE -> t.kind().rank() >= 8 ? 50 : -10;
                            case DEFENDER_WINS -> -100;
                            default -> -1000;
                        };
                    } else {
                        score = rnd.nextInt(5); // 随机移动
                    }
                    if (score > bestScore) { bestScore = score; best = new int[]{r, c, to[0], to[1]}; }
                }
            }
        }
        if (best != null) {
            MoveResult result = move(best[0], best[1], best[2], best[3]);
            if (result.ok()) return result;
        }
        // 无子可动：翻棋模式翻一枚背面棋子
        if (mode == Mode.FANQI) {
            List<int[]> hidden = hiddenCells();
            if (!hidden.isEmpty()) {
                int[] pick = hidden.get(rnd.nextInt(hidden.size()));
                return flip(pick[0], pick[1]);
            }
        }
        // 真的一步都走不了：按规则判负，别让「AI 行动」空转下去
        settleIfStuck();
        return MoveResult.fail(I18n.t("junqi.log.noAction"));
    }

    /**
     * 当前方一步都走不了（无子可动、翻棋模式下也没有可翻的牌）就直接判负。
     *
     * <p>军棋的胜负条件之一就是「无子可动」。少这一步检查，玩家/AI 会面对一个
     * 谁也动不了的棋盘：按钮点不动、日志没有新行，看着像卡死。</p>
     *
     * @return 是否判出了结果
     */
    public boolean settleIfStuck() {
        if (phase != Phase.PLAYING || hasAnyAction()) {
            return false;
        }
        PieceColor decided = JunqiRules.winner(board);
        if (decided == null) {
            return false;
        }
        winner = decided;
        phase = Phase.FINISHED;
        lastAction = I18n.t("junqi.log.stuck", decided.label());
        return true;
    }

    /** 当前方是否还有可执行的行动（走子，或翻棋模式下翻牌）。 */
    private boolean hasAnyAction() {
        if (mode == Mode.FANQI && !hiddenCells().isEmpty()) {
            return true;
        }
        return JunqiRules.canAct(board, current);
    }

    /** 还扣着的棋子坐标。 */
    private List<int[]> hiddenCells() {
        List<int[]> hidden = new ArrayList<>();
        for (int r = 0; r < JunqiBoard.ROWS; r++) {
            for (int c = 0; c < JunqiBoard.COLS; c++) {
                JunqiPiece p = board.get(r, c);
                if (p != null && !p.revealed()) hidden.add(new int[]{r, c});
            }
        }
        return hidden;
    }

    /** 翻棋模式 AI 的翻子动作（当轮到 AI 且想翻）。 */
    public MoveResult aiFlip() {
        List<int[]> hidden = hiddenCells();
        if (hidden.isEmpty()) return MoveResult.fail(I18n.t("junqi.log.noHidden"));
        int[] pick = hidden.get(rnd.nextInt(hidden.size()));
        return flip(pick[0], pick[1]);
    }

    /** UI 视角：某位置棋子是否应对 player 隐藏。 */
    public boolean hiddenFor(int r, int c, PieceColor viewer) {
        JunqiPiece p = board.get(r, c);
        if (p == null) return false;
        if (mode == Mode.FANQI) return !p.revealed();
        if (mode == Mode.SETUP) return p.color() != viewer && !p.revealed();
        return false;
    }

    public Mode mode() { return mode; }
    public JunqiBoard board() { return board; }
    public PieceColor current() { return current; }
    public Phase phase() { return phase; }
    public PieceColor winner() { return winner; }
    public int round() { return round; }
    public String lastAction() { return lastAction; }
    public boolean isPlayerTurn(PieceColor player) { return phase == Phase.PLAYING && current == player; }
}
