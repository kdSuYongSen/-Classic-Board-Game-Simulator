package com.example.gosim.mahjong;

import java.util.List;
import java.util.Random;

/**
 * 自动座位的节奏控制器：给 AI 安排「摸打」和「抢牌」的出手时刻。
 *
 * <p>单机、联机房主、以及多桌房间里的每一桌都共用它，保证三处的节奏一致：
 * 出牌后开一个 {@link #CLAIM_WINDOW_MS} 的判定窗口，AI 在窗口内的某个随机时刻
 * 提交响应（反应时间就是它实际用的毫秒数），窗口到点或全员表态后由引擎按最快者结算。</p>
 *
 * <p>引擎本身仍然不主动跑 AI；本类只负责「什么时候调用引擎」，
 * 调用方每 40~50ms 调一次 {@link #tick(long)} 即可。</p>
 */
public final class MahjongAutoPlayer {

    /** 抢牌判定窗口：从出牌到结算的最长时间。 */
    public static final int CLAIM_WINDOW_MS = 1200;
    /** AI 反应时间的下限与浮动范围（毫秒）。 */
    private static final int AI_REACT_MIN_MS = 240;
    private static final int AI_REACT_SPAN_MS = 900;
    /** AI 两手之间的停顿，避免牌局瞬间跑完看不清。 */
    private static final long AI_TURN_GAP_MS = 260;

    private final MahjongGame game;
    /** true 表示该座位由 AI 代管。 */
    private final boolean[] auto;
    private final Random random;
    /** 联机时多等一会儿：给远端玩家的点击留出网络往返时间。 */
    private final int graceMs;
    /** 各 AI 座位预定的抢牌时刻（绝对毫秒）。 */
    private final long[] reactAt = new long[MahjongGame.SEATS];
    private long nextTurnAt;
    private long windowOpenedAt;

    public MahjongAutoPlayer(MahjongGame game, boolean[] autoSeats, long seed) {
        this(game, autoSeats, seed, 0);
    }

    public MahjongAutoPlayer(MahjongGame game, boolean[] autoSeats, long seed, int graceMs) {
        this.game = game;
        this.auto = autoSeats.clone();
        this.random = new Random(seed);
        this.graceMs = Math.max(0, graceMs);
    }

    /** 该座位是否由 AI 代管。 */
    public boolean isAuto(int seat) {
        return seat >= 0 && seat < MahjongGame.SEATS && auto[seat];
    }

    /** 玩家进出时切换托管：离开交给 AI，加入收回给真人。 */
    public void setAutoSeat(int seat, boolean autoSeat) {
        if (seat >= 0 && seat < MahjongGame.SEATS) {
            auto[seat] = autoSeat;
            reactAt[seat] = 0L;
        }
    }

    /** 当前判定窗口在本机视角下的开始时刻；0 表示窗口没开。 */
    public long windowOpenedAt() {
        return windowOpenedAt;
    }

    /**
     * 推进一次。
     *
     * @return 牌局是否发生了变化（调用方据此决定重绘/广播）
     */
    public boolean tick(long now) {
        if (game.isFinished()) {
            windowOpenedAt = 0;
            return false;
        }
        if (game.claimWindowOpen()) {
            return tickClaimWindow(now);
        }
        windowOpenedAt = 0;
        if (!auto[game.current()] || now < nextTurnAt) {
            return false;
        }
        boolean changed = MahjongAi.step(game);
        if (changed) {
            nextTurnAt = now + AI_TURN_GAP_MS;
        }
        return changed;
    }

    private boolean tickClaimWindow(long now) {
        if (windowOpenedAt == 0) {
            windowOpenedAt = now;
            for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
                reactAt[seat] = game.claimsFor(seat).isEmpty() || !auto[seat]
                        ? Long.MAX_VALUE
                        : now + AI_REACT_MIN_MS + random.nextInt(AI_REACT_SPAN_MS + 1);
            }
        }
        boolean changed = false;
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            if (seat == game.current() || now < reactAt[seat]
                    || game.hasResponded(seat) || game.hasPassed(seat)) {
                continue;
            }
            List<MahjongGame.Claim> claims = game.claimsFor(seat);
            if (claims.isEmpty()) {
                continue;
            }
            MahjongGame.Claim best = MahjongAi.bestClaim(game, seat);
            if (best != null) {
                int reaction = (int) Math.min(MahjongGame.MAX_REACTION_MS, now - windowOpenedAt);
                game.submitClaim(seat, best, reaction);
                changed = true;
            }
        }
        if (game.claimWindowOpen() && now - windowOpenedAt >= CLAIM_WINDOW_MS + graceMs) {
            game.closeClaimWindow();
            changed = true;
        }
        if (!game.claimWindowOpen()) {
            windowOpenedAt = 0;
            nextTurnAt = now + AI_TURN_GAP_MS;
            changed = true;
        }
        return changed;
    }
}
