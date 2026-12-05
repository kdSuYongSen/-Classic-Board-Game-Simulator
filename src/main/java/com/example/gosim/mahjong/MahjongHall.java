package com.example.gosim.mahjong;

import java.util.ArrayList;
import java.util.List;

/**
 * 多桌麻将大厅（房主侧）：2~12 位玩家按座位号每 4 人一桌，空位由 AI 补。
 *
 * <p>桌号 = 房间座位 / 4，桌内座位 = 房间座位 % 4。第 5、9 位玩家加入时
 * 自动开第 2、3 桌；玩家离开后该座位交给 AI 托管，牌局不会中断。</p>
 *
 * <p>观战位不占桌：每个观战位记住「看第几桌、跟谁的视角」，
 * 上帝视角（follow = -1）四家手牌全隐藏。</p>
 */
public final class MahjongHall {

    /** 每桌座位数。 */
    public static final int SEATS_PER_TABLE = MahjongGame.SEATS;

    private final long seed;
    private final List<MahjongAuthority> tables = new ArrayList<>();
    private final List<MahjongAutoPlayer> drivers = new ArrayList<>();
    /** 当前在座的玩家房间座位号，用来判断谁走了。 */
    private final java.util.Set<Integer> seated = new java.util.HashSet<>();
    /** 观战位：看第几桌。 */
    private final int[] watchTable;
    /** 观战位：跟哪个座位（-1 = 上帝视角）。 */
    private final int[] watchSeat;

    public MahjongHall(long seed, int spectatorSlots) {
        this.seed = seed;
        this.watchTable = new int[Math.max(0, spectatorSlots)];
        this.watchSeat = new int[Math.max(0, spectatorSlots)];
        for (int i = 0; i < watchSeat.length; i++) {
            watchSeat[i] = -1;
        }
        seatPlayer(0);   // 房主自己坐 0 号桌东位
    }

    /** 玩家入座：必要时开新桌，并把该座位从 AI 手里收回。 */
    public void seatPlayer(int roomSeat) {
        if (roomSeat < 0) {
            return;
        }
        int table = roomSeat / SEATS_PER_TABLE;
        int seat = roomSeat % SEATS_PER_TABLE;
        ensureTable(table);
        tables.get(table).setAutoSeat(seat, false);
        drivers.get(table).setAutoSeat(seat, false);
        seated.add(roomSeat);
    }

    /**
     * 按最新的玩家座位表同步：新来的入座，走掉的交给 AI。
     * <p>房主的连接回调只给人数，不给座位号，所以每次都用整份名单对齐。</p>
     */
    public void syncPlayers(List<Integer> roomSeats) {
        java.util.Set<Integer> next = new java.util.HashSet<>(roomSeats);
        for (int old : new java.util.ArrayList<>(seated)) {
            if (!next.contains(old)) {
                leavePlayer(old);
            }
        }
        for (int seat : roomSeats) {
            seatPlayer(seat);
        }
    }

    /** 玩家离开：座位交给 AI，牌局继续。 */
    public void leavePlayer(int roomSeat) {
        if (roomSeat < 0) {
            return;
        }
        int table = roomSeat / SEATS_PER_TABLE;
        int seat = roomSeat % SEATS_PER_TABLE;
        if (table >= tables.size()) {
            return;
        }
        tables.get(table).setAutoSeat(seat, true);
        drivers.get(table).setAutoSeat(seat, true);
        seated.remove(roomSeat);
    }

    private void ensureTable(int table) {
        while (tables.size() <= table) {
            int index = tables.size();
            boolean[] auto = new boolean[SEATS_PER_TABLE];
            java.util.Arrays.fill(auto, true);
            MahjongAuthority authority = new MahjongAuthority(true, seed + index,
                    index == 0 ? 0 : -1, auto, index);
            tables.add(authority);
            drivers.add(new MahjongAutoPlayer(authority.game(), auto, seed + index, 300));
        }
    }

    /** 桌数（至少 1）。 */
    public int tableCount() {
        return tables.size();
    }

    public MahjongAuthority table(int index) {
        return tables.get(Math.max(0, Math.min(index, tables.size() - 1)));
    }

    /** 玩家所在的桌号。 */
    public int tableOf(int roomSeat) {
        return Math.max(0, roomSeat) / SEATS_PER_TABLE;
    }

    /** 玩家在桌内的座位。 */
    public int seatOf(int roomSeat) {
        return Math.max(0, roomSeat) % SEATS_PER_TABLE;
    }

    /** 房主执行一个客人动作；返回动作方视角的新快照。 */
    public String applyPlayerAction(int roomSeat, String action) {
        int table = tableOf(roomSeat);
        if (table >= tables.size()) {
            return null;
        }
        return tables.get(table).applyActionFor(seatOf(roomSeat), action);
    }

    /** 某位玩家该看到的快照（自己的手牌真实，别家与牌墙裁剪）。 */
    public String snapshotForPlayer(int roomSeat) {
        int table = tableOf(roomSeat);
        if (table >= tables.size()) {
            return null;
        }
        return tables.get(table).snapshotFor(seatOf(roomSeat));
    }

    /** 观战位换桌/换视角。 */
    public void watch(int slot, int table, int followSeat) {
        if (slot < 0 || slot >= watchTable.length) {
            return;
        }
        watchTable[slot] = Math.max(0, Math.min(table, tables.size() - 1));
        watchSeat[slot] = Math.max(-1, Math.min(followSeat, SEATS_PER_TABLE - 1));
    }

    public int watchedTable(int slot) {
        return slot >= 0 && slot < watchTable.length ? watchTable[slot] : 0;
    }

    public int watchedSeat(int slot) {
        return slot >= 0 && slot < watchSeat.length ? watchSeat[slot] : -1;
    }

    /** 某观战位该看到的快照。 */
    public String snapshotForSpectator(int slot) {
        if (slot < 0 || slot >= watchTable.length) {
            return null;
        }
        MahjongAuthority table = table(Math.min(watchTable[slot], tables.size() - 1));
        int follow = watchSeat[slot];
        return follow < 0 ? table.spectatorSnapshot() : table.snapshotFor(follow);
    }

    /**
     * 推进所有桌的 AI 与抢牌判定。
     *
     * @return 是否有任何一桌发生了变化（调用方据此广播）
     */
    public boolean tick(long now) {
        boolean changed = false;
        for (MahjongAutoPlayer driver : drivers) {
            changed |= driver.tick(now);
        }
        return changed;
    }
}
