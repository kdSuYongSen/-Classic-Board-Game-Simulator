package com.example.gosim.mahjong;

import java.util.ArrayList;
import java.util.List;

/**
 * 胡牌判定：标准型（4 面子 + 1 将）、七对、十三幺。
 * <p>副露（吃/碰/杠）已经固定成面子，判定时只拆手里的暗牌：
 * 手牌应有 {@code (4 - 副露数) * 3 + 2} 张。杠虽然四张，也只占一个面子位。</p>
 */
public final class MahjongHand {

    private MahjongHand() {
    }

    /** 把牌列表压成 34 长度的计数表。 */
    public static int[] counts(List<Tile> tiles) {
        int[] counts = new int[Tile.KINDS];
        for (Tile tile : tiles) {
            counts[tile.kind()]++;
        }
        return counts;
    }

    /**
     * 是否胡牌。
     *
     * @param hand      手里的暗牌（含刚摸到/刚吃碰后待打的那张）
     * @param meldCount 已亮出的面子数（吃/碰/杠各算一个）
     */
    public static boolean isWinning(List<Tile> hand, int meldCount) {
        if (meldCount < 0 || meldCount > 4) {
            return false;
        }
        int need = 4 - meldCount;
        if (hand.size() != need * 3 + 2) {
            return false;
        }
        if (need == 4) {
            if (isSevenPairs(hand)) {
                return true;
            }
            if (isThirteenOrphans(hand)) {
                return true;
            }
        }
        return canFormMelds(counts(hand), need);
    }

    /** 七对：14 张、每种牌都是偶数张（4 张算两对）。 */
    public static boolean isSevenPairs(List<Tile> hand) {
        if (hand.size() != 14) {
            return false;
        }
        int[] c = counts(hand);
        int pairs = 0;
        for (int n : c) {
            if (n % 2 != 0) {
                return false;
            }
            pairs += n / 2;
        }
        return pairs == 7;
    }

    /** 十三幺：13 种幺九字牌各至少一张，且恰好 14 张。 */
    public static boolean isThirteenOrphans(List<Tile> hand) {
        if (hand.size() != 14) {
            return false;
        }
        int[] c = counts(hand);
        int kinds = 0;
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            if (!isTerminalOrHonorKind(kind)) {
                if (c[kind] > 0) {
                    return false;
                }
                continue;
            }
            if (c[kind] == 0) {
                return false;
            }
            kinds++;
        }
        return kinds == 13;
    }

    private static boolean isTerminalOrHonorKind(int kind) {
        if (kind >= 27) {
            return true;
        }
        int rank = kind % 9 + 1;
        return rank == 1 || rank == 9;
    }

    /** 取将牌后，把剩下的牌全部拆成面子。 */
    private static boolean canFormMelds(int[] c, int need) {
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            if (c[kind] < 2) {
                continue;
            }
            c[kind] -= 2;
            boolean ok = canSplit(c, need);
            c[kind] += 2;
            if (ok) {
                return true;
            }
        }
        return false;
    }

    /** 回溯拆面子：优先刻子，再顺子。 */
    private static boolean canSplit(int[] c, int need) {
        if (need == 0) {
            return allZero(c);
        }
        int kind = firstNonZero(c);
        if (kind < 0) {
            return false;
        }
        // 刻子
        if (c[kind] >= 3) {
            c[kind] -= 3;
            boolean ok = canSplit(c, need - 1);
            c[kind] += 3;
            if (ok) {
                return true;
            }
        }
        // 顺子：同花色且不跨 9
        if (kind < 27 && kind % 9 <= 6 && c[kind + 1] > 0 && c[kind + 2] > 0) {
            c[kind]--;
            c[kind + 1]--;
            c[kind + 2]--;
            boolean ok = canSplit(c, need - 1);
            c[kind]++;
            c[kind + 1]++;
            c[kind + 2]++;
            if (ok) {
                return true;
            }
        }
        return false;
    }

    private static int firstNonZero(int[] c) {
        for (int i = 0; i < c.length; i++) {
            if (c[i] > 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean allZero(int[] c) {
        for (int n : c) {
            if (n != 0) {
                return false;
            }
        }
        return true;
    }

    /** 听牌：当前手牌（比胡牌少一张）补哪些牌能胡。 */
    public static List<Tile> waits(List<Tile> hand, int meldCount) {
        List<Tile> out = new ArrayList<>();
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            List<Tile> probe = new ArrayList<>(hand);
            probe.add(Tile.ofKind(kind));
            if (isWinning(probe, meldCount)) {
                out.add(Tile.ofKind(kind));
            }
        }
        return out;
    }
}
