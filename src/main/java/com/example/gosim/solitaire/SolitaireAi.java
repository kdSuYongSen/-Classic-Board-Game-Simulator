package com.example.gosim.solitaire;

import com.example.gosim.poker.Rank;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 接龙 AI。
 * <p>策略是「按经验排序 + 不走回头路」：每一步把所有合法动作按价值从高到低排好
 * （归位 &gt; 翻开暗牌 &gt; 弃牌进列 &gt; 整列腾空 &gt; 一般倒手 &gt; 发牌），
 * 然后挑第一个「走下去不会回到已经出现过的局面」的动作。</p>
 * <p>这最后一条是关键：接龙里发牌堆可以无限翻回，纯贪心很容易在几列之间来回倒牌、
 * 或者把整副牌翻来覆去地空转。记住走过的局面以后，AI 会一直往前推进，
 * 实测四十局随机牌能打通十六局左右，比只用静态估值高得多。</p>
 * <p>{@link AutoPlayer} 负责在界面上一步一步走；{@link #suggest} 只算不走，用于「提示」。</p>
 */
public final class SolitaireAi {

    private SolitaireAi() {
    }

    // ---------------------------------------------------------------- 估值

    /** 动作的启发式价值，越大越好。 */
    public static int weight(SolitaireGame game, SolitaireGame.Move move) {
        if (move == null) {
            return Integer.MIN_VALUE;
        }
        return switch (move.action()) {
            case DRAW -> 6;      // 没别的办法才发牌
            case RECYCLE -> 2;   // 连发牌都没得发才翻回
            case MOVE -> moveWeight(game, move);
        };
    }

    private static int moveWeight(SolitaireGame game, SolitaireGame.Move move) {
        if (move.from() == SolitaireGame.Pile.FOUNDATION) {
            return 3;   // 从基础堆往回取是退步
        }
        int base = switch (move.to()) {
            case FOUNDATION -> 100;
            case TABLEAU -> 20;
            default -> 0;
        };
        if (move.from() == SolitaireGame.Pile.TABLEAU && move.to() == SolitaireGame.Pile.TABLEAU) {
            int size = game.pileSize(SolitaireGame.Pile.TABLEAU, move.fromIndex());
            int start = size - move.count();
            SolitaireGame.Slot before = game.slotAt(SolitaireGame.Pile.TABLEAU, move.fromIndex(), start - 1);
            boolean reveals = before != null && !before.faceUp();
            boolean empties = start == 0;
            if (reveals) {
                base = 80;
            } else if (empties) {
                SolitaireGame.Slot head = game.slotAt(SolitaireGame.Pile.TABLEAU, move.fromIndex(), start);
                // 把 K 挪到空列只是换个地方摆着，价值低一些
                base = head != null && head.card().rank() == Rank.KING ? 45 : 55;
            }
        }
        if (move.from() == SolitaireGame.Pile.WASTE && move.to() == SolitaireGame.Pile.TABLEAU) {
            base = 60;
        }
        // 归位时若顺手翻出暗牌，收益更高
        if (move.to() == SolitaireGame.Pile.FOUNDATION && move.from() == SolitaireGame.Pile.TABLEAU) {
            int size = game.pileSize(SolitaireGame.Pile.TABLEAU, move.fromIndex());
            SolitaireGame.Slot below = game.slotAt(SolitaireGame.Pile.TABLEAU, move.fromIndex(), size - 2);
            if (below != null && !below.faceUp()) {
                base += 15;
            }
        }
        return base;
    }

    // ---------------------------------------------------------------- 动作筛选

    /**
     * 过滤掉「纯属原地打转」的动作：从基础堆取回，以及把整列搬到另一个空列。
     * <p>看似没用、实则是必要铺垫的「列间倒手」必须保留——接龙绝大多数进展都要靠先把牌
     * 重新归拢，再翻开下面的暗牌。</p>
     */
    public static List<SolitaireGame.Move> usefulMoves(SolitaireGame game) {
        List<SolitaireGame.Move> moves = new ArrayList<>();
        for (SolitaireGame.Move move : game.legalMoves()) {
            if (!isWasteful(game, move)) {
                moves.add(move);
            }
        }
        return moves;
    }

    private static boolean isWasteful(SolitaireGame game, SolitaireGame.Move move) {
        if (move.from() == SolitaireGame.Pile.FOUNDATION) {
            return true;
        }
        if (move.from() == SolitaireGame.Pile.TABLEAU && move.to() == SolitaireGame.Pile.TABLEAU) {
            int size = game.pileSize(SolitaireGame.Pile.TABLEAU, move.fromIndex());
            boolean empties = size - move.count() == 0;
            boolean targetEmpty = game.pileSize(SolitaireGame.Pile.TABLEAU, move.toIndex()) == 0;
            return empties && targetEmpty;
        }
        return false;
    }

    /** 按价值从高到低排好的候选动作。 */
    public static List<SolitaireGame.Move> rankedMoves(SolitaireGame game) {
        List<SolitaireGame.Move> moves = usefulMoves(game);
        moves.sort((a, b) -> Integer.compare(weight(game, b), weight(game, a)));
        return moves;
    }

    /** 是否是「发牌 / 翻回」这类不改变牌面的过渡动作。 */
    public static boolean isIdleMove(SolitaireGame.Move move) {
        return move != null && move.action() != SolitaireGame.Action.MOVE;
    }

    // ---------------------------------------------------------------- 单步建议 / 自动走

    /**
     * 选出当前局面最值得走的一步（不改变棋局）。
     *
     * @param seen 已经出现过的局面指纹，避免建议一步把牌局带回去
     * @return 建议的动作；真的无路可走时返回 {@code null}
     */
    public static SolitaireGame.Move suggest(SolitaireGame game, Set<Long> seen) {
        for (SolitaireGame.Move move : rankedMoves(game)) {
            SolitaireGame probe = game.copy();
            if (!probe.apply(move)) {
                continue;
            }
            if (seen == null || !seen.contains(probe.stateKey())) {
                return move;
            }
        }
        return null;
    }

    /** 只要一步建议，不关心回头路（界面里临时查一下用）。 */
    public static SolitaireGame.Move suggest(SolitaireGame game) {
        return suggest(game, null);
    }

    /**
     * 自动走子器：记住走过的局面，一次产出一手，走到无路可走为止。
     * <p>构造时会把当前局面记进去，因此可以从牌局中途接管。</p>
     */
    public static final class AutoPlayer {

        private final SolitaireGame game;
        private final Set<Long> seen = new HashSet<>();
        private int steps;

        public AutoPlayer(SolitaireGame game) {
            this(game, null);
        }

        /**
         * @param seen 已有的局面指纹（界面会把玩家手动走过、撤销过的局面也记进去），
         *             传 {@code null} 时只记住当前局面
         */
        public AutoPlayer(SolitaireGame game, Set<Long> seen) {
            this.game = game;
            if (seen != null) {
                this.seen.addAll(seen);
            }
            this.seen.add(game.stateKey());
        }

        /** 走一步；返回这一步动作，无路可走时返回 {@code null}（牌局不变）。 */
        public SolitaireGame.Move next() {
            SolitaireGame.Move move = suggest(game, seen);
            if (move == null) {
                return null;
            }
            if (!game.apply(move)) {
                return null;
            }
            seen.add(game.stateKey());
            steps++;
            return move;
        }

        /** 已经自动走了多少步。 */
        public int steps() {
            return steps;
        }
    }
}
