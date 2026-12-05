package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.mahjong.MahjongGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 麻将面板冒烟：布局、绘制、手牌命中、重开与比分重置。 */
class MahjongPanelTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void paintsWithoutThrowing() {
        MahjongPanel panel = new MahjongPanel(null, 20261204L);
        panel.setSize(980, 720);
        panel.doLayout();
        BufferedImage image = new BufferedImage(980, 720, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        assertNotNull(image);
    }

    @Test
    void handHitTestFindsEveryTile() {
        MahjongPanel panel = new MahjongPanel(null, 7L);
        panel.setSize(980, 720);
        panel.doLayout();
        int handSize = panel.game().player(MahjongGame.HUMAN).handSize();
        assertEquals(14, handSize, "庄家起手 14 张");
        for (int i = 0; i < handSize; i++) {
            Point p = panel.surface().handCenter(i);
            assertEquals(i, panel.surface().handIndexAt(p.x, p.y), "第 " + i + " 张应能点中");
        }
    }

    @Test
    void newRoundAndResetKeepInvariants() {
        MahjongPanel panel = new MahjongPanel(null, 11L);
        panel.setSize(980, 720);
        panel.doLayout();
        panel.game().discard(0);
        panel.newRound();
        assertEquals(14, panel.game().player(panel.game().dealer()).handSize());
        panel.resetScores();
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            assertEquals(0, panel.game().player(seat).score(), "重置后比分归零");
        }
        assertFalse(panel.isFinished());
    }

    @Test
    void gameStartsWithPlayerAsDealer() {
        MahjongPanel panel = new MahjongPanel(null, 3L);
        assertEquals(MahjongGame.HUMAN, panel.game().dealer());
        assertTrue(panel.game().canHumanDiscard(), "庄家先打牌");
    }

    @Test
    void aiRunsBackToThePlayer() {
        MahjongPanel panel = new MahjongPanel(null, 9L);
        panel.setSize(980, 720);
        panel.doLayout();
        long[] now = {1_000_000L};
        panel.setClockForTests(() -> now[0]);
        panel.game().discard(0);   // 玩家打一张，接下来由 AI 或响应推进
        int guard = 0;
        while (guard++ < 300 && !panel.game().canHumanDiscard()
                && !panel.game().waitingForHumanClaim() && !panel.isFinished()) {
            now[0] += 300;         // 模拟时间流逝：抢牌窗口与 AI 节奏都靠它推进
            panel.aiTickForTests();
        }
        assertTrue(panel.game().canHumanDiscard() || panel.game().waitingForHumanClaim()
                        || panel.isFinished(),
                "AI 应推进到玩家回合、等待玩家响应或牌局结束");
        panel.resetScores();   // 顺手停掉测试期间启动的 AI 定时器
    }

    @Test
    void guestPanelUsesGuestSeatAndOwnHand() {
        com.example.gosim.mahjong.MahjongAuthority host =
                new com.example.gosim.mahjong.MahjongAuthority(true, 31L);
        com.example.gosim.mahjong.MahjongAuthority guest =
                new com.example.gosim.mahjong.MahjongAuthority(false, 31L);
        host.setBroadcaster(snapshot -> guest.applySnapshot(snapshot));
        guest.setOutbound(action -> host.applyRemoteAction(action));
        guest.applySnapshot(host.applyRemoteAction("sync"));

        MahjongPanel panel = new MahjongPanel(null, 1L);
        panel.setAuthority(guest);
        panel.setSize(980, 720);
        panel.doLayout();

        assertEquals(13, panel.game().player(1).handSize(), "客人是南家，闲家 13 张");
        // 点击命中按本地座位（南家）的手牌算
        Point first = panel.surface().handCenter(0);
        assertEquals(0, panel.surface().handIndexAt(first.x, first.y));
        // 联机视图里别人的手牌是占位牌
        for (var tile : panel.game().player(0).hand()) {
            assertEquals(com.example.gosim.mahjong.Tile.ofKind(0), tile);
        }
    }

    @Test
    void guestPanelShowsClaimButtonsAndClickingThemReachesTheHost() throws Exception {
        com.example.gosim.mahjong.MahjongAuthority host =
                new com.example.gosim.mahjong.MahjongAuthority(true, 41L);
        com.example.gosim.mahjong.MahjongAuthority guest =
                new com.example.gosim.mahjong.MahjongAuthority(false, 41L);
        host.setBroadcaster(snapshot -> guest.applySnapshot(snapshot));
        guest.setOutbound(action -> host.applyRemoteAction(action));

        // 房主打出 5 万，客人手里一对 5 万 → 客人应该看到「碰 5万」
        setHand(host.game(), 0, java.util.List.of(
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.WAN, 5),
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.TONG, 1)));
        setHand(host.game(), 1, java.util.List.of(
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.WAN, 5),
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.WAN, 5)));
        // 另外两家手里没有 5 万，否则他们也能抢，窗口不会因客人表态而结算
        setHand(host.game(), 2, java.util.List.of(
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.TIAO, 1)));
        setHand(host.game(), 3, java.util.List.of(
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.TIAO, 2)));
        guest.applySnapshot(host.applyRemoteAction("sync"));

        MahjongPanel panel = new MahjongPanel(null, 1L);
        panel.setAuthority(guest);
        panel.setSize(980, 720);
        panel.doLayout();

        host.perform("discard|0");
        panel.refreshForTests();

        javax.swing.JButton pon = findButton(panel, "碰");
        assertNotNull(pon, "客人应看到「碰」按钮");
        pon.doClick();

        assertEquals(1, host.game().player(1).melds().size(), "客人点击后房主应执行碰");
        assertEquals(1, host.game().current(), "抢到牌的客人接着打");
        assertTrue(host.game().lastReactionMs(1) >= 0, "房主要记下客人的手速");
    }

    private static javax.swing.JButton findButton(MahjongPanel panel, String prefix)
            throws Exception {
        java.lang.reflect.Field field = MahjongPanel.class.getDeclaredField("actionArea");
        field.setAccessible(true);
        javax.swing.JPanel area = (javax.swing.JPanel) field.get(panel);
        for (java.awt.Component component : area.getComponents()) {
            if (component instanceof javax.swing.JButton button
                    && button.getText() != null && button.getText().startsWith(prefix)) {
                return button;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void setHand(MahjongGame game, int seat,
                                java.util.List<com.example.gosim.mahjong.Tile> hand)
            throws Exception {
        java.lang.reflect.Field playersField = MahjongGame.class.getDeclaredField("players");
        playersField.setAccessible(true);
        java.util.List<MahjongGame.Player> players =
                (java.util.List<MahjongGame.Player>) playersField.get(game);
        java.lang.reflect.Field handField = MahjongGame.Player.class.getDeclaredField("hand");
        handField.setAccessible(true);
        java.util.List<com.example.gosim.mahjong.Tile> target =
                (java.util.List<com.example.gosim.mahjong.Tile>) handField.get(players.get(seat));
        target.clear();
        target.addAll(hand);
    }

}
