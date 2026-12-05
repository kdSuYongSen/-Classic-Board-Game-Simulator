package com.example.gosim.chess;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ChessRecorderTest {

    /** 棋谱头部含语言相关文案，固定简中避免受用户偏好影响。 */
    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @TempDir
    Path tmp;

    @Test
    void recordsNotationsAndReplays() throws Exception {
        ChessGame game = new ChessGame(ChessVariant.INTERNATIONAL);
        ChessRecorder rec = new ChessRecorder();
        rec.clear(ChessVariant.INTERNATIONAL);
        for (ChessMove m : new ChessMove[]{
                ChessMove.of(6, 4, 4, 4),
                ChessMove.of(1, 4, 3, 4),
                ChessMove.of(6, 6, 4, 6)}) {
            ChessGame.PlayResult r = game.play(m);
            assertTrue(r.ok());
            rec.record(game.history().get(game.history().size() - 1));
        }
        assertEquals(3, rec.size());
        assertTrue(rec.toText().contains("e4"));
        assertTrue(rec.toText().contains("变体") || rec.toText().contains("variant"));

        Path file = tmp.resolve("game.chessrec");
        rec.save(file);
        ChessGame loaded = ChessRecorder.load(file);
        assertEquals(3, loaded.moveCount());
        assertNotNull(loaded.board().get(4, 4), "e4 应有白兵");
        assertEquals(PieceColor.RED, loaded.board().get(4, 4).color());
    }

    @Test
    void undoLastRemovesEntry() {
        ChessGame game = new ChessGame(ChessVariant.XIANGQI);
        ChessRecorder rec = new ChessRecorder();
        rec.clear(ChessVariant.XIANGQI);
        game.play(ChessMove.of(7, 1, 7, 4));
        rec.record(game.history().get(0));
        assertEquals(1, rec.size());
        rec.undoLast();
        assertEquals(0, rec.size());
    }
}
