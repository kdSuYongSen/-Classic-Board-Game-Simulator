package com.example.gosim.mahjong;

import java.util.List;

/**
 * 麻将 AI：能胡就胡，能杠就杠，否则打「最没用」的一张。
 * <p>没有做向听数搜索——三人麻将对局节奏慢，纯启发式已经能打出像样的牌，
 * 而真正的搜索会让每手都卡上半秒。启发式只看三件事：这张牌有几张同伴、
 * 左右有没有搭子、是不是孤张字牌/边张。</p>
 */
public final class MahjongAi {

    private MahjongAi() {
    }

    /**
     * 让当前 AI 玩家走一步（自摸/杠/打牌）。
     *
     * @return 是否执行了动作；轮不到 AI 或牌局已结束时返回 false
     */
    public static boolean step(MahjongGame game) {
        // 是否轮到「该由 AI 走」的座位由调用方判断（多桌时人类可能坐在任意座位）
        if (game.isFinished() || game.phase() != MahjongGame.Phase.DISCARD) {
            return false;
        }
        int seat = game.current();
        MahjongGame.Player p = game.player(seat);
        if (MahjongHand.isWinning(p.hand(), p.meldCount())) {
            game.selfDrawWin(seat);
            return true;
        }
        // 暗杠
        for (Tile tile : fourOfAKind(p.hand())) {
            game.concealedKong(seat, tile);
            return true;
        }
        // 加杠
        for (Meld meld : p.melds()) {
            if (meld.type() == Meld.Type.PON && p.hand().contains(meld.mainTile())) {
                game.addedKong(seat, meld.mainTile());
                return true;
            }
        }
        game.doDiscard(seat, chooseDiscard(p.hand()));
        return true;
    }

    private static List<Tile> fourOfAKind(List<Tile> hand) {
        int[] counts = MahjongHand.counts(hand);
        List<Tile> out = new java.util.ArrayList<>();
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            if (counts[kind] == 4) {
                out.add(Tile.ofKind(kind));
            }
        }
        return out;
    }

    /**
     * 抢牌：从该座位可抢的动作里挑最有价值的一个（胡 &gt; 杠 &gt; 碰 &gt; 吃）。
     * <p>抢牌窗口是「谁先点谁拿」，所以这里只负责挑，不负责等待。</p>
     */
    public static MahjongGame.Claim bestClaim(MahjongGame game, int seat) {
        List<MahjongGame.Claim> claims = game.claimsFor(seat);
        if (claims.isEmpty()) {
            return null;
        }
        return claims.stream()
                .min(java.util.Comparator.comparingInt(c -> c.type().ordinal()))
                .orElse(null);
    }

    /** 选一张最没用的牌打出。 */
    static int chooseDiscard(List<Tile> hand) {
        int best = 0;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < hand.size(); i++) {
            int score = usefulness(hand, hand.get(i));
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    /**
     * 一张牌在当前手牌里的价值：同伴越多越值钱，孤张字牌最不值钱。
     */
    static int usefulness(List<Tile> hand, Tile tile) {
        int same = 0;
        for (Tile t : hand) {
            if (t.equals(tile)) {
                same++;
            }
        }
        int score = (same - 1) * 12;
        if (tile.honor()) {
            return score - 4;
        }
        int rank = tile.rank();
        for (int delta : new int[]{-2, -1, 1, 2}) {
            int near = rank + delta;
            if (near < 1 || near > 9) {
                continue;
            }
            for (Tile t : hand) {
                if (t.suit() == tile.suit() && t.rank() == near) {
                    // 间隔越小越容易成顺子
                    score += Math.abs(delta) == 1 ? 5 : 2;
                }
            }
        }
        if (rank == 1 || rank == 9) {
            score -= 1;
        }
        return score;
    }
}
