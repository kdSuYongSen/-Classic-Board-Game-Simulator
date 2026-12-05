package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 五张牌牌型评估器（德州扑克/炸金花通用）。
 * 返回 HandScore：category 越大越强，tiebreak 为同类型比较用的降序点数序列。
 */
public final class HandEvaluator {

    public enum Category {
        HIGH_CARD(1), PAIR(2), TWO_PAIR(3), THREE_OF_A_KIND(4),
        STRAIGHT(5), FLUSH(6), FULL_HOUSE(7),
        FOUR_OF_A_KIND(8), STRAIGHT_FLUSH(9), ROYAL_FLUSH(10);

        private final int strength;

        Category(int strength) {
            this.strength = strength;
        }

        public int strength() { return strength; }

        /** 牌型名称取自 poker.cat.* 资源键。 */
        public String displayName() { return I18n.t("poker.cat." + name()); }
    }

    /** 评估结果：可比较（category 然后逐项 tiebreak）。 */
    public record HandScore(Category category, List<Integer> tiebreak) implements Comparable<HandScore> {
        @Override
        public int compareTo(HandScore other) {
            int c = Integer.compare(category.strength(), other.category.strength());
            if (c != 0) return c;
            int n = Math.min(tiebreak.size(), other.tiebreak.size());
            for (int i = 0; i < n; i++) {
                int t = Integer.compare(tiebreak.get(i), other.tiebreak.get(i));
                if (t != 0) return t;
            }
            return 0;
        }

        public String describe() {
            return category.displayName();
        }
    }

    private HandEvaluator() {
    }

    /** 评估恰好 5 张牌。 */
    public static HandScore evaluate5(List<Card> cards) {
        if (cards.size() != 5) {
            throw new IllegalArgumentException(I18n.t("poker.err.needFive"));
        }
        List<Integer> ranks = new ArrayList<>();
        for (Card c : cards) ranks.add(c.rank().value());
        ranks.sort(Comparator.reverseOrder());

        boolean flush = cards.stream().allMatch(c -> c.suit() == cards.get(0).suit());
        int straightHigh = straightHigh(ranks); // 返回顺子最大牌，0 表示非顺子

        // 点数出现次数
        int[] counts = new int[15];
        for (int r : ranks) counts[r]++;
        List<Integer> quads = new ArrayList<>(), trips = new ArrayList<>(), pairs = new ArrayList<>();
        for (int r = 14; r >= 2; r--) {
            if (counts[r] == 4) quads.add(r);
            else if (counts[r] == 3) trips.add(r);
            else if (counts[r] == 2) pairs.add(r);
        }

        if (straightHigh > 0 && flush) {
            Category cat = straightHigh == 14 ? Category.ROYAL_FLUSH : Category.STRAIGHT_FLUSH;
            return new HandScore(cat, List.of(straightHigh));
        }
        if (!quads.isEmpty()) {
            int kick = highestExcept(ranks, quads.get(0), 1);
            return new HandScore(Category.FOUR_OF_A_KIND, List.of(quads.get(0), kick));
        }
        if (!trips.isEmpty() && !pairs.isEmpty()) {
            return new HandScore(Category.FULL_HOUSE, List.of(trips.get(0), pairs.get(0)));
        }
        if (flush) {
            return new HandScore(Category.FLUSH, new ArrayList<>(ranks));
        }
        if (straightHigh > 0) {
            return new HandScore(Category.STRAIGHT, List.of(straightHigh));
        }
        if (!trips.isEmpty()) {
            List<Integer> tb = new ArrayList<>();
            tb.add(trips.get(0));
            tb.addAll(kickers(ranks, List.of(trips.get(0)), 2));
            return new HandScore(Category.THREE_OF_A_KIND, tb);
        }
        if (pairs.size() >= 2) {
            List<Integer> tb = new ArrayList<>();
            tb.add(pairs.get(0));
            tb.add(pairs.get(1));
            tb.addAll(kickers(ranks, pairs.subList(0, 2), 1));
            return new HandScore(Category.TWO_PAIR, tb);
        }
        if (!pairs.isEmpty()) {
            List<Integer> tb = new ArrayList<>();
            tb.add(pairs.get(0));
            tb.addAll(kickers(ranks, List.of(pairs.get(0)), 3));
            return new HandScore(Category.PAIR, tb);
        }
        return new HandScore(Category.HIGH_CARD, new ArrayList<>(ranks));
    }

    /** 从 7 张牌中选最佳 5 张（德州扑克）。 */
    public static HandScore evaluate7(List<Card> cards) {
        if (cards.size() < 5) {
            throw new IllegalArgumentException(I18n.t("poker.err.atLeastFive"));
        }
        HandScore best = null;
        // 组合数 C(n,5)，n<=7 最多 21 种
        for (int a = 0; a < cards.size(); a++) {
            for (int b = a + 1; b < cards.size(); b++) {
                for (int c = b + 1; c < cards.size(); c++) {
                    for (int d = c + 1; d < cards.size(); d++) {
                        for (int e = d + 1; e < cards.size(); e++) {
                            HandScore s = evaluate5(List.of(cards.get(a), cards.get(b),
                                    cards.get(c), cards.get(d), cards.get(e)));
                            if (best == null || s.compareTo(best) > 0) best = s;
                        }
                    }
                }
            }
        }
        return best;
    }

    /** 返回顺子最大牌（A 可作 1 时返回 5），非顺子返回 0。 */
    private static int straightHigh(List<Integer> ranksDesc) {
        List<Integer> unique = new ArrayList<>();
        for (int r : ranksDesc) if (!unique.contains(r)) unique.add(r);
        // 处理 A2345：把 A 当 1
        if (unique.contains(14)) {
            List<Integer> withAceLow = new ArrayList<>(unique);
            withAceLow.add(1);
            if (withAceLow.containsAll(List.of(1, 2, 3, 4, 5))) return 5;
        }
        int consecutive = 1;
        for (int i = 0; i < unique.size() - 1; i++) {
            if (unique.get(i) - unique.get(i + 1) == 1) {
                consecutive++;
                if (consecutive == 5) return unique.get(i - 3);
            } else {
                consecutive = 1;
            }
        }
        return 0;
    }

    /** 取不在 excluded 中的最高 n 张踢脚。 */
    private static List<Integer> kickers(List<Integer> ranksDesc, List<Integer> excluded, int n) {
        List<Integer> out = new ArrayList<>();
        for (int r : ranksDesc) {
            if (!excluded.contains(r) && out.size() < n) out.add(r);
        }
        return out;
    }

    private static int highestExcept(List<Integer> ranksDesc, int excluded, int n) {
        List<Integer> k = kickers(ranksDesc, List.of(excluded), n);
        return k.isEmpty() ? 0 : k.get(0);
    }
}
