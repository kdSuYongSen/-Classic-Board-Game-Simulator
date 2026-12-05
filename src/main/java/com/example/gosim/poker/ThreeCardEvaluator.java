package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 炸金花三张牌牌型评估：豹子 > 同花顺 > 同花 > 顺子 > 对子 > 单张。 */
public final class ThreeCardEvaluator {

    public enum Category {
        SINGLE(1), PAIR(2), STRAIGHT(3),
        FLUSH(4), STRAIGHT_FLUSH(5), TRIPS(6);

        private final int strength;

        Category(int strength) {
            this.strength = strength;
        }

        public int strength() { return strength; }

        /** 牌型名称取自 poker.zjhCat.* 资源键。 */
        public String displayName() { return I18n.t("poker.zjhCat." + name()); }
    }

    public record Score(Category category, List<Integer> tiebreak) implements Comparable<Score> {
        @Override
        public int compareTo(Score other) {
            int c = Integer.compare(category.strength(), other.category.strength());
            if (c != 0) return c;
            for (int i = 0; i < Math.min(tiebreak.size(), other.tiebreak.size()); i++) {
                int t = Integer.compare(tiebreak.get(i), other.tiebreak.get(i));
                if (t != 0) return t;
            }
            return 0;
        }

        public String describe() { return category.displayName(); }
    }

    private ThreeCardEvaluator() {
    }

    public static Score evaluate(List<Card> cards) {
        if (cards.size() != 3) throw new IllegalArgumentException(I18n.t("poker.err.threeCards"));
        List<Integer> ranks = new ArrayList<>();
        for (Card c : cards) ranks.add(c.rank().value());
        ranks.sort(Comparator.reverseOrder());

        boolean flush = cards.get(0).suit() == cards.get(1).suit()
                && cards.get(1).suit() == cards.get(2).suit();
        boolean trips = ranks.get(0).equals(ranks.get(1)) && ranks.get(1).equals(ranks.get(2));
        boolean pair = ranks.get(0).equals(ranks.get(1)) || ranks.get(1).equals(ranks.get(2))
                || ranks.get(0).equals(ranks.get(2));

        // 顺子：连续三张；A23 视为顺子（A 作 1，最小）
        boolean straight = false;
        int straightHigh = 0;
        if (ranks.get(0) - ranks.get(1) == 1 && ranks.get(1) - ranks.get(2) == 1) {
            straight = true;
            straightHigh = ranks.get(0);
        } else if (ranks.get(0) == 14 && ranks.get(1) == 3 && ranks.get(2) == 2) {
            straight = true;
            straightHigh = 3; // A23 顺子最大牌算 3
        }

        if (trips) return new Score(Category.TRIPS, List.of(ranks.get(0)));
        if (straight && flush) return new Score(Category.STRAIGHT_FLUSH, List.of(straightHigh));
        if (flush) return new Score(Category.FLUSH, new ArrayList<>(ranks));
        if (straight) return new Score(Category.STRAIGHT, List.of(straightHigh));
        if (pair) {
            int pairRank = ranks.get(0).equals(ranks.get(1)) ? ranks.get(0) : ranks.get(1);
            int kicker = pairRank == ranks.get(0) ? ranks.get(2) : ranks.get(0);
            return new Score(Category.PAIR, List.of(pairRank, kicker));
        }
        return new Score(Category.SINGLE, new ArrayList<>(ranks));
    }
}
