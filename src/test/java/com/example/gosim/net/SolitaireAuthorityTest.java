package com.example.gosim.net;

import com.example.gosim.solitaire.SolitaireAuthority;
import com.example.gosim.solitaire.SolitaireGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 接龙联机：双方共用一副牌轮流走棋。
 * <p>重点验证两件事：两端看到的是同一副牌（不是各发各的），
 * 以及未翻开的牌面不会过网（否则客人能算出下一张翻到什么）。</p>
 */
class SolitaireAuthorityTest {

    @BeforeAll
    static void useChinese() {
        com.example.gosim.i18n.I18n.forceLangForTests(com.example.gosim.i18n.Lang.ZH_CN);
    }

    /** 把房主与客人接成一对：房主广播的快照直接送到客人。 */
    private static void link(SolitaireAuthority host, SolitaireAuthority guest) {
        host.setBroadcaster(snapshot -> guest.applySnapshot(snapshot));
        guest.setOutbound(action -> host.applyRemoteAction(action));
    }

    @Test
    void bothSidesShareTheSameDeck() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);

        // 房主把当前这副牌广播出去
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        assertEquals(host.game().foundationCards(), guest.game().foundationCards());
        assertEquals(host.game().moveCount(), guest.game().moveCount());
        // 牌列结构一致：每列张数与明暗分布都要对得上
        for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
            assertEquals(host.game().pileSize(SolitaireGame.Pile.TABLEAU, i),
                    guest.game().pileSize(SolitaireGame.Pile.TABLEAU, i), "第 " + i + " 列张数");
            for (int p = 0; p < host.game().pileSize(SolitaireGame.Pile.TABLEAU, i); p++) {
                assertEquals(host.game().slotAt(SolitaireGame.Pile.TABLEAU, i, p).faceUp(),
                        guest.game().slotAt(SolitaireGame.Pile.TABLEAU, i, p).faceUp(),
                        "第 " + i + " 列第 " + p + " 张的明暗");
            }
        }
        assertEquals(host.game().pileSize(SolitaireGame.Pile.STOCK, 0),
                guest.game().pileSize(SolitaireGame.Pile.STOCK, 0), "牌堆张数一致");
    }

    @Test
    void faceDownCardsNeverReachTheGuest() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 牌堆整叠都是暗牌：牌面必须全是占位牌，不能是真实牌
        var hostStock = host.game().stock();
        var guestStock = guest.game().stock();
        assertEquals(hostStock.size(), guestStock.size());
        for (int i = 0; i < guestStock.size(); i++) {
            assertFalse(guestStock.get(i).faceUp(), "牌堆里的牌都是暗牌");
            assertEquals(com.example.gosim.poker.Suit.SPADES,
                    guestStock.get(i).card().suit(), "暗牌牌面必须是占位牌");
        }

        // 牌列里未翻开的牌也是占位牌，翻开的是真牌
        int hidden = 0;
        int shown = 0;
        for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
            int size = host.game().pileSize(SolitaireGame.Pile.TABLEAU, i);
            for (int p = 0; p < size; p++) {
                var h = host.game().slotAt(SolitaireGame.Pile.TABLEAU, i, p);
                var g = guest.game().slotAt(SolitaireGame.Pile.TABLEAU, i, p);
                assertEquals(h.faceUp(), g.faceUp());
                if (h.faceUp()) {
                    shown++;
                    assertEquals(h.card(), g.card(), "明牌必须是真牌");
                } else {
                    hidden++;
                    assertEquals(com.example.gosim.poker.Suit.SPADES,
                            g.card().suit(), "暗牌牌面必须是占位牌");
                }
            }
        }
        assertTrue(hidden > 0, "开局应该有暗牌");
        assertTrue(shown > 0, "开局应该有明牌");
    }

    @Test
    void turnsAlternateAndOnlyTheRightSeatMayMove() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        assertEquals(SolitaireAuthority.HOST_SEAT, host.turn(), "开局房主先走");
        assertFalse(guest.myTurn());

        // 房主走一步：抽牌，轮到客人
        host.perform("move|DRAW|STOCK|0|WASTE|0|1");
        assertEquals(SolitaireAuthority.GUEST_SEAT, host.turn(), "走完轮到客人");
        assertTrue(guest.myTurn());
    }

    @Test
    void aMoveByTheHostIsReflectedOnTheGuest() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        int stockBefore = host.game().pileSize(SolitaireGame.Pile.STOCK, 0);
        host.perform("move|DRAW|STOCK|0|WASTE|0|1");

        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        assertEquals(stockBefore - 1, guest.game().pileSize(SolitaireGame.Pile.STOCK, 0),
                "客人的牌堆也要少一张");
        assertEquals(host.game().waste().size(), guest.game().waste().size(), "弃牌堆张数一致");
        // 抽出来的那张是明牌，客人必须看到真牌面
        assertTrue(guest.game().waste().get(guest.game().waste().size() - 1).faceUp());
    }

    @Test
    void onlyTheHostCanStartANewDeal() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));
        host.perform("move|DRAW|STOCK|0|WASTE|0|1");
        int moves = host.game().moveCount();

        host.applyRemoteAction("newdeal");

        assertEquals(moves, host.game().moveCount(), "客人不能洗掉房主正在下的牌局");
    }

    @Test
    void undoIsDisabledOnline() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 房主抽一张，轮到客人。客人此时发 undo 不能把房主那一步撤掉
        host.perform("move|DRAW|STOCK|0|WASTE|0|1");
        int moves = host.game().moveCount();
        int stock = host.game().pileSize(SolitaireGame.Pile.STOCK, 0);

        host.applyRemoteAction("undo");

        assertEquals(moves, host.game().moveCount(), "联机不能悔棋");
        assertEquals(stock, host.game().pileSize(SolitaireGame.Pile.STOCK, 0), "牌堆不能被退回");
        assertEquals(SolitaireAuthority.GUEST_SEAT, host.turn(), "轮次不能被撤销动作抢走");
    }

    @Test
    void theGuestCannotMoveOnTheHostsTurn() {        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 房主还没走（turn=房主），客人抢先发意图：房主裁决时必须拒掉
        int before = host.game().moveCount();
        host.applyRemoteAction("move|DRAW|STOCK|0|WASTE|0|1");
        assertEquals(before, host.game().moveCount(), "客人不能抢在房主前面走棋");
        assertEquals(SolitaireAuthority.HOST_SEAT, host.turn(), "轮次也不该变");
    }

    @Test
    void winningIsRecordedOnBothSides() {
        SolitaireAuthority host = new SolitaireAuthority(true, 1);
        SolitaireAuthority guest = new SolitaireAuthority(false, 1);
        link(host, guest);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 造一个真正通关的局面：按花色把 52 张牌全塞进四堆基础堆
        buildWonPosition(host);
        assertTrue(host.game().isWon(), "构造的局面应当已通关");

        // 房主走一步就会记下通关者
        host.perform("move|DRAW|STOCK|0|WASTE|0|1");
        assertEquals(SolitaireAuthority.HOST_SEAT, host.winner());

        guest.applySnapshot(host.applyRemoteAction("sync"));
        assertEquals(SolitaireAuthority.HOST_SEAT, guest.winner(), "客人也要知道谁赢了");
    }

    /**
     * 造一个已通关的局面：把整副牌按花色 A→K 塞进四堆基础堆。
     * <p>接龙的通关条件是四堆基础堆合计 52 张，与是否真的摆得通无关，
     * 所以这里只需要牌数对得上。</p>
     */
    private static void buildWonPosition(SolitaireAuthority authority) {
        SolitaireGame game = authority.game();
        try {
            java.lang.reflect.Field stockField = SolitaireGame.class.getDeclaredField("stock");
            java.lang.reflect.Field foundationsField = SolitaireGame.class.getDeclaredField("foundations");
            stockField.setAccessible(true);
            foundationsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<SolitaireGame.Slot> stock =
                    (java.util.List<SolitaireGame.Slot>) stockField.get(game);
            @SuppressWarnings("unchecked")
            java.util.List<java.util.List<SolitaireGame.Slot>> foundations =
                    (java.util.List<java.util.List<SolitaireGame.Slot>>) foundationsField.get(game);

            // 牌堆里的牌加上牌列里的牌，凑成 52 张
            java.util.List<SolitaireGame.Slot> all = new java.util.ArrayList<>(stock);
            java.lang.reflect.Field tableauField = SolitaireGame.class.getDeclaredField("tableau");
            tableauField.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<java.util.List<SolitaireGame.Slot>> tableau =
                    (java.util.List<java.util.List<SolitaireGame.Slot>>) tableauField.get(game);
            for (var column : tableau) {
                all.addAll(column);
            }

            for (int suit = 0; suit < 4; suit++) {
                java.util.List<SolitaireGame.Slot> pile = foundations.get(suit);
                pile.clear();
                for (SolitaireGame.Slot slot : all) {
                    if (slot.card().suit() == com.example.gosim.poker.Suit.values()[suit]) {
                        pile.add(new SolitaireGame.Slot(slot.card(), true));
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
