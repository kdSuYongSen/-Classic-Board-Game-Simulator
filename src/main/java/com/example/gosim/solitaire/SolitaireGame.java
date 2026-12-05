package com.example.gosim.solitaire;

import com.example.gosim.i18n.I18n;
import com.example.gosim.poker.Card;
import com.example.gosim.poker.Deck;
import com.example.gosim.poker.Rank;
import com.example.gosim.poker.Suit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 接龙（Klondike）规则引擎。
 * <p>桌面由五部分组成：左侧发牌堆（stock）、弃牌堆（waste）、右上四个按花色归位的基础堆
 * （foundation），以及下方 7 列牌列（tableau）。规则要点：</p>
 * <ul>
 *   <li>牌列只能按「红黑相间、点数递减」叠放，空列只接 K；</li>
 *   <li>基础堆按花色从 A→K 逐张累积，凑满四堆即通关；</li>
 *   <li>发牌堆一次翻 {@link #drawCount()} 张到弃牌堆，发牌堆放空后可整叠翻回；</li>
 *   <li>牌列最上面一张翻开后，下面的暗牌自动翻开。</li>
 * </ul>
 * <p>所有状态变更都走 {@link #apply(Move)}：非法动作返回 false 且不改动任何状态。
 * 每步只记录一条「逆操作」，因此 {@link #undo()} 能精确还原（包括暗牌朝向与分数），
 * AI 求解器也可以直接复用 apply/undo 做深度搜索。</p>
 */
public final class SolitaireGame {

    /** 牌列数量。 */
    public static final int TABLEAU_PILES = 7;
    /** 基础堆数量（四种花色各一）。 */
    public static final int FOUNDATION_PILES = 4;
    /** 一副牌的牌数（接龙不用大小王）。 */
    public static final int DECK_SIZE = 52;
    /** 撤销栈上限：够用又不会让长时间运行占住内存。 */
    private static final int UNDO_LIMIT = 800;

    /** 牌堆类别。 */
    public enum Pile { STOCK, WASTE, FOUNDATION, TABLEAU }

    /** 动作类型。 */
    public enum Action { DRAW, RECYCLE, MOVE }

    /** 牌堆里的一个位置：哪张牌、是否正面朝上。 */
    public record Slot(Card card, boolean faceUp) {
        Slot flipped() {
            return new Slot(card, !faceUp);
        }
    }

    /**
     * 一步动作。
     * <p>{@code count} 表示整段搬动的牌数（只有牌列之间搬动才可能大于 1）；
     * {@code fromIndex}/{@code toIndex} 是同类牌堆中的序号，不用的位置填 0。</p>
     */
    public record Move(Action action, Pile from, int fromIndex, Pile to, int toIndex, int count) {

        public static Move draw() {
            return new Move(Action.DRAW, Pile.STOCK, 0, Pile.WASTE, 0, 1);
        }

        public static Move recycle() {
            return new Move(Action.RECYCLE, Pile.WASTE, 0, Pile.STOCK, 0, 0);
        }

        public static Move move(Pile from, int fromIndex, Pile to, int toIndex, int count) {
            return new Move(Action.MOVE, from, fromIndex, to, toIndex, count);
        }

        /** 从牌列搬一张到基础堆。 */
        public static Move tableauToFoundation(int pile, int foundation) {
            return move(Pile.TABLEAU, pile, Pile.FOUNDATION, foundation, 1);
        }

        /** 从弃牌堆搬一张到基础堆。 */
        public static Move wasteToFoundation(int foundation) {
            return move(Pile.WASTE, 0, Pile.FOUNDATION, foundation, 1);
        }
    }

    /** 逆操作记录：撤销时按它原路返回，比整盘快照便宜得多。 */
    private record Undo(Move move, int drawn, boolean revealed, int scoreBefore, int moveCountBefore) {
    }

    private final int drawCount;
    private List<Slot> stock = new ArrayList<>();
    private List<Slot> waste = new ArrayList<>();
    private List<List<Slot>> foundations = new ArrayList<>();
    private List<List<Slot>> tableau = new ArrayList<>();
    /**
     * 撤销栈。
     * <p>标记为 transient：联机同步时不需要它（客人的撤销由房主裁决），
     * 而且 {@code Deque} 不是状态编解码器支持的集合类型，同步只会产生垃圾数据。</p>
     */
    private final transient Deque<Undo> undoStack = new ArrayDeque<>();
    private int moveCount;
    private int score;

    /** 随机洗牌开局（每次翻一张）。 */
    public SolitaireGame() {
        this(new java.util.Random().nextLong(), 1);
    }

    /** 指定随机种子的开局，便于复现与测试。 */
    public SolitaireGame(long seed) {
        this(seed, 1);
    }

    /**
     * @param seed      洗牌种子
     * @param drawCount 每次翻几张（1 或 3）
     */
    public SolitaireGame(long seed, int drawCount) {
        this.drawCount = Math.max(1, Math.min(3, drawCount));
        deal(new Deck(false).shuffle(seed).view());
    }

    private SolitaireGame(int drawCount) {
        this.drawCount = Math.max(1, Math.min(3, drawCount));
        this.foundations = new ArrayList<>();
        for (int i = 0; i < FOUNDATION_PILES; i++) {
            foundations.add(new ArrayList<>());
        }
        for (int i = 0; i < TABLEAU_PILES; i++) {
            tableau.add(new ArrayList<>());
        }
    }

    /** 按给定牌序开局（牌序自顶向下），用于测试与残局复现。 */
    public static SolitaireGame ofDeck(List<Card> deck, int drawCount) {
        SolitaireGame game = new SolitaireGame(drawCount);
        game.deal(deck);
        return game;
    }

    public int drawCount() {
        return drawCount;
    }

    // ---------------------------------------------------------------- 发牌

    /** 按牌序（自顶向下）重新发牌：第 i 列 i+1 张、最上面一张明牌，余下 24 张进发牌堆。 */
    public void deal(List<Card> deck) {
        if (deck.size() != DECK_SIZE) {
            throw new IllegalArgumentException(I18n.t("solitaire.err.deckSize", deck.size()));
        }
        stock = new ArrayList<>();
        waste = new ArrayList<>();
        foundations = new ArrayList<>();
        tableau = new ArrayList<>();
        undoStack.clear();
        moveCount = 0;
        score = 0;

        int next = 0;
        for (int pile = 0; pile < TABLEAU_PILES; pile++) {
            List<Slot> column = new ArrayList<>();
            for (int row = 0; row <= pile; row++) {
                column.add(new Slot(deck.get(next++), row == pile));
            }
            tableau.add(column);
        }
        for (int i = 0; i < FOUNDATION_PILES; i++) {
            foundations.add(new ArrayList<>());
        }
        while (next < deck.size()) {
            stock.add(new Slot(deck.get(next++), false));
        }
    }

    /** 重新开一局（换一个随机种子）。 */
    public void newDeal(long seed) {
        deal(new Deck(false).shuffle(seed).view());
    }

    // ---------------------------------------------------------------- 只读视图

    public List<Slot> stock() {
        return List.copyOf(stock);
    }

    public List<Slot> waste() {
        return List.copyOf(waste);
    }

    public List<Slot> foundation(int index) {
        return List.copyOf(foundations.get(index));
    }

    public List<Slot> tableau(int index) {
        return List.copyOf(tableau.get(index));
    }

    /** 牌堆张数（不做拷贝，AI 与绘制的高频调用）。 */
    public int pileSize(Pile pile, int index) {
        return switch (pile) {
            case STOCK -> stock.size();
            case WASTE -> waste.size();
            case FOUNDATION -> foundations.get(index).size();
            case TABLEAU -> tableau.get(index).size();
        };
    }

    /** 指定位置的一张牌（含朝向）；越界返回 null。 */
    public Slot slotAt(Pile pile, int index, int position) {
        List<Slot> slots = switch (pile) {
            case STOCK -> stock;
            case WASTE -> waste;
            case FOUNDATION -> (index >= 0 && index < FOUNDATION_PILES) ? foundations.get(index) : List.of();
            case TABLEAU -> (index >= 0 && index < TABLEAU_PILES) ? tableau.get(index) : List.of();
        };
        return position < 0 || position >= slots.size() ? null : slots.get(position);
    }

    /** 指定位置的一张牌；越界返回 null。 */
    public Card cardAt(Pile pile, int index, int position) {
        Slot slot = slotAt(pile, index, position);
        return slot == null ? null : slot.card();
    }

    public int moveCount() {
        return moveCount;
    }

    public int score() {
        return Math.max(0, score);
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public int undoDepth() {
        return undoStack.size();
    }

    /** 剩余暗牌数：全翻完通常意味着快赢了。 */
    public int hiddenCards() {
        int n = 0;
        for (List<Slot> column : tableau) {
            for (Slot slot : column) {
                if (!slot.faceUp()) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 已归位的牌数（0-52）。 */
    public int foundationCards() {
        int n = 0;
        for (List<Slot> pile : foundations) {
            n += pile.size();
        }
        return n;
    }

    public boolean isWon() {
        return foundationCards() == DECK_SIZE;
    }

    /** 花色对应的基础堆序号：黑桃 0 / 红桃 1 / 梅花 2 / 方块 3。 */
    public static int foundationIndex(Suit suit) {
        return switch (suit) {
            case SPADES -> 0;
            case HEARTS -> 1;
            case CLUBS -> 2;
            case DIAMONDS -> 3;
            case JOKER -> -1;
        };
    }

    /** 基础堆对应的花色。 */
    public static Suit foundationSuit(int index) {
        return switch (index) {
            case 0 -> Suit.SPADES;
            case 1 -> Suit.HEARTS;
            case 2 -> Suit.CLUBS;
            default -> Suit.DIAMONDS;
        };
    }

    /** 牌列第 index 张能否被整段拿起（必须明牌，且到列尾是一段合法顺子）。 */
    public boolean isRunStart(int pile, int index) {
        List<Slot> column = tableau.get(pile);
        if (index < 0 || index >= column.size()) {
            return false;
        }
        for (int i = index; i < column.size(); i++) {
            if (!column.get(i).faceUp()) {
                return false;
            }
            if (i > index && !isStackable(column.get(i - 1).card(), column.get(i).card())) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- 动作

    /** 应用一步动作；非法时返回 false 且不改变任何状态。 */
    public boolean apply(Move move) {
        if (move == null || !canApply(move)) {
            return false;
        }
        int scoreBefore = score;
        int movesBefore = moveCount;
        int drawn = 0;
        boolean revealed = false;
        switch (move.action()) {
            case DRAW -> drawn = drawCards();
            case RECYCLE -> recycle();
            case MOVE -> revealed = moveCards(move);
        }
        moveCount++;
        undoStack.push(new Undo(move, drawn, revealed, scoreBefore, movesBefore));
        if (undoStack.size() > UNDO_LIMIT) {
            undoStack.removeLast();
        }
        return true;
    }

    /** 撤销上一步；没有可撤销的动作时返回 false。 */
    public boolean undo() {
        Undo last = undoStack.poll();
        if (last == null) {
            return false;
        }
        Move move = last.move();
        switch (move.action()) {
            case DRAW -> {
                for (int i = 0; i < last.drawn() && !waste.isEmpty(); i++) {
                    Slot slot = waste.remove(waste.size() - 1);
                    stock.add(new Slot(slot.card(), false));
                }
            }
            case RECYCLE -> {
                List<Slot> back = new ArrayList<>(stock.size());
                for (int i = stock.size() - 1; i >= 0; i--) {
                    back.add(new Slot(stock.get(i).card(), true));
                }
                waste = back;
                stock = new ArrayList<>();
            }
            case MOVE -> {
                List<Slot> moving = new ArrayList<>(move.count());
                if (move.to() == Pile.FOUNDATION) {
                    List<Slot> pile = foundations.get(move.toIndex());
                    moving.add(pile.remove(pile.size() - 1));
                } else {
                    List<Slot> target = tableau.get(move.toIndex());
                    for (int i = 0; i < move.count(); i++) {
                        moving.add(0, target.remove(target.size() - 1));
                    }
                }
                switch (move.from()) {
                    case WASTE -> waste.add(moving.get(0));
                    case FOUNDATION -> foundations.get(move.fromIndex()).add(moving.get(0));
                    default -> {
                        List<Slot> source = tableau.get(move.fromIndex());
                        if (last.revealed() && !source.isEmpty()) {
                            int top = source.size() - 1;
                            source.set(top, source.get(top).flipped());
                        }
                        source.addAll(moving);
                    }
                }
            }
        }
        score = last.scoreBefore();
        moveCount = last.moveCountBefore();
        return true;
    }

    /** 当前状态是否可以执行该动作。 */
    public boolean canApply(Move move) {
        if (move == null) {
            return false;
        }
        return switch (move.action()) {
            case DRAW -> !stock.isEmpty();
            case RECYCLE -> stock.isEmpty() && !waste.isEmpty();
            case MOVE -> canMove(move);
        };
    }

    private boolean canMove(Move move) {
        Card head = movingHead(move.from(), move.fromIndex(), move.count());
        if (head == null) {
            return false;
        }
        switch (move.to()) {
            case FOUNDATION -> {
                return move.count() == 1 && canPlaceOnFoundation(move.toIndex(), head);
            }
            case TABLEAU -> {
                int target = move.toIndex();
                if (target < 0 || target >= TABLEAU_PILES) {
                    return false;
                }
                if (move.from() == Pile.TABLEAU && move.fromIndex() == target) {
                    return false;
                }
                List<Slot> column = tableau.get(target);
                if (column.isEmpty()) {
                    return head.rank() == Rank.KING;
                }
                Slot top = column.get(column.size() - 1);
                return top.faceUp() && isStackable(top.card(), head);
            }
            default -> {
                return false;
            }
        }
    }

    /** 待搬动牌段的第一张；不合法（暗牌、非顺子、越界）返回 null。 */
    private Card movingHead(Pile from, int index, int count) {
        if (count < 1) {
            return null;
        }
        switch (from) {
            case WASTE -> {
                return count == 1 && !waste.isEmpty() ? waste.get(waste.size() - 1).card() : null;
            }
            case FOUNDATION -> {
                if (count != 1 || index < 0 || index >= FOUNDATION_PILES) {
                    return null;
                }
                List<Slot> pile = foundations.get(index);
                return pile.isEmpty() ? null : pile.get(pile.size() - 1).card();
            }
            case TABLEAU -> {
                if (index < 0 || index >= TABLEAU_PILES) {
                    return null;
                }
                List<Slot> column = tableau.get(index);
                int start = column.size() - count;
                if (start < 0 || !isRunStart(index, start)) {
                    return null;
                }
                return column.get(start).card();
            }
            default -> {
                return null;
            }
        }
    }

    /** 发牌：返回本次实际翻开的张数。 */
    private int drawCards() {
        int k = 0;
        while (k < drawCount && !stock.isEmpty()) {
            Slot slot = stock.remove(stock.size() - 1);
            waste.add(slot.faceUp() ? slot : slot.flipped());
            k++;
        }
        return k;
    }

    private void recycle() {
        List<Slot> flipped = new ArrayList<>(waste.size());
        for (int i = waste.size() - 1; i >= 0; i--) {
            flipped.add(waste.get(i).flipped());
        }
        stock = flipped;
        waste = new ArrayList<>();
        score -= 20;
    }

    /** 搬牌；返回是否顺手翻开了牌列的新暗牌（撤销时要用）。 */
    private boolean moveCards(Move move) {
        int count = move.count();
        boolean revealed = false;
        List<Slot> moving = new ArrayList<>(count);
        switch (move.from()) {
            case WASTE -> {
                moving.add(waste.remove(waste.size() - 1));
                score += move.to() == Pile.FOUNDATION ? 10 : 5;
            }
            case FOUNDATION -> {
                List<Slot> pile = foundations.get(move.fromIndex());
                moving.add(pile.remove(pile.size() - 1));
                score -= 15;
            }
            default -> {
                List<Slot> source = tableau.get(move.fromIndex());
                for (int i = 0; i < count; i++) {
                    moving.add(0, source.remove(source.size() - 1));
                }
                score += move.to() == Pile.FOUNDATION ? 10 : -15;
                List<Slot> column = tableau.get(move.fromIndex());
                if (!column.isEmpty()) {
                    Slot top = column.get(column.size() - 1);
                    if (!top.faceUp()) {
                        column.set(column.size() - 1, top.flipped());
                        score += 5;
                        revealed = true;
                    }
                }
            }
        }
        if (move.to() == Pile.FOUNDATION) {
            foundations.get(move.toIndex()).add(moving.get(0));
        } else {
            tableau.get(move.toIndex()).addAll(moving);
        }
        return revealed;
    }

    private boolean canPlaceOnFoundation(int index, Card card) {
        if (index < 0 || index >= FOUNDATION_PILES || card.isJoker()) {
            return false;
        }
        if (foundationIndex(card.suit()) != index) {
            return false;   // 每个基础堆只收一种花色
        }
        List<Slot> pile = foundations.get(index);
        if (pile.isEmpty()) {
            return card.rank() == Rank.ACE;
        }
        return rankOrder(card) == rankOrder(pile.get(pile.size() - 1).card()) + 1;
    }

    /**
     * 接龙里的点数：A 算 1、K 算 13。
     * <p>扑克其它玩法把 A 当最大（14），接龙必须按位置低牌处理，否则 2 永远接不到 A 上。</p>
     */
    private static int rankOrder(Card card) {
        return card.rank() == Rank.ACE ? 1 : card.rank().value();
    }

    /** 红黑相间、点数差一才能叠放。 */
    private static boolean isStackable(Card lower, Card upper) {
        if (lower.isJoker() || upper.isJoker()) {
            return false;
        }
        return isRed(lower.suit()) != isRed(upper.suit())
                && rankOrder(upper) == rankOrder(lower) - 1;
    }

    private static boolean isRed(Suit suit) {
        return suit == Suit.HEARTS || suit == Suit.DIAMONDS;
    }

    // ---------------------------------------------------------------- 合法动作枚举

    /**
     * 列出当前所有合法动作，顺序即推荐优先级：
     * 归位 → 翻开暗牌的搬动 → 弃牌进列 → 一般搬动 → 发牌/翻回 → 从基础堆取回。
     */
    public List<Move> legalMoves() {
        List<Move> moves = new ArrayList<>();
        // 1. 归位
        for (int i = 0; i < FOUNDATION_PILES; i++) {
            Move move = Move.wasteToFoundation(i);
            if (canApply(move)) {
                moves.add(move);
            }
        }
        for (int pile = 0; pile < TABLEAU_PILES; pile++) {
            int size = tableau.get(pile).size();
            if (size == 0) {
                continue;
            }
            Card top = tableau.get(pile).get(size - 1).card();
            int foundation = foundationIndex(top.suit());
            if (foundation >= 0) {
                Move move = Move.tableauToFoundation(pile, foundation);
                if (canApply(move)) {
                    moves.add(move);
                }
            }
        }
        // 2/4. 牌列之间搬动：先列「能翻开暗牌」的，再列一般的
        List<Move> revealing = new ArrayList<>();
        List<Move> plain = new ArrayList<>();
        for (int pile = 0; pile < TABLEAU_PILES; pile++) {
            List<Slot> column = tableau.get(pile);
            for (int start = 0; start < column.size(); start++) {
                if (!isRunStart(pile, start)) {
                    continue;
                }
                int count = column.size() - start;
                boolean reveals = start > 0 && !column.get(start - 1).faceUp();
                for (int target = 0; target < TABLEAU_PILES; target++) {
                    if (target == pile) {
                        continue;
                    }
                    Move move = Move.move(Pile.TABLEAU, pile, Pile.TABLEAU, target, count);
                    if (canApply(move)) {
                        (reveals ? revealing : plain).add(move);
                    }
                }
            }
        }
        moves.addAll(revealing);
        // 3. 弃牌堆进牌列
        for (int target = 0; target < TABLEAU_PILES; target++) {
            Move move = Move.move(Pile.WASTE, 0, Pile.TABLEAU, target, 1);
            if (canApply(move)) {
                moves.add(move);
            }
        }
        moves.addAll(plain);
        // 5. 发牌 / 翻回
        if (!stock.isEmpty()) {
            moves.add(Move.draw());
        } else if (!waste.isEmpty()) {
            moves.add(Move.recycle());
        }
        // 6. 从基础堆取回（少见，但解题时需要）
        for (int pile = 0; pile < FOUNDATION_PILES; pile++) {
            for (int target = 0; target < TABLEAU_PILES; target++) {
                Move move = Move.move(Pile.FOUNDATION, pile, Pile.TABLEAU, target, 1);
                if (canApply(move)) {
                    moves.add(move);
                }
            }
        }
        return moves;
    }

    public boolean hasAnyMove() {
        return !legalMoves().isEmpty();
    }

    /**
     * 一张牌能否直接归位；能则返回那一步动作，否则返回 null（双击/右键的快捷动作）。
     */
    public Move autoFoundation(Pile from, int fromIndex, int position) {
        Card card = cardAt(from, fromIndex, position);
        if (card == null) {
            return null;
        }
        int foundation = foundationIndex(card.suit());
        if (foundation < 0) {
            return null;
        }
        Move move = from == Pile.WASTE
                ? Move.wasteToFoundation(foundation)
                : Move.move(from, fromIndex, Pile.FOUNDATION, foundation, 1);
        return canApply(move) ? move : null;
    }

    // ---------------------------------------------------------------- 拷贝 / 状态指纹

    /** 完整拷贝（含撤销历史），AI 搜索与「预演」用。 */
    public SolitaireGame copy() {
        SolitaireGame copy = new SolitaireGame(drawCount);
        copy.stock = new ArrayList<>(stock);
        copy.waste = new ArrayList<>(waste);
        copy.foundations = copyPiles(foundations);
        copy.tableau = copyPiles(tableau);
        copy.moveCount = moveCount;
        copy.score = score;
        copy.undoStack.addAll(undoStack);
        return copy;
    }

    /** 64 位状态指纹，求解器用它剪掉重复局面。 */
    public long stateKey() {
        long h = 0xcbf29ce484222325L;
        for (List<Slot> column : tableau) {
            h = mix(h, column.size());
            for (Slot slot : column) {
                h = mix(h, cardId(slot.card()) * 2L + (slot.faceUp() ? 1 : 0));
            }
        }
        for (List<Slot> pile : foundations) {
            h = mix(h, 60 + pile.size());
        }
        for (Slot slot : stock) {
            h = mix(h, 80 + cardId(slot.card()));
        }
        for (Slot slot : waste) {
            h = mix(h, 160 + cardId(slot.card()));
        }
        return h;
    }

    private static long mix(long hash, long value) {
        long h = hash ^ value;
        h *= 0x100000001b3L;
        return h ^ (h >>> 29);
    }

    /** 52 张牌的唯一编号：0-51。 */
    private static int cardId(Card card) {
        int suit = Math.max(0, card.suit().ordinal());
        return suit * 13 + Math.max(0, card.rank().value() - 2);
    }

    private static List<List<Slot>> copyPiles(List<List<Slot>> source) {
        List<List<Slot>> out = new ArrayList<>(source.size());
        for (List<Slot> pile : source) {
            out.add(new ArrayList<>(pile));
        }
        return out;
    }

    /** 调试/日志用：把桌面写成一行文本（不参与界面文案）。 */
    public String describeForLog() {
        StringBuilder sb = new StringBuilder();
        sb.append("stock=").append(stock.size()).append(" waste=").append(waste.size())
                .append(" found=").append(foundationCards()).append(" moves=").append(moveCount);
        for (int i = 0; i < TABLEAU_PILES; i++) {
            sb.append(" t").append(i).append('=').append(tableau.get(i).size());
        }
        return sb.toString();
    }
}
