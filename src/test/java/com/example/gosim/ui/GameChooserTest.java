package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameCatalog;
import com.example.gosim.model.GameMode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameChooserTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void catalogContainsAllRequestedGames() {
        List<String> labels = Arrays.stream(GameCatalog.values())
                .map(GameCatalog::label).toList();
        for (String name : new String[]{"扑克牌", "跳棋", "日本将棋", "国际跳棋",
                "黑白棋", "井字棋", "麻将", "围棋", "国际象棋", "中国象棋", "飞行棋"}) {
            assertTrue(labels.contains(name), "目录应包含：" + name);
        }
        assertTrue(labels.stream().anyMatch(l -> l.startsWith("军棋")), "目录应包含军棋玩法");
        {
        }
    }

    @Test
    void implementedGamesMapToModes() {
        for (GameCatalog g : GameCatalog.values()) {
            if (!g.implemented()) {
                assertNull(g.mode(), g.label() + " 未实现不应有关联规则");
            } else if (!g.isDedicatedChess() && !g.isPoker() && !g.isJunqi() && !g.isCheckers()
                    && !g.isFlight() && !g.isSolitaire() && !g.isPokerCategory()
                    && !g.isWeiqiCategory() && !g.isJunqiCategory()
                    && !g.isCheckersCategory() && !g.isChessCategory() && !g.isTicTacToe()
                    && !g.isMahjong()) {
                assertNotNull(g.mode(), g.label() + " 已实现应关联规则或专用引擎");
            }
        }
        // 扑克玩法有专用引擎，不关联 GameMode
        assertEquals(com.example.gosim.poker.PokerVariant.BLACKJACK, GameCatalog.BLACKJACK.pokerVariant());
        assertEquals(com.example.gosim.poker.PokerVariant.TEXAS_HOLDEM, GameCatalog.TEXAS_HOLDEM.pokerVariant());
        assertEquals(com.example.gosim.junqi.JunqiVariant.FANQI, GameCatalog.JUNQI_FANQI.junqiVariant());
        assertEquals(com.example.gosim.junqi.JunqiVariant.OPEN, GameCatalog.JUNQI_OPEN.junqiVariant());
        assertEquals(com.example.gosim.checkers.CheckersVariant.CHINESE, GameCatalog.CHECKERS.checkersVariant());
        assertEquals(com.example.gosim.checkers.CheckersVariant.INTERNATIONAL, GameCatalog.INTERNATIONAL_CHECKERS.checkersVariant());
        assertTrue(GameCatalog.AEROPLANE_CHESS.isFlight());
        // 「扑克牌」是分类入口：不直接开局，而是弹二级菜单
        assertTrue(GameCatalog.POKER.isPokerCategory());
        assertTrue(GameCatalog.WEIQI.isWeiqiCategory());
        assertTrue(GameCatalog.JUNQI.isJunqiCategory());
        assertTrue(GameCatalog.CHECKERS_HUB.isCheckersCategory());
        assertTrue(GameCatalog.CHESS_HUB.isChessCategory());
        assertTrue(GameCatalog.TIC_TAC_TOE.isTicTacToe());
        assertTrue(GameCatalog.TIC_TAC_TOE.implemented());
        assertNull(GameCatalog.TIC_TAC_TOE.mode(), "井字棋有专用引擎，不关联 GameMode");
        assertTrue(GameCatalog.MAHJONG.isMahjong());
        assertTrue(GameCatalog.MAHJONG.implemented());
        assertNull(GameCatalog.MAHJONG.mode(), "麻将有专用引擎，不关联 GameMode");
        assertFalse(GameCatalog.JUNQI.isJunqi());
        assertTrue(GameCatalog.GO.isGoFamily());
        assertTrue(GameCatalog.GOMOKU.isGoFamily());
        assertTrue(GameCatalog.CAPTURE.isGoFamily());
        assertFalse(GameCatalog.WEIQI.isGoFamily());
        assertTrue(GameCatalog.POKER.implemented());
        assertTrue(GameCatalog.SOLITAIRE.isSolitaire());
        assertFalse(GameCatalog.SOLITAIRE.isPoker());
        assertEquals(GameMode.TERRITORY, GameCatalog.GO.mode());
        // 国际象棋/中国象棋复用围棋的目数规则
        assertEquals(GameMode.TERRITORY, GameCatalog.CHESS.mode());
        assertEquals(GameMode.TERRITORY, GameCatalog.XIANGQI.mode());
        assertEquals("可开始", GameCatalog.CHESS.statusText());
        assertEquals("可开始", GameCatalog.XIANGQI.statusText());
        assertEquals("可开始", GameCatalog.MAHJONG.statusText());
        assertEquals("可开始", GameCatalog.GO.statusText());
    }

    @Test
    void pokerSubMenuListsEveryCardGame() {
        List<String> names = PokerChooserDialog.pokerGames().stream()
                .map(GameCatalog::label).toList();
        assertTrue(names.size() >= 5, "二级菜单至少应有 5 个玩法，实际 " + names);
        for (String name : new String[]{"21点", "炸金花", "斗地主", "德州扑克", "接龙"}) {
            assertTrue(names.contains(name), "扑克二级菜单应包含：" + name);
        }
        for (GameCatalog game : PokerChooserDialog.pokerGames()) {
            assertTrue(game.implemented(), game.label() + " 在二级菜单里就必须可开局");
            assertTrue(game.isPoker() || game.isSolitaire(), game.label() + " 不属于扑克家族");
        }
    }

    @Test
    void mainChooserOnlyShowsCategoriesInsteadOfSubVariants() {
        List<String> names = GameChooserDialog.mainMenuGames().stream()
                .map(GameCatalog::label).toList();
        // 两个分类入口要在，但各自的玩法不能在主窗口重复占位
        assertTrue(names.contains("扑克牌"), "主窗口应保留扑克牌分类入口");
        assertTrue(names.contains("围棋"), "主窗口应保留围棋分类入口");
        assertTrue(names.contains("军棋"), "主窗口应保留军棋分类入口");
        assertTrue(names.contains("跳棋"), "主窗口应保留跳棋分类入口");
        assertTrue(names.contains("象棋"), "主窗口应保留象棋分类入口");
        for (String name : new String[]{"21点", "炸金花", "斗地主", "德州扑克", "接龙",
                "围棋·目数", "五子棋", "吃子", "军棋·翻棋", "军棋·明棋", "军棋·布阵",
                "中国跳棋", "国际跳棋", "国际象棋", "中国象棋"}) {
            assertFalse(names.contains(name), "主窗口不应直接列出子玩法：" + name);
        }
    }

    @Test
    void goSubMenuListsEveryBoardRuleset() {
        List<String> names = GoChooserDialog.goGames().stream()
                .map(GameCatalog::label).toList();
        assertTrue(names.size() >= 3, "围棋二级菜单至少应有 3 个玩法，实际 " + names);
        for (String name : new String[]{"围棋·目数", "五子棋", "吃子"}) {
            assertTrue(names.contains(name), "围棋二级菜单应包含：" + name);
        }
        for (GameCatalog game : GoChooserDialog.goGames()) {
            assertTrue(game.implemented(), game.label() + " 在二级菜单里就必须可开局");
            assertNotNull(game.mode(), game.label() + " 是棋盘规则，应关联 GameMode");
        }
    }

    @Test
    void junqiSubMenuListsEveryVariant() {
        List<String> names = JunqiChooserDialog.junqiGames().stream()
                .map(GameCatalog::label).toList();
        assertTrue(names.size() >= 3, "军棋二级菜单至少应有 3 个玩法，实际 " + names);
        for (String name : new String[]{"军棋·翻棋", "军棋·明棋", "军棋·布阵"}) {
            assertTrue(names.contains(name), "军棋二级菜单应包含：" + name);
        }
        for (GameCatalog game : JunqiChooserDialog.junqiGames()) {
            assertTrue(game.implemented(), game.label() + " 在二级菜单里就必须可开局");
            assertTrue(game.isJunqi(), game.label() + " 不属于军棋家族");
        }
    }

    @Test
    void checkersSubMenuListsBothVariants() {
        List<String> names = CheckersChooserDialog.checkersGames().stream()
                .map(GameCatalog::label).toList();
        assertTrue(names.contains("中国跳棋") && names.contains("国际跳棋"), "跳棋二级菜单：" + names);
        for (GameCatalog game : CheckersChooserDialog.checkersGames()) {
            assertTrue(game.isCheckers(), game.label() + " 不属于跳棋家族");
            assertNotNull(game.checkersVariant());
        }
    }

    @Test
    void chessSubMenuListsBothVariants() {
        List<String> names = ChessChooserDialog.chessGames().stream()
                .map(GameCatalog::label).toList();
        assertTrue(names.contains("国际象棋") && names.contains("中国象棋"), "象棋二级菜单：" + names);
        for (GameCatalog game : ChessChooserDialog.chessGames()) {
            assertTrue(game.isDedicatedChess(), game.label() + " 不属于象棋家族");
            assertNotNull(game.chessVariant());
        }
    }

    @Test
    void mainMenuBackgroundIsLoadable() throws Exception {
        try (InputStream in = GameChooserDialog.class.getResourceAsStream("/Main_menu.png")) {
            assertNotNull(in, "主菜单背景应打包进 classpath");
            BufferedImage image = ImageIO.read(in);
            assertNotNull(image);
            assertTrue(image.getWidth() > 1000 && image.getHeight() > 600);
        }
    }
}
