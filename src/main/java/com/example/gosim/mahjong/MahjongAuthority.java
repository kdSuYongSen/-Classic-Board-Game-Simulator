package com.example.gosim.mahjong;

import com.example.gosim.net.Authority;
import com.example.gosim.net.StateCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * 麻将的服务端权威实现：房主持有真实牌局，客人只提交意图。
 * <p>座位：0 号房主（东）、1 号客人（南）、2/3 号由房主代管的 AI（西/北）。
 * 抢牌采用「谁先到谁拿」：两边面板各自把 {@code claim} 意图发给房主，
 * 房主按到达顺序执行，先到的那个立即关闭窗口，后到的自然失败。</p>
 * <p>动作协议：{@code discard|手牌索引}、{@code claim|候选序号}、{@code pass}、
 * {@code win}、{@code kong|牌种}、{@code addkong|牌种}、{@code newround}、{@code reset}、{@code sync}。</p>
 * <p>隐藏信息按观众视角裁剪：别家手牌只保留张数（牌面换成占位牌），
 * 牌墙整叠抹掉，抢牌候选只留自己的——否则客人能看到别人能不能胡。</p>
 */
public final class MahjongAuthority extends Authority {

    /** 房主座位。 */
    public static final int HOST_SEAT = 0;
    /** 客人座位。 */
    public static final int GUEST_SEAT = 1;
    /** 两个由房主代管的 AI 座位。 */
    public static final int AI_SEAT_A = 2;
    public static final int AI_SEAT_B = 3;

    private static final Tile PLACEHOLDER = Tile.ofKind(0);

    private final boolean hostSide;
    private final int mySeat;
    private final int tableIndex;
    private final MahjongGame game;
    /** 本桌由 AI 代管的座位；默认 0/1 是真人、2/3 是 AI。 */
    private final boolean[] autoSeats;

    public MahjongAuthority(boolean hostSide) {
        this(hostSide, new java.util.Random().nextLong());
    }

    /** 固定种子的构造器，便于测试与复盘。 */
    public MahjongAuthority(boolean hostSide, long seed) {
        this(hostSide, seed, hostSide ? HOST_SEAT : GUEST_SEAT,
                new boolean[]{false, false, true, true}, 0);
    }

    /**
     * 指定座位/桌号的构造器，多桌联机与观战用。
     *
     * @param mySeat     本机在这张桌上的座位；-1 表示只观战
     * @param autoSeats  这张桌上哪些座位由 AI 代管
     * @param tableIndex 桌号（0 起），仅用于显示
     */
    public MahjongAuthority(boolean hostSide, long seed, int mySeat, boolean[] autoSeats,
                            int tableIndex) {
        this.hostSide = hostSide;
        this.mySeat = mySeat;
        this.tableIndex = tableIndex;
        this.game = new MahjongGame(seed);
        this.autoSeats = autoSeats == null ? new boolean[MahjongGame.SEATS] : autoSeats.clone();
    }

    public boolean isHost() {
        return hostSide;
    }

    public int mySeat() {
        return mySeat;
    }

    /** 只观战（不看某一家手牌时 mySeat 为 -1）。 */
    public boolean isSpectator() {
        return mySeat < 0;
    }

    /** 桌号（0 起）。 */
    public int tableIndex() {
        return tableIndex;
    }

    /** 本桌哪些座位由 AI 代管（副本，调用方可以随意改）。 */
    public boolean[] autoSeats() {
        return autoSeats.clone();
    }

    /** 该座位是不是真人。 */
    public boolean isHumanSeat(int seat) {
        return seat >= 0 && seat < autoSeats.length && !autoSeats[seat];
    }

    /** 玩家进出时更新托管状态：离开的座位交给 AI，加入的座位收回给真人。 */
    public void setAutoSeat(int seat, boolean auto) {
        if (seat >= 0 && seat < autoSeats.length) {
            autoSeats[seat] = auto;
        }
    }

    /** 本地牌局（客人侧是被快照还原的视图）。 */
    public MahjongGame game() {
        return game;
    }

    @Override
    public String gameKey() {
        return "mahjong";
    }

    @Override
    public void perform(String action) {
        if (hostSide && !isSpectator()) {
            applyLocal(action, mySeat);
            broadcast(snapshotFor(peerSeat()));
        } else {
            send(action);
        }
    }

    /** 双人模式下的「对面座位」：房主看客人、客人看房主。 */
    private int peerSeat() {
        return mySeat == HOST_SEAT ? GUEST_SEAT : HOST_SEAT;
    }

    @Override
    public String applyRemoteAction(String action) {
        int seat = isSpectator() ? GUEST_SEAT : peerSeat();
        applyActionFor(seat, action);
        return snapshotFor(seat);
    }

    /** 房主：代为执行某个桌内座位的动作（多桌路由用）。 */
    public String applyActionFor(int seatInTable, String action) {
        applyLocal(action, seatInTable);
        return snapshotFor(seatInTable);
    }

    @Override
    public void applySnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        StateCodec.decode(StateCodec.fromTransport(snapshot), game);
    }

    /** 房主本地状态变化后手动广播（AI 走子、抢牌窗口推进时用）。 */
    public void publish() {
        if (hostSide) {
            broadcast(snapshotFor(peerSeat()));
        }
    }

    /** 给客人看的当前快照（不改变任何状态）。 */
    public String snapshotForGuest() {
        return snapshotFor(GUEST_SEAT);
    }

    /** 指定桌内座位的快照：别家手牌/牌墙/候选都按这个视角裁剪。 */
    public String snapshotFor(int seatInTable) {
        String full = StateCodec.encode(game);
        int seat = seatInTable;
        Object view = StateCodec.parse(full, MahjongGame.class,
                (path, value) -> redact(path, value, seat));
        return StateCodec.toTransport(StateCodec.encode(view));
    }

    /** 上帝视角：四家手牌全隐藏，牌墙也隐藏。 */
    public String spectatorSnapshot() {
        return snapshotFor(-1);
    }

    private Object redact(String path, Object value, int seat) {
        // 别家手牌：保留张数，牌面全换成占位牌
        if (path.startsWith("players[") && path.endsWith(".hand")
                && value instanceof List<?> list) {
            int owner = seatOf(path);
            if (owner >= 0 && owner != seat) {
                List<Tile> hidden = new ArrayList<>(list.size());
                for (int i = 0; i < list.size(); i++) {
                    hidden.add(PLACEHOLDER);
                }
                return hidden;
            }
        }
        // 牌墙：整叠抹掉，只留张数
        if (path.equals("wall") && value instanceof List<?> list) {
            List<Tile> hidden = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                hidden.add(PLACEHOLDER);
            }
            return hidden;
        }
        // 抢牌候选：只留自己的（否则客人能看到别人能不能胡）
        if (path.equals("pendingClaims") && value instanceof List<?> list) {
            List<Object> mine = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof MahjongGame.Claim claim && claim.seat() == seat) {
                    mine.add(claim);
                }
            }
            return mine;
        }
        // 本次窗口的提交与表态：同样只留自己的，避免暴露别人抢了什么
        if (path.equals("claimOffers") && value instanceof MahjongGame.Claim[] offers) {
            MahjongGame.Claim[] mine = new MahjongGame.Claim[offers.length];
            if (seat >= 0 && seat < mine.length) {
                mine[seat] = offers[seat];
            }
            return mine;
        }
        if (path.equals("claimReactionMs") && value instanceof int[] times) {
            int[] mine = new int[times.length];
            if (seat >= 0 && seat < mine.length) {
                mine[seat] = times[seat];
            }
            return mine;
        }
        if (path.equals("claimResponded") && value instanceof boolean[] flags) {
            boolean[] mine = new boolean[flags.length];
            if (seat >= 0 && seat < mine.length) {
                mine[seat] = flags[seat];
            }
            return mine;
        }
        return value;
    }

    private static int seatOf(String path) {
        int at = path.indexOf("players[");
        if (at < 0) {
            return -1;
        }
        int end = path.indexOf(']', at);
        if (end < 0) {
            return -1;
        }
        try {
            return Integer.parseInt(path.substring(at + "players[".length(), end));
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
                case "discard" -> {
                    if (parts.length >= 2) {
                        game.discard(seat, Integer.parseInt(parts[1]));
                    }
                }
                case "claim" -> {
                    if (parts.length >= 2) {
                        int index = Integer.parseInt(parts[1]);
                        int reaction = parts.length >= 3 ? Integer.parseInt(parts[2]) : 0;
                        List<MahjongGame.Claim> claims = game.claimsFor(seat);
                        if (index >= 0 && index < claims.size()) {
                            game.submitClaim(seat, claims.get(index), reaction);
                        }
                    }
                }
                case "pass" -> game.passClaim(seat);
                case "win" -> game.selfDrawWin(seat);
                case "kong" -> {
                    if (parts.length >= 2) {
                        game.concealedKong(seat, Tile.ofKind(Integer.parseInt(parts[1])));
                    }
                }
                case "addkong" -> {
                    if (parts.length >= 2) {
                        game.addedKong(seat, Tile.ofKind(Integer.parseInt(parts[1])));
                    }
                }
                // 只有房主能开新局/清比分：客人发来的会被忽略
                case "newround" -> {
                    if (seat == HOST_SEAT) {
                        game.startRound();
                    }
                }
                case "reset" -> {
                    if (seat == HOST_SEAT) {
                        game.resetAll();
                    }
                }
                case "sync" -> {
                    // 只是要一份当前状态
                }
                default -> {
                }
            }
        } catch (RuntimeException ignored) {
            // 动作格式不对/牌种越界就忽略这一条
        }
    }
}
