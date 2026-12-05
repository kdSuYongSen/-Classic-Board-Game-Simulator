package com.example.gosim.net;

import com.example.gosim.checkers.CheckersVariant;
import com.example.gosim.poker.PokerVariant;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.model.GameCatalog;
import com.example.gosim.model.GameMode;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomCodeTest {

    @Test
    void generatesSixReadableCharacters() {
        for (int i = 0; i < 200; i++) {
            String code = RoomCode.generate(new Random(i));
            assertEquals(6, code.length());
            assertTrue(code.chars().allMatch(c -> "23456789ABCDEFGHJKMNPQRSTUVWXYZ".indexOf(c) >= 0),
                    "unexpected char in " + code);
            assertFalse(code.contains("0"));
            assertFalse(code.contains("O"));
            assertFalse(code.contains("I"));
        }
    }

    @Test
    void generatesVariedCodes() {
        Set<String> seen = new HashSet<>();
        Random random = new Random(42);
        for (int i = 0; i < 50; i++) {
            seen.add(RoomCode.generate(random));
        }
        assertTrue(seen.size() > 40, "codes should not collide often: " + seen.size());
    }

    @Test
    void normalizesUserInput() {
        assertEquals("ABC123", RoomCode.normalize(" abc-123 "));
        assertEquals("", RoomCode.normalize(null));
    }

    @Test
    void distinguishesCodesFromAddresses() {
        assertTrue(RoomCode.looksLikeCode("ABC123"));
        assertTrue(RoomCode.looksLikeCode("ab12"));
        assertFalse(RoomCode.looksLikeCode("192.168.1.5"));
        assertFalse(RoomCode.looksLikeCode("192.168.1.5:47655"));
        assertFalse(RoomCode.looksLikeCode("ab"));
    }

    @Test
    void gameKeysRoundTrip() {
        assertEquals(GameMode.GOMOKU, GameKeys.boardMode(GameKeys.board(GameMode.GOMOKU, 13)));
        assertEquals(13, GameKeys.boardSize(GameKeys.board(GameMode.GOMOKU, 13)));
        assertEquals(ChessVariant.XIANGQI, GameKeys.chessVariant(GameKeys.chess(ChessVariant.XIANGQI)));
        assertTrue(GameKeys.isBoard("board|GO|19"));
        assertTrue(GameKeys.isChess("chess|XIANGQI"));

        // 新接入的两种玩法
        assertTrue(GameKeys.isTicTacToe(GameKeys.ticTacToe()));
        assertFalse(GameKeys.isCheckers(GameKeys.ticTacToe()));
        assertEquals(CheckersVariant.INTERNATIONAL,
                GameKeys.checkersVariant(GameKeys.checkers(CheckersVariant.INTERNATIONAL)));
        assertTrue(GameKeys.isCheckers(GameKeys.checkers(CheckersVariant.CHINESE)));
        assertFalse(GameKeys.isTicTacToe(GameKeys.checkers(CheckersVariant.CHINESE)));

        // 本轮新增：接龙与双人 21 点
        assertTrue(GameKeys.isSolitaire(GameKeys.solitaire()));
        assertFalse(GameKeys.isPoker(GameKeys.solitaire()));
        assertTrue(GameKeys.isPoker(GameKeys.poker(PokerVariant.BLACKJACK)));
        assertEquals(PokerVariant.BLACKJACK,
                GameKeys.pokerVariant(GameKeys.poker(PokerVariant.BLACKJACK)));
    }

    @Test
    void onlineReadyGamesCoverEveryAuthorityFamily() {
        // 纯走子同步：棋盘、象棋、跳棋
        assertTrue(GameKeys.supports(GameCatalog.GO));
        assertTrue(GameKeys.supports(GameCatalog.GOMOKU));
        assertTrue(GameKeys.supports(GameCatalog.CAPTURE));
        assertTrue(GameKeys.supports(GameCatalog.CHESS));
        assertTrue(GameKeys.supports(GameCatalog.XIANGQI));
        assertTrue(GameKeys.supports(GameCatalog.CHECKERS));
        assertTrue(GameKeys.supports(GameCatalog.INTERNATIONAL_CHECKERS));
        // 服务端权威：发牌、掷骰、暗棋都由房主裁决
        assertTrue(GameKeys.supports(GameCatalog.JUNQI_FANQI));
        assertTrue(GameKeys.supports(GameCatalog.JUNQI_OPEN));
        assertTrue(GameKeys.supports(GameCatalog.JUNQI_SETUP));
        assertTrue(GameKeys.supports(GameCatalog.ZHAJINHUA));
        assertTrue(GameKeys.supports(GameCatalog.DOUDIZHU));
        assertTrue(GameKeys.supports(GameCatalog.TEXAS_HOLDEM));
        assertTrue(GameKeys.supports(GameCatalog.AEROPLANE_CHESS));
        assertTrue(GameKeys.supports(GameCatalog.TIC_TAC_TOE));
        // 服务端权威新增的两款：双人 21 点、双方共用一副牌的接龙
        assertTrue(GameKeys.supports(GameCatalog.BLACKJACK),
                "21 点联机是双人对决：双方各拿一手牌比大小");
        assertTrue(GameKeys.supports(GameCatalog.SOLITAIRE),
                "接龙联机是双方共用一副牌轮流走棋");

        // 麻将联机是「两个真人 + 两个 AI」，房间仍是两座
        assertTrue(GameKeys.supports(GameCatalog.MAHJONG));

        // 分类入口本身不开局，也不该出现在建房列表
        assertFalse(GameKeys.supports(GameCatalog.POKER));
        assertFalse(GameKeys.supports(GameCatalog.WEIQI));
        assertFalse(GameKeys.supports(GameCatalog.JUNQI));
        assertFalse(GameKeys.supports(GameCatalog.CHECKERS_HUB));
        assertFalse(GameKeys.supports(GameCatalog.CHESS_HUB));
    }
}
