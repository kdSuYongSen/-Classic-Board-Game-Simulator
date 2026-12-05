package com.example.gosim.net;

import com.example.gosim.checkers.ChineseCheckersGame;
import com.example.gosim.checkers.HexBoard;
import com.example.gosim.checkers.InternationalCheckersGame;
import com.example.gosim.chess.ChessGame;
import com.example.gosim.chess.ChessMove;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.core.Game;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Stone;
import com.example.gosim.tictactoe.TicTacToeGame;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 验证「本地走一手 → 编码 → 对方解码落子」之后两边局面完全一致。 */
class GamePayloadTest {

    @Test
    void boardMovesReplayIntoTheSamePosition() {
        Game host = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);
        Game guest = new Game(9, GameMode.GOMOKU, PlayMode.SINGLE);

        int[][] moves = {{4, 4}, {3, 3}, {4, 3}, {3, 4}};
        for (int[] m : moves) {
            assertTrue(host.play(m[0], m[1]).ok());
            assertTrue(GamePayload.apply(GamePayload.encodeBoard(m[0], m[1]), guest, null));
        }

        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                Stone expected = host.board().get(r, c);
                assertEquals(expected, guest.board().get(r, c), "cell " + r + "," + c);
            }
        }
        assertEquals(host.currentPlayer(), guest.currentPlayer());
    }

    @Test
    void passIsRelayedInTerritoryMode() {
        Game host = new Game(9, GameMode.TERRITORY, PlayMode.SINGLE);
        Game guest = new Game(9, GameMode.TERRITORY, PlayMode.SINGLE);

        assertEquals("board|pass", GamePayload.encodePass());
        assertTrue(host.pass().ok());
        assertTrue(GamePayload.apply(GamePayload.encodePass(), guest, null));
        assertEquals(host.currentPlayer(), guest.currentPlayer());
    }

    @Test
    void chessMovesReplayIntoTheSamePosition() {
        ChessGame host = new ChessGame(ChessVariant.XIANGQI, PlayMode.SINGLE);
        ChessGame guest = new ChessGame(ChessVariant.XIANGQI, PlayMode.SINGLE);

        ChessMove[] moves = {
                ChessMove.of(7, 7, 7, 4),   // 炮二平五
                ChessMove.of(0, 1, 2, 2),   // 马8进7
                ChessMove.of(7, 4, 3, 4)    // 炮五进四
        };
        for (ChessMove move : moves) {
            assertTrue(host.play(move).ok());
            assertTrue(GamePayload.apply(GamePayload.encodeChess(move), null, guest));
        }

        for (int r = 0; r < host.board().rows(); r++) {
            for (int c = 0; c < host.board().cols(); c++) {
                assertEquals(host.board().get(r, c), guest.board().get(r, c), "cell " + r + "," + c);
            }
        }
        assertEquals(host.currentPlayer(), guest.currentPlayer());
        assertEquals(host.status(), guest.status());
    }

    @Test
    void ticTacToeMovesReplayIntoTheSamePosition() {
        TicTacToeGame host = new TicTacToeGame();
        TicTacToeGame guest = new TicTacToeGame();

        for (int cell : new int[]{4, 0, 8, 2, 6}) {
            assertTrue(host.play(cell), "本地落子 " + cell);
            assertTrue(GamePayload.applyTicTacToe(GamePayload.encodeTicTacToe(cell), guest),
                    "对方应能重放 " + cell);
        }

        assertEquals(host.stateKey(), guest.stateKey());
        assertEquals(host.currentPlayer(), guest.currentPlayer());
        assertEquals(4, GamePayload.ticTacToeCell(GamePayload.encodeTicTacToe(4)));
    }

    @Test
    void ticTacToeResetIsRecognisedButDoesNotTouchTheBoard() {
        TicTacToeGame game = new TicTacToeGame();
        assertTrue(game.play(4));
        String reset = GamePayload.encodeReset("ttt");

        assertTrue(GamePayload.isTicTacToe(reset));
        assertTrue(GamePayload.isReset(reset));
        assertEquals(-1, GamePayload.ticTacToeCell(reset), "reset 没有格号");
        // 清盘由面板负责（还要重置提示/比分状态），编解码层不该偷偷改棋局
        assertFalse(GamePayload.applyTicTacToe(reset, game));
        assertEquals(TicTacToeGame.Mark.X, game.cell(4));
    }

    @Test
    void chineseCheckersMoveReplaysIntoTheSamePosition() {
        ChineseCheckersGame host = new ChineseCheckersGame();
        ChineseCheckersGame guest = new ChineseCheckersGame();

        HexBoard.Cell from = null;
        HexBoard.Cell to = null;
        for (var entry : host.pieces().entrySet()) {
            if (entry.getValue() != host.current()) {
                continue;
            }
            var reachable = host.reachable(entry.getKey());
            if (!reachable.isEmpty()) {
                from = entry.getKey();
                to = reachable.get(0);
                break;
            }
        }
        assertNotNull(from, "开局应有可走的子");
        assertNotNull(to);

        assertTrue(host.move(from, to));
        assertTrue(GamePayload.applyCheckers(GamePayload.encodeChineseCheckers(from, to), guest, null));
        assertEquals(host.pieces(), guest.pieces());
        assertEquals(host.current(), guest.current());
    }

    @Test
    void internationalCheckersMoveReplaysWithItsCaptures() {
        InternationalCheckersGame host = new InternationalCheckersGame();
        InternationalCheckersGame guest = new InternationalCheckersGame();

        InternationalCheckersGame.Move move = host.legalMoves().get(0);
        assertTrue(host.play(move));
        assertTrue(GamePayload.applyCheckers(GamePayload.encodeInternationalCheckers(move), null, guest));

        for (int r = 0; r < InternationalCheckersGame.SIZE; r++) {
            for (int c = 0; c < InternationalCheckersGame.SIZE; c++) {
                assertEquals(host.at(r, c), guest.at(r, c), "cell " + r + "," + c);
            }
        }
        assertEquals(host.current(), guest.current());
    }

    @Test
    void outOfTurnMoveIsRejectedSoBoardsCannotDiverge() {
        ChineseCheckersGame game = new ChineseCheckersGame();
        // 先让当前方走一步，轮到对方；此时若收到「原来那一方」的走法，本地必须拒绝
        HexBoard.Cell from = null;
        HexBoard.Cell to = null;
        for (var entry : game.pieces().entrySet()) {
            var reachable = game.reachable(entry.getKey());
            if (!reachable.isEmpty()) {
                from = entry.getKey();
                to = reachable.get(0);
                break;
            }
        }
        assertNotNull(from);
        assertNotNull(to);
        assertTrue(game.move(from, to));

        // 现在轮到黑方；红方的走法（哪怕格子合法）不能被接受
        assertFalse(GamePayload.applyCheckers(GamePayload.encodeChineseCheckers(from, to), game, null),
                "非当前方的走法必须被拒绝");
    }

    @Test
    void garbagePayloadIsIgnoredWithoutThrowing() {
        Game game = new Game(9, GameMode.GOMOKU);
        assertFalse(GamePayload.apply("nonsense", game, null));
        assertFalse(GamePayload.apply("board|abc|1", game, null));
        assertFalse(GamePayload.apply("board|99|99", game, null));
        assertFalse(GamePayload.apply(null, game, null));
        assertEquals(Stone.BLACK, game.currentPlayer());
    }
}
