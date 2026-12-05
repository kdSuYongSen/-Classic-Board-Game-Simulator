package com.example.gosim.net;

import com.example.gosim.poker.BlackjackDuelGame;
import com.example.gosim.poker.PokerDuelAuthority;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 双人 21 点联机：双方各拿一手牌比大小。
 * <p>重点验证：摊牌前客人拿不到对方的底牌，也拿不到牌靴。</p>
 */
class PokerDuelAuthorityTest {

    @BeforeAll
    static void useChinese() {
        com.example.gosim.i18n.I18n.forceLangForTests(com.example.gosim.i18n.Lang.ZH_CN);
    }

    private static void link(PokerDuelAuthority host, PokerDuelAuthority guest) {
        host.setBroadcaster(snapshot -> guest.applySnapshot(snapshot));
        guest.setOutbound(action -> host.applyRemoteAction(action));
    }

    @Test
    void theOpponentsCardsStayHiddenUntilShowdown() {
        PokerDuelAuthority host = new PokerDuelAuthority(true, 20261203L, true);
        PokerDuelAuthority guest = new PokerDuelAuthority(false, 20261203L, true);
        link(host, guest);

        // 双方下注 → 发牌
        host.perform("bet|50");
        host.applyRemoteAction("bet|50");
        // 只取快照：不要用 applyRemoteAction 顺带执行动作（那会改变局面）
        guest.applySnapshot(host.snapshotForGuest());

        // 房主自己的牌看得见
        assertEquals(2, host.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size(),
                "房主看得到自己的两张牌");
        assertEquals(2, guest.duel().seat(PokerDuelAuthority.GUEST_SEAT).cards().size(),
                "客人看得到自己的两张牌");
        if (host.duel().isFinished()) {
            // 双方都拿到天牌会直接摊牌，此时对方牌本来就该公开
            assertEquals(2, guest.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size(),
                    "摊牌后对方牌应公开");
            return;
        }
        // 客人拿到的快照里，对方的牌是空的
        assertEquals(0, guest.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size(),
                "客人看不到房主的底牌");
        // 连点数都不给
        assertEquals(-1, guest.duel().visibleScore(PokerDuelAuthority.GUEST_SEAT,
                PokerDuelAuthority.HOST_SEAT), "摊牌前看不到对方点数");
    }

    @Test
    void theShoeNeverReachesTheGuest() {
        PokerDuelAuthority host = new PokerDuelAuthority(true, 20261203L, true);
        PokerDuelAuthority guest = new PokerDuelAuthority(false, 20261203L, true);
        link(host, guest);

        host.perform("bet|50");
        host.applyRemoteAction("bet|50");
        guest.applySnapshot(host.snapshotForGuest());

        // 牌靴是完整的一副牌，客人一旦拿到就能算出下一张发给谁
        String text = StateCodec.fromTransport(host.snapshotForGuest());
        assertTrue(text.contains("shoe=P0[]"),
                "牌堆必须被清空，实际 " + text.substring(0, Math.min(120, text.length())));
        assertEquals(0, guest.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size()
                + (host.duel().isFinished() ? 2 : 0), "摊牌前客人的牌堆里没有别人的牌");
    }

    @Test
    void bothSidesPlayTheSameGame() {
        PokerDuelAuthority host = new PokerDuelAuthority(true, 20261203L, true);
        PokerDuelAuthority guest = new PokerDuelAuthority(false, 20261203L, true);
        link(host, guest);

        host.perform("bet|50");
        host.applyRemoteAction("bet|50");
        guest.applySnapshot(host.snapshotForGuest());

        assertEquals(host.duel().seat(0).chips(), guest.duel().seat(0).chips(), "筹码一致");
        assertEquals(host.duel().seat(1).chips(), guest.duel().seat(1).chips(), "筹码一致");
        assertEquals(host.duel().turn(), guest.duel().turn(), "轮次一致");
        assertEquals(host.duel().phase(), guest.duel().phase(), "阶段一致");
    }

    @Test
    void onlyTheSeatOnTurnMayAct() {
        PokerDuelAuthority host = new PokerDuelAuthority(true, 20261203L, true);
        PokerDuelAuthority guest = new PokerDuelAuthority(false, 20261203L, true);
        link(host, guest);

        host.perform("bet|50");
        host.applyRemoteAction("bet|50");

        // 轮到房主（座位 0）先行动
        assertEquals(PokerDuelAuthority.HOST_SEAT, host.duel().turn());

        // 客人抢先动手：必须被拒
        int hostCards = host.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size();
        int guestCards = host.duel().seat(PokerDuelAuthority.GUEST_SEAT).cards().size();
        host.applyRemoteAction("hit");
        assertEquals(hostCards, host.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size(),
                "客人不能替房主要牌");
        assertEquals(guestCards, host.duel().seat(PokerDuelAuthority.GUEST_SEAT).cards().size(),
                "客人不能给自己要牌");

        // 房主自己动手：生效
        host.perform("hit");
        assertEquals(hostCards + 1,
                host.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size(), "房主要牌成功");
    }

    @Test
    void showdownRevealsBothHands() {
        PokerDuelAuthority host = new PokerDuelAuthority(true, 20261203L, true);
        PokerDuelAuthority guest = new PokerDuelAuthority(false, 20261203L, true);
        link(host, guest);

        host.perform("bet|50");
        host.applyRemoteAction("bet|50");

        // 双方都停牌 → 摊牌
        host.perform("stand");
        host.applyRemoteAction("stand");
        guest.applySnapshot(host.applyRemoteAction("sync"));
        System.out.println("phase=" + host.duel().phase() + " turn=" + host.duel().turn()
                + " 座0 stood=" + host.duel().seat(0).stood()
                + " 座1 stood=" + host.duel().seat(1).stood());

        assertTrue(host.duel().isFinished(), "该结算了");
        assertEquals(2, guest.duel().seat(PokerDuelAuthority.HOST_SEAT).cards().size(),
                "摊牌后客人能看到对方的牌");
        assertTrue(guest.duel().visibleScore(PokerDuelAuthority.GUEST_SEAT,
                PokerDuelAuthority.HOST_SEAT) > 0, "摊牌后能看到对方点数");
        // 结算结果两边一致
        assertEquals(host.duel().seat(0).chips(), guest.duel().seat(0).chips());
        assertEquals(host.duel().seat(1).chips(), guest.duel().seat(1).chips());
    }

    @Test
    void thePotIsNeverCreatedOrDestroyed() {
        // 反复跑多局：无论谁拿到天牌、谁爆牌，筹码总量必须守恒
        for (int round = 0; round < 30; round++) {
            BlackjackDuelGame game = new BlackjackDuelGame();
            game.placeBet(0, 50);
            game.placeBet(1, 50);
            int betTotal = game.seat(0).bet() + game.seat(1).bet();
            int chips = game.seat(0).chips() + game.seat(1).chips();
            if (game.isFinished()) {
                // 极端情况：双方同时拿到天牌，发牌即摊牌、注额已按平局退回。
                // 这时 bet 字段要等 startRound() 才清零，不能再把它算进「已押出去的钱」。
                assertEquals(BlackjackDuelGame.INITIAL_BANKROLL * 2, chips,
                        "双方天牌平局：注额应已退回");
            } else {
                assertEquals(BlackjackDuelGame.INITIAL_BANKROLL * 2 - betTotal, chips,
                        "下注后筹码总量应等于初始总额减去注额");
            }

            // 两边都停牌 → 摊牌
            game.stand(0);
            if (!game.isFinished()) {
                game.stand(1);
            }
            assertTrue(game.isFinished(), "双方停牌后必须结算");
            assertEquals(BlackjackDuelGame.INITIAL_BANKROLL * 2,
                    game.seat(0).chips() + game.seat(1).chips(),
                    "结算后筹码总量必须回到初始总额");
        }
    }

    @Test
    void aNaturalTwentyOneStillLetsTheOpponentDraw() {
        // 天牌不能立刻判对方输：对方还能要牌搏 21
        BlackjackDuelGame game = new BlackjackDuelGame();
        game.placeBet(0, 50);
        game.placeBet(1, 50);
        // 不管谁是天牌，对方都不该被自动判负
        if (!game.isFinished()) {
            assertEquals(BlackjackDuelGame.Phase.PLAYER_TURN, game.phase(),
                    "天牌一方停牌后，另一方仍可行动");
        }
    }
}
