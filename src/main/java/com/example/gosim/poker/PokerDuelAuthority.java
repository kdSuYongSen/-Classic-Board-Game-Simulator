package com.example.gosim.poker;

import com.example.gosim.net.Authority;
import com.example.gosim.net.StateCodec;

import java.util.List;

/**
 * 双人 21 点的服务端权威实现：发牌、下注、摊牌都在房主这边裁决。
 * <p>隐藏信息按<b>观众视角</b>裁剪：摊牌前，客人只能拿到自己的手牌，
 * 对方的牌连点数都看不到（{@code visibleScore} 返回 -1）。
 * 牌靴（{@code shoe}）也整叠抹掉——客人一旦知道牌堆剩下什么，
 * 就能算出「下一张发给对手的牌是什么」。</p>
 * <p>座位：0 号是房主，1 号是客人。</p>
 * <p>动作协议：{@code bet|金额}、{@code hit}、{@code stand}、{@code double}、
 * {@code newround}、{@code sync}。</p>
 */
public final class PokerDuelAuthority extends Authority {

    /** 房主座位。 */
    public static final int HOST_SEAT = 0;
    /** 客人座位。 */
    public static final int GUEST_SEAT = 1;

    private final boolean hostSide;
    private final int mySeat;

    private BlackjackDuelGame duel;

    /**
     * @param hostSide 是否房主（权威）
     */
    public PokerDuelAuthority(boolean hostSide) {
        this(hostSide, 0L, false);
    }

    /**
     * 指定种子开局（测试与复盘用）。
     *
     * @param fixedSeed true 时牌序可复现
     */
    public PokerDuelAuthority(boolean hostSide, long seed, boolean fixedSeed) {
        this.hostSide = hostSide;
        this.mySeat = hostSide ? HOST_SEAT : GUEST_SEAT;
        this.duel = new BlackjackDuelGame(seed, fixedSeed);
    }

    /** 本地座位号（0 房主 / 1 客人）。 */
    public int mySeat() {
        return mySeat;
    }

    /** 对局实例。 */
    public BlackjackDuelGame duel() {
        return duel;
    }

    @Override
    public String gameKey() {
        return "poker|BLACKJACK";
    }

    @Override
    public void perform(String action) {
        if (hostSide) {
            applyLocal(action, HOST_SEAT);
            broadcast(snapshotFor(GUEST_SEAT));
        } else {
            send(action);
        }
    }

    @Override
    public String applyRemoteAction(String action) {
        // 房主代客人执行
        applyLocal(action, GUEST_SEAT);
        return snapshotFor(GUEST_SEAT);
    }

    @Override
    public void applySnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        String text = StateCodec.fromTransport(snapshot);
        int split = text.indexOf(';');
        String meta = split < 0 ? "" : text.substring(0, split);
        String body = split < 0 ? text : text.substring(split + 1);
        // meta 里的轮次与引擎字段重复，直接由引擎的字段覆盖即可
        StateCodec.decode(body, duel);
    }

    /** 给客人看的当前快照（不改变任何状态）。 */
    public String snapshotForGuest() {
        return snapshotFor(GUEST_SEAT);
    }

    /** 按观众视角生成快照。 */
    private String snapshotFor(int seat) {
        String full = StateCodec.encode(duel);
        // 摊牌后双方的牌都亮出来；摊牌前只亮自己的
        boolean showdown = duel.isFinished();
        Object view = StateCodec.parse(full, BlackjackDuelGame.class,
                (path, value) -> redact(path, value, seat, showdown));
        String meta = "turn=" + duel.turn();
        return StateCodec.toTransport(meta + ";" + StateCodec.encode(view));
    }

    /**
     * 抹掉不该看见的东西。
     * <ul>
     *   <li>牌靴：整叠抹掉（客人能算出下一张发给谁）；</li>
     *   <li>对方的牌：摊牌前抹掉，只留张数。</li>
     * </ul>
     */
    private Object redact(String path, Object value, int seat, boolean showdown) {
        if (path.equals("shoe")) {
            return List.of();
        }
        if (!showdown && path.startsWith("seats[") && path.endsWith(".cards")) {
            int owner = seatOfPath(path);
            if (owner >= 0 && owner != seat) {
                // 对方的牌在摊牌前不可见：留个空集合
                return List.of();
            }
        }
        return value;
    }

    /** 从路径里解析座位号；不是座位路径返回 -1。 */
    private static int seatOfPath(String path) {
        int at = path.indexOf("seats[");
        if (at < 0) {
            return -1;
        }
        int end = path.indexOf(']', at);
        if (end < 0) {
            return -1;
        }
        try {
            return Integer.parseInt(path.substring(at + "seats[".length(), end));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** 本地执行一个动作（seat 是行动方座位）。 */
    private void applyLocal(String action, int seat) {
        if (action == null || action.isBlank()) {
            return;
        }
        String[] parts = action.split("\\|");
        try {
            switch (parts[0]) {
                case "bet" -> {
                    if (parts.length >= 2) {
                        duel.placeBet(seat, Integer.parseInt(parts[1]));
                    }
                }
                case "hit" -> duel.hit(seat);
                case "stand" -> duel.stand(seat);
                case "double" -> duel.doubleDown(seat);
                case "newround" -> duel.startRound();
                case "sync" -> {
                    // 只是要一份当前状态
                }
                default -> {
                }
            }
        } catch (RuntimeException ignored) {
            // 动作格式不对就忽略
        }
    }
}
