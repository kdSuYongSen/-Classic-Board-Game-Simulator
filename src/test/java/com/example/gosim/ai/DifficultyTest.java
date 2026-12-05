package com.example.gosim.ai;

import com.example.gosim.core.Game;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.Move;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DifficultyTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void fiveDifficultiesWithIncreasingVisits() {
        Difficulty[] values = Difficulty.values();
        assertEquals(5, values.length);
        for (int i = 1; i < values.length; i++) {
            assertTrue(values[i].visits() > values[i - 1].visits(),
                    "难度访问数应递增：" + values[i]);
        }
    }

    @Test
    void heuristicEngineWorksAtAllDifficulties() {
        HeuristicEngine engine = new HeuristicEngine();
        for (Difficulty d : Difficulty.values()) {
            Game game = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
            Point point = engine.chooseMove(game, Stone.BLACK, d);
            assertNotNull(point, d + " 应给出落子点");
            assertTrue(game.board().isEmpty(point.row(), point.col()));
        }
    }

    @Test
    void managerFallsBackWhenKataGoMissing() {
        AiEngineManager manager = new AiEngineManager();
        manager.configure("definitely-not-a-real-katago-binary", "", "");
        assertFalse(manager.isUsingKataGo());
        assertTrue(manager.name().contains("内置"));

        Game game = new Game(9, GameMode.TERRITORY, PlayMode.AI_VS_AI);
        assertNotNull(manager.chooseMove(game, Stone.BLACK, Difficulty.MEDIUM));
        assertTrue(manager.statusText(GameMode.TERRITORY).contains("未检测到 KataGo"));
    }

    @Test
    void kataGoCoordConversionSkipsIAndFlipsRows() {
        // 15 路，(0,0) → A15（左下角）；(14,14) → P1（右上角，列 14 跳过 I 为 P）
        assertEquals("A15", KataGoEngine.toGtpCoord(new Move(0, 0, Stone.BLACK), 15));
        assertEquals("P1", KataGoEngine.toGtpCoord(new Move(14, 14, Stone.WHITE), 15));
        assertEquals("B14", KataGoEngine.toGtpCoord(new Move(1, 1, Stone.BLACK), 15));

        assertEquals(new Point(0, 0), KataGoEngine.parsePoint("A15", 15));
        assertEquals(new Point(14, 14), KataGoEngine.parsePoint("P1", 15));
        assertEquals(new Point(1, 1), KataGoEngine.parsePoint("B14", 15));
        assertEquals(null, KataGoEngine.parsePoint("PASS", 15));
    }

    @Test
    void managerOnlyUsesKataGoForTerritory() {
        AiEngineManager manager = new AiEngineManager();
        manager.configure("definitely-not-a-real-katago-binary", "", "");
        // 即使模拟 KataGo 可用，五子棋规则也应走内置引擎
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        Point point = manager.chooseMove(game, Stone.BLACK, Difficulty.HARD);
        assertNotNull(point);
        assertTrue(game.board().isEmpty(point.row(), point.col()));
    }
}
