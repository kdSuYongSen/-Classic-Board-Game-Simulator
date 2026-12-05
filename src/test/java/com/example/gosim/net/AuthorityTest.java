package com.example.gosim.net;

import com.example.gosim.flight.FlightAuthority;
import com.example.gosim.flight.FlightColor;
import com.example.gosim.junqi.JunqiAuthority;
import com.example.gosim.junqi.JunqiGame;
import com.example.gosim.junqi.JunqiKind;
import com.example.gosim.chess.PieceColor;
import com.example.gosim.poker.Deck;
import com.example.gosim.poker.DouDizhuGame;
import com.example.gosim.poker.PokerAuthority;
import com.example.gosim.poker.ZhaJinHuaGame;
import com.example.gosim.poker.PokerVariant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 服务端权威对局的核心约定：
 * <ul>
 *   <li>随机（骰子）只在房主那边产生；</li>
 *   <li>隐藏信息（暗棋、对手底牌）按观众视角裁剪，根本不过网；</li>
 *   <li>客人的动作由房主裁决，两端最终局面一致。</li>
 * </ul>
 */
class AuthorityTest {

    // ------------------------------------------------------------ 飞行棋

    @Test
    void flightDiceComesFromTheHostOnly() throws Exception {
        FlightAuthority host = new FlightAuthority(true, FlightColor.RED, FlightColor.BLUE);
        FlightAuthority guest = new FlightAuthority(false, FlightColor.BLUE, FlightColor.RED);
        // 先让红方有一架飞机在航线上：否则开局掷 1-5 会「无子可动」自动轮空，骰点被清零
        setFlightProgress(host.game(), FlightColor.RED, 0, 10);

        // 房主先掷：骰子由房主的随机数产生
        host.perform("roll");
        int dice = host.game().dice();
        assertTrue(dice >= 1 && dice <= 6, "有子可动时骰点应保留");

        // 广播给客人后，两端点数一致
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);
        assertEquals(dice, guest.game().dice());
        assertEquals(host.game().current(), guest.game().current());
    }

    private static void setFlightProgress(com.example.gosim.flight.FlightGame game,
                                          FlightColor color, int index, int progress) throws Exception {
        java.lang.reflect.Field field = com.example.gosim.flight.FlightGame.Plane.class
                .getDeclaredField("progress");
        field.setAccessible(true);
        field.setInt(game.plane(color, index), progress);
    }

    @Test
    void flightGuestCannotRollOutOfTurn() {
        FlightAuthority host = new FlightAuthority(true, FlightColor.RED, FlightColor.BLUE);
        FlightAuthority guest = new FlightAuthority(false, FlightColor.BLUE, FlightColor.RED);

        // 房主还没走，轮到红方；客人（蓝方）不能自己掷
        host.applyRemoteAction("roll");
        int before = host.game().dice();
        host.applyRemoteAction("roll");   // 客人意图掷骰，但还没轮到蓝方
        assertEquals(before, host.game().dice(), "不是自己的回合，意图应被拒绝");
    }

    @Test
    void flightMoveIsJudgedByTheHostAndBothSidesMatch() throws Exception {
        FlightAuthority host = new FlightAuthority(true, FlightColor.RED, FlightColor.BLUE);
        FlightAuthority guest = new FlightAuthority(false, FlightColor.BLUE, FlightColor.RED);
        setFlightProgress(host.game(), FlightColor.RED, 0, 10);

        host.perform("roll");
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        // 房主走一步，广播后两端一致
        host.perform("move|0");
        guest.applySnapshot(host.applyRemoteAction("sync"));
        assertEquals(host.game().plane(FlightColor.RED, 0).progress(),
                guest.game().plane(FlightColor.RED, 0).progress());
        assertEquals(host.game().current(), guest.game().current());
    }

    // ------------------------------------------------------------ 军棋

    @Test
    void undealtDeckNeverReachesTheGuest() throws Exception {
        // 牌堆一旦过网，客人就能算出「下一张发什么牌」，暗牌保护形同虚设
        PokerAuthority host = new PokerAuthority(true, PokerVariant.ZHAJINHUA);
        String text = StateCodec.fromTransport(host.applyRemoteAction("sync"));

        ZhaJinHuaGame view = StateCodec.parse(text, ZhaJinHuaGame.class);
        java.lang.reflect.Field field = ZhaJinHuaGame.class.getDeclaredField("deck");
        field.setAccessible(true);
        Deck deck = (Deck) field.get(view);
        assertEquals(0, deck.size(), "客人不能拿到未发的牌堆");
        assertEquals(3, view.seat(PokerAuthority.GUEST_SEAT).cards().size(), "只拿到自己的 3 张");
        assertEquals(0, view.seat(PokerAuthority.HOST_SEAT).cards().size(), "看不到房主的底牌");
    }

    @Test
    void douDizhuBottomCardsStayHiddenUntilLandlordIsChosen() throws Exception {
        PokerAuthority host = new PokerAuthority(true, PokerVariant.DOUDIZHU);
        String text = StateCodec.fromTransport(host.applyRemoteAction("sync"));

        DouDizhuGame view = StateCodec.parse(text, DouDizhuGame.class);
        assertEquals(0, view.bottomCards().size(), "叫牌阶段的底牌不能公开");
        assertEquals(0, deckSizeOf(view), "牌堆也不能公开");

        // 三个都叫完牌、地主定了之后，底牌本来就该公开
        host.perform("bid|3");
        host.perform("bid|0");
        host.perform("bid|0");
        String after = StateCodec.fromTransport(host.applyRemoteAction("sync"));
        DouDizhuGame settled = StateCodec.parse(after, DouDizhuGame.class);
        assertEquals(3, settled.bottomCards().size(), "定地主后底牌公开是规则");
        assertEquals(0, deckSizeOf(settled), "牌堆任何时候都不能公开");
    }

    private static int deckSizeOf(DouDizhuGame game) throws Exception {
        java.lang.reflect.Field field = DouDizhuGame.class.getDeclaredField("deck");
        field.setAccessible(true);
        return ((Deck) field.get(game)).size();
    }

    @Test
    void junqiHiddenPiecesNeverReachTheGuest() {
        JunqiAuthority host = new JunqiAuthority(true, JunqiGame.Mode.FANQI);
        JunqiAuthority guest = new JunqiAuthority(false, JunqiGame.Mode.FANQI);

        // 翻棋之前，所有子都是背面
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        int hiddenOnHost = 0;
        int hiddenOnGuest = 0;
        java.util.Set<JunqiKind> guestHiddenKinds = new java.util.HashSet<>();
        for (int r = 0; r < com.example.gosim.junqi.JunqiBoard.ROWS; r++) {
            for (int c = 0; c < com.example.gosim.junqi.JunqiBoard.COLS; c++) {
                var hostPiece = host.game().board().get(r, c);
                var guestPiece = guest.game().board().get(r, c);
                if (hostPiece != null && !hostPiece.revealed()) {
                    hiddenOnHost++;
                }
                if (guestPiece != null && !guestPiece.revealed()) {
                    hiddenOnGuest++;
                    guestHiddenKinds.add(guestPiece.kind());
                }
            }
        }
        assertTrue(hiddenOnHost > 0, "翻棋局开局时应有大量背面棋子");
        assertEquals(hiddenOnHost, hiddenOnGuest, "背面的数量要一致");
        // 客人那边的背面棋子全是同一个占位兵种：说明真实兵种没有过网
        assertEquals(1, guestHiddenKinds.size(),
                "客人看到的背面棋子应统一为占位兵种，实际 " + guestHiddenKinds);
    }

    @Test
    void junqiFlipAndMoveAreDecidedByTheHost() {
        JunqiAuthority host = new JunqiAuthority(true, JunqiGame.Mode.FANQI);
        JunqiAuthority guest = new JunqiAuthority(false, JunqiGame.Mode.FANQI);

        // 找一枚还没翻开的子来翻
        int fr = -1;
        int fc = -1;
        for (int r = 0; r < com.example.gosim.junqi.JunqiBoard.ROWS && fr < 0; r++) {
            for (int c = 0; c < com.example.gosim.junqi.JunqiBoard.COLS; c++) {
                var piece = host.game().board().get(r, c);
                if (piece != null && !piece.revealed()) {
                    fr = r;
                    fc = c;
                    break;
                }
            }
        }
        assertTrue(fr >= 0, "开局应有背面的棋子");

        // 房主翻棋
        host.perform("flip|" + fr + "|" + fc);
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        int revealed = 0;
        for (int r = 0; r < com.example.gosim.junqi.JunqiBoard.ROWS; r++) {
            for (int c = 0; c < com.example.gosim.junqi.JunqiBoard.COLS; c++) {
                var hostPiece = host.game().board().get(r, c);
                var guestPiece = guest.game().board().get(r, c);
                if (hostPiece != null && hostPiece.revealed()) {
                    revealed++;
                    assertEquals(hostPiece.kind(), guestPiece.kind(), "翻开的子要同步");
                    assertEquals(hostPiece.color(), guestPiece.color());
                }
            }
        }
        assertTrue(revealed >= 1, "应至少翻开一枚");
        assertEquals(host.game().current(), guest.game().current());
    }

    @Test
    void junqiGuestsOwnHiddenPiecesAreVisibleToItself() {
        JunqiAuthority host = new JunqiAuthority(true, JunqiGame.Mode.SETUP);
        JunqiAuthority guest = new JunqiAuthority(false, JunqiGame.Mode.SETUP);
        guest.applySnapshot(host.applyRemoteAction("sync"));

        // 布阵暗棋：自己的子看得见，对手的看不见
        int mineVisible = 0;
        int theirsVisible = 0;
        for (int r = 0; r < com.example.gosim.junqi.JunqiBoard.ROWS; r++) {
            for (int c = 0; c < com.example.gosim.junqi.JunqiBoard.COLS; c++) {
                var guestPiece = guest.game().board().get(r, c);
                if (guestPiece == null) {
                    continue;
                }
                if (guestPiece.color() == PieceColor.BLACK) {
                    mineVisible++;
                } else if (guestPiece.revealed()) {
                    theirsVisible++;
                }
            }
        }
        assertTrue(mineVisible > 0, "自己的子应该看得见");
        assertEquals(0, theirsVisible, "对手没翻开的子不能看见");
    }

    // ------------------------------------------------------------ 扑克

    @Test
    void pokerOpponentHoleCardsNeverReachTheGuest() {
        PokerAuthority host = new PokerAuthority(true, PokerVariant.ZHAJINHUA);
        PokerAuthority guest = new PokerAuthority(false, PokerVariant.ZHAJINHUA);

        // 房主先看牌并跟注
        host.perform("look");
        host.perform("call");
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        assertFalse(host.zjh().seat(PokerAuthority.HOST_SEAT).cards().isEmpty(),
                "房主自己的牌当然还在");
        assertTrue(guest.zjh().seat(PokerAuthority.HOST_SEAT).cards().isEmpty(),
                "对手的暗牌不能传到客人那边");
        assertFalse(guest.zjh().seat(PokerAuthority.GUEST_SEAT).cards().isEmpty(),
                "客人自己的牌要看得见");
    }

    @Test
    void pokerGuestActionIsJudgedByTheHostAndPotMatches() {
        PokerAuthority host = new PokerAuthority(true, PokerVariant.ZHAJINHUA);
        PokerAuthority guest = new PokerAuthority(false, PokerVariant.ZHAJINHUA);

        host.perform("look");
        host.perform("call");
        int potAfterHost = host.zjh().pot();

        // 客人跟注：房主裁决后两端底池一致
        guest.perform("call");
        String snapshot = host.applyRemoteAction("call");
        guest.applySnapshot(snapshot);

        assertEquals(host.zjh().pot(), guest.zjh().pot());
        assertTrue(host.zjh().pot() > potAfterHost, "客人跟注后底池应该变大");
        assertEquals(host.zjh().turn(), guest.zjh().turn());
    }

    @Test
    void pokerAiSeatIsDrivenByTheHost() {
        PokerAuthority host = new PokerAuthority(true, PokerVariant.DOUDIZHU);
        PokerAuthority guest = new PokerAuthority(false, PokerVariant.DOUDIZHU);

        // 房主叫分，AI 座位自动跟上（跑在房主这边）
        host.perform("bid|2");
        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        assertEquals(host.ddz().bidTurn(), guest.ddz().bidTurn(), "叫分轮次要一致");
        assertEquals(host.ddz().highestBid(), guest.ddz().highestBid());
    }

    @Test
    void pokerTexasHoldemHoleCardsAreRedacted() {
        PokerAuthority host = new PokerAuthority(true, PokerVariant.TEXAS_HOLDEM);
        PokerAuthority guest = new PokerAuthority(false, PokerVariant.TEXAS_HOLDEM);

        String snapshot = host.applyRemoteAction("sync");
        guest.applySnapshot(snapshot);

        assertTrue(host.holdem().seat(PokerAuthority.HOST_SEAT).hole().size() >= 2);
        assertTrue(guest.holdem().seat(PokerAuthority.HOST_SEAT).hole().isEmpty(),
                "对手的底牌不能传到客人那边");
        assertTrue(guest.holdem().seat(PokerAuthority.GUEST_SEAT).hole().size() >= 2,
                "自己的底牌要看得见");
    }

    @Test
    void everyAuthorityHasAStableGameKey() {
        assertEquals("flight", new FlightAuthority(true, FlightColor.RED, FlightColor.BLUE).gameKey());
        assertEquals("junqi|FANQI", new JunqiAuthority(true, JunqiGame.Mode.FANQI).gameKey());
        assertEquals("poker|ZHAJINHUA", new PokerAuthority(true, PokerVariant.ZHAJINHUA).gameKey());
    }
}
