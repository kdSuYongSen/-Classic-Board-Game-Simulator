package com.example.gosim.analysis;

import com.example.gosim.core.Game;
import com.example.gosim.model.GameMode;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class WinRateAnalyzerTest {

    /** 断言中文文案，固定简中避免受用户语言偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void initialPositionIsBalanced() {
        Game game = new Game(15, GameMode.GOMOKU);
        WinRateAnalyzer.AnalysisResult result = WinRateAnalyzer.analyze(game);
        assertTrue(result.blackRate() >= 0 && result.blackRate() <= 100);
        assertTrue(Math.abs(result.blackRate() + result.whiteRate() - 100.0) < 0.2);
        assertTrue(result.suggestion().contains("建议落子") || result.suggestion().contains("可考虑"));
    }

    @Test
    void fourInARowFavorsBlack() {
        Game game = new Game(15, GameMode.GOMOKU);
        // 黑棋在第 7 行连成 4 子，白棋分散放置避免形成棋形
        for (int c = 0; c < 4; c++) {
            game.play(7, c);
            game.play(12, c * 3);
        }
        WinRateAnalyzer.AnalysisResult result = WinRateAnalyzer.analyze(game);
        assertTrue(result.blackRate() > 90, "活四应显著抬高黑棋胜率，实际 " + result.blackRate());
    }
}
