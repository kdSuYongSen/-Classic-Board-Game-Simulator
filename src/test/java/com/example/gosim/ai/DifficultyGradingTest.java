package com.example.gosim.ai;

import com.example.gosim.core.Game;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 内置 AI 五档难度行为测试。 */
class DifficultyGradingTest {

    /** 断言中文文案，固定简中避免受用户语言偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void everyDifficultyProducesLegalMove() {
        for (Difficulty d : Difficulty.values()) {
            Game game = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
            game.play(4, 4);
            Point point = new HeuristicEngine().chooseMove(game, Stone.WHITE, d);
            assertNotNull(point, d + " 应给出落子");
            assertTrue(game.board().isEmpty(point.row(), point.col()));
        }
    }

    @Test
    void highDifficultyAlwaysTakesImmediateWin() {
        // 黑棋已连四，EXPERT/HARD 必须直接连五
        for (Difficulty d : new Difficulty[]{Difficulty.HARD, Difficulty.EXPERT}) {
            Game game = new Game(15, GameMode.GOMOKU, PlayMode.AI_VS_AI);
            for (int c = 0; c < 4; c++) {
                game.play(7, c);
                game.play(12, c);
            }
            assertEquals(Stone.BLACK, game.currentPlayer());
            Point point = new HeuristicEngine().chooseMove(game, Stone.BLACK, d);
            assertEquals(new Point(7, 4), point, d + " 应直接连五");
        }
    }

    @Test
    void expertBlocksOpponentFour() {
        Game game = new Game(15, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        game.play(12, 0);
        game.play(7, 0);
        game.play(11, 2);
        game.play(7, 1);
        game.play(13, 4);
        game.play(7, 2);
        game.play(11, 6);
        game.play(7, 3);
        Point point = new HeuristicEngine().chooseMove(game, Stone.BLACK, Difficulty.EXPERT);
        assertEquals(new Point(7, 4), point);
    }

    @Test
    void difficultyReasonContainsLabel() {
        Game game = new Game(9, GameMode.GOMOKU, PlayMode.AI_VS_AI);
        AiPlayer.Decision decision = AiPlayer.decide(game, Stone.BLACK, Difficulty.EXPERT);
        assertNotNull(decision);
        assertTrue(decision.reason().contains("大师"));
    }

    @Test
    void locatorFindsBundledKatagoWhenPresent() {
        KataGoLocator.Installation found = KataGoLocator.locate();
        // 本机已安装时应当探测到；未安装时返回空配置，优雅降级
        if (found.configured()) {
            assertTrue(found.executable().contains("katago"));
            assertTrue(found.model() != null);
        }
    }
}
