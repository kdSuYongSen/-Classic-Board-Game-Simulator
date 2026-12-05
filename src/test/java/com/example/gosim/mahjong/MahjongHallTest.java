package com.example.gosim.mahjong;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 多桌大厅：2~12 人分桌、空位 AI 补、观战换桌换视角，以及每桌快照的隐藏信息。
 */
class MahjongHallTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static MahjongAuthority viewFor(int seat) {
        return new MahjongAuthority(false, 1L, seat, new boolean[4], seat / 4);
    }

    @Test
    void twoPlayersShareOneTableAndAiFillsTheRest() {
        MahjongHall hall = new MahjongHall(11L, 6);
        hall.seatPlayer(1);

        assertEquals(1, hall.tableCount());
        boolean[] auto = hall.table(0).autoSeats();
        assertFalse(auto[0], "房主是真人");
        assertFalse(auto[1], "客人是真人");
        assertTrue(auto[2] && auto[3], "空位由 AI 补");
    }

    @Test
    void fifthPlayerOpensTheSecondTable() {
        MahjongHall hall = new MahjongHall(12L, 6);
        for (int seat = 1; seat <= 4; seat++) {
            hall.seatPlayer(seat);
        }

        assertEquals(2, hall.tableCount(), "第 5 位玩家开第 2 桌");
        assertEquals(0, hall.tableOf(3));
        assertEquals(1, hall.tableOf(4));
        assertEquals(1, hall.tableOf(7));
        assertEquals(0, hall.seatOf(4));
        assertEquals(3, hall.seatOf(7));
        assertEquals(3, hall.seatOf(3));

        boolean[] table0 = hall.table(0).autoSeats();
        boolean[] table1 = hall.table(1).autoSeats();
        for (int seat = 0; seat < 4; seat++) {
            assertFalse(table0[seat], "第 1 桌四个真人");
        }
        assertFalse(table1[0], "第 5 位玩家坐第 2 桌东位");
        assertTrue(table1[1] && table1[2] && table1[3], "第 2 桌其余座位是 AI");
    }

    @Test
    void twelvePlayersFillThreeTables() {
        MahjongHall hall = new MahjongHall(13L, 6);
        for (int seat = 1; seat < 12; seat++) {
            hall.seatPlayer(seat);
        }
        assertEquals(3, hall.tableCount());
        for (int table = 0; table < 3; table++) {
            for (boolean auto : hall.table(table).autoSeats()) {
                assertFalse(auto, "12 人正好坐满 3 桌");
            }
        }
    }

    @Test
    void leavingHandsTheSeatToAi() {
        MahjongHall hall = new MahjongHall(14L, 6);
        hall.seatPlayer(1);
        hall.leavePlayer(1);

        assertTrue(hall.table(0).autoSeats()[1], "客人走了由 AI 托管");
        hall.syncPlayers(List.of(0));
        assertTrue(hall.table(0).autoSeats()[1]);
    }

    @Test
    void snapshotForPlayerHidesOtherHandsAndTheWall() {
        MahjongHall hall = new MahjongHall(15L, 6);
        hall.seatPlayer(1);

        MahjongAuthority view = viewFor(0);
        view.applySnapshot(hall.snapshotForPlayer(0));

        assertEquals(hall.table(0).game().player(0).hand(), view.game().player(0).hand(),
                "自己的手牌是真实牌面");
        for (Tile tile : view.game().player(1).hand()) {
            assertEquals(Tile.ofKind(0), tile, "别家手牌只能是占位牌");
        }
        for (Tile tile : view.game().wall()) {
            assertEquals(Tile.ofKind(0), tile, "牌墙牌面不能过网");
        }
    }

    @Test
    void fifthPlayerGetsTheSecondTablesView() {
        MahjongHall hall = new MahjongHall(16L, 6);
        for (int seat = 1; seat <= 4; seat++) {
            hall.seatPlayer(seat);
        }
        MahjongAuthority view = viewFor(4);
        view.applySnapshot(hall.snapshotForPlayer(4));

        assertEquals(hall.table(1).game().player(0).hand(), view.game().player(0).hand(),
                "第 5 位玩家看到的是第 2 桌、自己的手牌");
        for (Tile tile : view.game().player(1).hand()) {
            assertEquals(Tile.ofKind(0), tile, "同桌别家的手牌仍然隐藏");
        }
    }

    @Test
    void spectatorGodViewHidesEveryHand() {
        MahjongHall hall = new MahjongHall(17L, 6);
        hall.seatPlayer(1);
        hall.watch(0, 0, -1);

        MahjongAuthority view = new MahjongAuthority(false, 1L, -1, new boolean[4], 0);
        view.applySnapshot(hall.snapshotForSpectator(0));

        for (int seat = 0; seat < 4; seat++) {
            for (Tile tile : view.game().player(seat).hand()) {
                assertEquals(Tile.ofKind(0), tile, "上帝视角看不到任何手牌: seat " + seat);
            }
        }
    }

    @Test
    void spectatorCanFollowOneSeatAndSwitchTable() {
        MahjongHall hall = new MahjongHall(18L, 6);
        for (int seat = 1; seat <= 4; seat++) {
            hall.seatPlayer(seat);
        }
        hall.watch(0, 0, 2);

        MahjongAuthority view = new MahjongAuthority(false, 1L, -1, new boolean[4], 0);
        view.applySnapshot(hall.snapshotForSpectator(0));
        assertEquals(hall.table(0).game().player(2).hand(), view.game().player(2).hand(),
                "跟随座位 2 时能看到他的手牌");
        for (Tile tile : view.game().player(0).hand()) {
            assertEquals(Tile.ofKind(0), tile, "其他人的手牌仍然隐藏");
        }

        hall.watch(0, 1, 0);
        view.applySnapshot(hall.snapshotForSpectator(0));
        assertEquals(hall.table(1).game().player(0).hand(), view.game().player(0).hand(),
                "换到第 2 桌、跟随该桌东位");
    }

    @Test
    void aiKeepsAllAiTablesMoving() {
        MahjongHall hall = new MahjongHall(19L, 6);
        hall.leavePlayer(0);   // 房主也交给 AI，四家全自动

        long now = 1_000_000;
        for (int i = 0; i < 600; i++) {
            now += 50;
            hall.tick(now);
        }

        assertTrue(hall.table(0).game().player(0).discards().size() > 0
                        || hall.table(0).game().isFinished(),
                "全 AI 的桌子应能自己走起来");
    }

    @Test
    void spectatorsDoNotCountAsTables() {
        MahjongHall hall = new MahjongHall(20L, 6);
        assertEquals(1, hall.tableCount(), "一个玩家时只有 1 桌");
        hall.watch(5, 2, -1);
        assertEquals(0, hall.watchedTable(5), "桌号越界会被夹到现有桌");
    }
}
