package com.example.gosim.record;

import com.example.gosim.model.GameMode;
import com.example.gosim.model.Move;
import com.example.gosim.model.Stone;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameRecorderTest {

    /** 断言中文文案，固定简中避免受用户语言偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void saveAndLoadRoundTrip(@TempDir Path dir) throws Exception {
        GameRecorder recorder = new GameRecorder(GameMode.TERRITORY, 13);
        recorder.record(new Move(3, 4, Stone.BLACK), 0);
        recorder.record(new Move(5, 6, Stone.WHITE), 2);

        Path file = dir.resolve("game.gosim");
        recorder.save(file);
        GameRecorder loaded = GameRecorder.load(file);

        assertEquals(GameMode.TERRITORY, loaded.mode());
        assertEquals(13, loaded.boardSize());
        assertEquals(2, loaded.size());
        assertEquals(2, loaded.entries().get(1).captured());
        assertTrue(loaded.toText().contains("提 2 子"));
    }

    @Test
    void undoLastRemovesEntry() {
        GameRecorder recorder = new GameRecorder(GameMode.GOMOKU, 15);
        recorder.record(new Move(0, 0, Stone.BLACK), 0);
        recorder.undoLast();
        assertEquals(0, recorder.size());
    }
}
