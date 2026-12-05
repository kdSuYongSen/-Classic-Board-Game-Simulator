package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 斗地主出牌牌型识别与比较。
 * 类型：单张/对子/三张/三带一/三带二/顺子(≥5)/连对(≥3对)/飞机(≥2三张)/四带二/炸弹/王炸。
 */
public final class DouDizhuCombo {

    public enum Type {
        SINGLE(1), PAIR(2), TRIPLE(3),
        TRIPLE_ONE(4), TRIPLE_TWO(5),
        STRAIGHT(6), DOUBLE_STRAIGHT(7),
        PLANE(8), PLANE_ONE(9), PLANE_TWO(10),
        FOUR_TWO(11), BOMB(12), ROCKET(13);

        private final int order;

        Type(int order) {
            this.order = order;
        }

        public int order() { return order; }

        /** 牌型名称取自 poker.combo.* 资源键。 */
        public String displayName() { return I18n.t("poker.combo." + name()); }
    }

    private final Type type;
    private final int mainRank;   // 主牌点数（压制比较用）
    private final int length;     // 顺子/连对/飞机长度
    private final List<Card> cards;

    private DouDizhuCombo(Type type, int mainRank, int length, List<Card> cards) {
        this.type = type;
        this.mainRank = mainRank;
        this.length = length;
        this.cards = List.copyOf(cards);
    }

    public Type type() { return type; }
    public int mainRank() { return mainRank; }
    public int length() { return length; }
    public List<Card> cards() { return cards; }
    public int size() { return cards.size(); }

    /** 是否能压制 another（同类型同长度，主牌更大；炸弹压普通，王炸最大）。 */
    public boolean beats(DouDizhuCombo another) {
        if (another == null) return true;
        if (type == Type.ROCKET) return true;
        if (another.type == Type.ROCKET) return false;
        if (type == Type.BOMB && another.type != Type.BOMB) return true;
        if (type != Type.BOMB && another.type == Type.BOMB) return false;
        if (type != another.type || length != another.length) return false;
        return mainRank > another.mainRank;
    }

    @Override
    public String toString() {
        return type.displayName() + "(" + cards.stream().map(Card::display).reduce("", (a, b) -> a + b) + ")";
    }

    /** 识别牌型；无法识别返回 null。 */
    public static DouDizhuCombo recognize(List<Card> cards) {
        if (cards == null || cards.isEmpty()) return null;
        int n = cards.size();
        List<Integer> ranks = new ArrayList<>();
        for (Card c : cards) ranks.add(c.rank().value());
        ranks.sort(Comparator.reverseOrder());

        // 王炸
        if (n == 2 && ranks.get(0) == 16 && ranks.get(1) == 15) {
            return new DouDizhuCombo(Type.ROCKET, 16, 1, cards);
        }
        // 炸弹
        if (n == 4 && ranks.get(0).intValue() == ranks.get(1).intValue()
                && ranks.get(1).intValue() == ranks.get(2).intValue()
                && ranks.get(2).intValue() == ranks.get(3).intValue()) {
            return new DouDizhuCombo(Type.BOMB, ranks.get(0), 1, cards);
        }
        // 单/对/三
        if (n == 1) return new DouDizhuCombo(Type.SINGLE, ranks.get(0), 1, cards);
        if (n == 2 && ranks.get(0).intValue() == ranks.get(1).intValue()) {
            return new DouDizhuCombo(Type.PAIR, ranks.get(0), 1, cards);
        }
        if (n == 3 && allSame(ranks)) {
            return new DouDizhuCombo(Type.TRIPLE, ranks.get(0), 1, cards);
        }
        // 三带一 / 三带二
        if (n == 4) {
            int[] c = countByOccurrence(ranks);
            if (c[3] == 1 && c[1] == 1) {
                int triple = rankWithCount(ranks, 3);
                return new DouDizhuCombo(Type.TRIPLE_ONE, triple, 1, cards);
            }
        }
        if (n == 5) {
            int[] c = countByOccurrence(ranks);
            if (c[3] == 1 && c[2] == 1) {
                int triple = rankWithCount(ranks, 3);
                return new DouDizhuCombo(Type.TRIPLE_TWO, triple, 1, cards);
            }
        }
        // 顺子：≥5 张连续单牌，不含 2/王
        if (n >= 5 && isConsecutive(ranks) && ranks.get(0) <= 14 && ranks.get(n - 1) >= 3) {
            return new DouDizhuCombo(Type.STRAIGHT, ranks.get(0), n, cards);
        }
        // 连对：≥3 对连续
        if (n >= 6 && n % 2 == 0 && isDoubleStraight(ranks)) {
            return new DouDizhuCombo(Type.DOUBLE_STRAIGHT, ranks.get(0), n / 2, cards);
        }
        // 四带二（四张+两张单或对）
        if (n == 6 || n == 8) {
            int[] c = countByOccurrence(ranks);
            if (c[4] == 1) {
                return new DouDizhuCombo(Type.FOUR_TWO, rankWithCount(ranks, 4), 1, cards);
            }
        }
        // 飞机（纯三张连续）
        if (n >= 6 && n % 3 == 0 && isTriplePlane(ranks)) {
            return new DouDizhuCombo(Type.PLANE, ranks.get(0), n / 3, cards);
        }
        // 飞机带单（3m + m 张单）
        if (n >= 8 && n % 4 == 0 && isPlaneWithSingles(ranks)) {
            return new DouDizhuCombo(Type.PLANE_ONE, planeMainRank(ranks, n / 4), n / 4, cards);
        }
        // 飞机带对（3m + m 对，n=5m）
        if (n >= 10 && n % 5 == 0 && isPlaneWithPairs(ranks)) {
            return new DouDizhuCombo(Type.PLANE_TWO, planeMainRank(ranks, n / 5), n / 5, cards);
        }
        return null;
    }

    private static boolean allSame(List<Integer> ranks) {
        return ranks.stream().allMatch(r -> r.intValue() == ranks.get(0).intValue());
    }

    /** 统计出现次数分布：c[k] = 恰好出现 k 次的点数的种类数。 */
    private static int[] countByOccurrence(List<Integer> ranks) {
        int[] c = new int[5];
        List<Integer> seen = new ArrayList<>();
        for (int r : ranks) {
            if (seen.contains(r)) continue; // 每个点数只统计一次
            seen.add(r);
            int occ = 0;
            for (int x : ranks) if (x == r) occ++;
            if (occ < c.length) c[occ]++;
        }
        return c;
    }

    private static int rankWithCount(List<Integer> ranks, int occ) {
        for (int r : ranks) {
            int cnt = 0;
            for (int x : ranks) if (x == r) cnt++;
            if (cnt == occ) return r;
        }
        return 0;
    }

    private static boolean isConsecutive(List<Integer> ranks) {
        for (int i = 0; i < ranks.size() - 1; i++) {
            if (ranks.get(i) - ranks.get(i + 1) != 1) return false;
        }
        return true;
    }

    private static boolean isDoubleStraight(List<Integer> ranks) {
        List<Integer> pairs = new ArrayList<>();
        for (int r = 14; r >= 3; r--) { // 连对不能含 2(值为2) 或 王(>14)
            int cnt = 0;
            for (int x : ranks) if (x == r) cnt++;
            if (cnt == 2) pairs.add(r);
            else if (cnt > 0) return false;
        }
        // 2 或王出现即非法
        for (int r : ranks) if (r <= 2 || r > 14) return false;
        if (pairs.size() < 3) return false;
        for (int i = 0; i < pairs.size() - 1; i++) {
            if (pairs.get(i) - pairs.get(i + 1) != 1) return false;
        }
        return true;
    }

    private static boolean isTriplePlane(List<Integer> ranks) {
        for (int r : ranks) {
            int cnt = 0;
            for (int x : ranks) if (x == r) cnt++;
            if (cnt != 3) return false;
        }
        List<Integer> triples = new ArrayList<>(ranks);
        triples.sort(Comparator.reverseOrder());
        // 每个点数只留一次
        List<Integer> unique = new ArrayList<>();
        for (int r : triples) if (!unique.contains(r)) unique.add(r);
        for (int i = 0; i < unique.size() - 1; i++) {
            if (unique.get(i) - unique.get(i + 1) != 1) return false;
        }
        return unique.size() >= 2 && unique.get(0) <= 14
                && unique.stream().allMatch(r -> r >= 3 && r <= 14);
    }

    private static boolean isPlaneWithSingles(List<Integer> ranks) {
        int m = ranks.size() / 4;
        List<Integer> tripleRanks = new ArrayList<>();
        for (int r = 14; r >= 3; r--) {
            int cnt = 0;
            for (int x : ranks) if (x == r) cnt++;
            if (cnt == 3) tripleRanks.add(r);
        }
        if (tripleRanks.size() != m) return false;
        for (int i = 0; i < m - 1; i++) {
            if (tripleRanks.get(i) - tripleRanks.get(i + 1) != 1) return false;
        }
        return tripleRanks.get(0) <= 14;
    }

    private static boolean isPlaneWithPairs(List<Integer> ranks) {
        int m = ranks.size() / 5;
        List<Integer> tripleRanks = new ArrayList<>();
        int pairCount = 0;
        for (int r = 14; r >= 3; r--) {
            int cnt = 0;
            for (int x : ranks) if (x == r) cnt++;
            if (cnt == 3) tripleRanks.add(r);
            else if (cnt == 2) pairCount++;
        }
        if (tripleRanks.size() != m || pairCount != m) return false;
        for (int i = 0; i < m - 1; i++) {
            if (tripleRanks.get(i) - tripleRanks.get(i + 1) != 1) return false;
        }
        return true;
    }

    private static int planeMainRank(List<Integer> ranks, int m) {
        for (int r = 14; r >= 3; r--) {
            int cnt = 0;
            for (int x : ranks) if (x == r) cnt++;
            if (cnt == 3) return r;
        }
        return 0;
    }
}
