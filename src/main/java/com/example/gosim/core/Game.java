package com.example.gosim.core;

import com.example.gosim.i18n.I18n;

import com.example.gosim.model.Board;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Move;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import com.example.gosim.rules.CaptureRule;
import com.example.gosim.rules.GomokuRule;
import com.example.gosim.rules.TerritoryScorer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** 对局管理器：统筹落子、提子、胜负判定、悔棋与停一手。 */
public final class Game {

    public enum Status {
        ONGOING, BLACK_WIN, WHITE_WIN, DRAW;

        /** 文案来自 gameStatus.*，不在此处保存任何语言串。 */
        public String label() {
            return I18n.t("gameStatus." + name());
        }
    }

    /** 吃子模式的获胜提子数。 */
    public static final int CAPTURE_TARGET = 10;

    private record Snapshot(Board board, Stone currentPlayer, Status status,
                            int blackCaptures, int whiteCaptures,
                            int consecutivePasses, List<Move> moves, List<Integer> stepCaptures,
                            Point lastMove) {
    }

    /** 一次删子的现场，用于单独的"撤销删子"，避免误删影响整局。 */
    private record DeleteRecord(Point point, Stone stone, int moveIndex,
                                Move move, int captured, Status statusBefore, Point lastMoveBefore) {
    }

    public record PlayResult(boolean ok, String message, int captured) {
        public static PlayResult success(String message, int captured) {
            return new PlayResult(true, message, captured);
        }

        public static PlayResult fail(String message) {
            return new PlayResult(false, message, 0);
        }
    }

    private Board board;
    private GameMode mode;
    private PlayMode playMode;
    private Stone currentPlayer;
    private Status status;
    private int blackCaptures;
    private int whiteCaptures;
    private int consecutivePasses;
    private Point lastMove;
    private final List<Move> moves = new ArrayList<>();
    private final List<Integer> stepCaptures = new ArrayList<>();
    private final Deque<Snapshot> history = new ArrayDeque<>();
    private final Deque<DeleteRecord> deleteHistory = new ArrayDeque<>();

    public Game(int size, GameMode mode) {
        this(size, mode, PlayMode.DOUBLE);
    }

    public Game(int size, GameMode mode, PlayMode playMode) {
        this.mode = mode;
        this.playMode = playMode;
        this.board = new Board(size);
        reset();
    }

    public void reset() {
        board.clear();
        currentPlayer = Stone.BLACK;
        status = Status.ONGOING;
        blackCaptures = 0;
        whiteCaptures = 0;
        consecutivePasses = 0;
        lastMove = null;
        moves.clear();
        stepCaptures.clear();
        history.clear();
        deleteHistory.clear();
    }

    public void setMode(GameMode mode) {
        this.mode = mode;
        reset();
    }

    public void setPlayMode(PlayMode playMode) {
        this.playMode = playMode;
    }

    /** 单人模式下右键删除棋子；同步移除棋谱中对应的一步，并保存现场供单独撤销。 */
    public PlayResult removeStone(int row, int col) {
        if (playMode != PlayMode.SINGLE) {
            return PlayResult.fail(I18n.t("core.err.removeNotSingle"));
        }
        if (!board.inBounds(row, col)) {
            return PlayResult.fail(I18n.t("core.err.outOfBounds"));
        }
        Stone stone = board.get(row, col);
        if (stone == Stone.EMPTY) {
            return PlayResult.fail(I18n.t("core.err.noStone"));
        }
        pushSnapshot();

        int moveIndex = -1;
        Move removedMove = null;
        int removedCapture = 0;
        for (int i = moves.size() - 1; i >= 0; i--) {
            Move move = moves.get(i);
            if (move.row() == row && move.col() == col && move.stone() == stone) {
                moveIndex = i;
                removedMove = move;
                removedCapture = stepCaptures.get(i);
                moves.remove(i);
                stepCaptures.remove(i);
                break;
            }
        }
        deleteHistory.addLast(new DeleteRecord(new Point(row, col), stone, moveIndex,
                removedMove, removedCapture, status, lastMove));

        board.remove(row, col);
        recountCaptures();
        if (lastMove != null && lastMove.row() == row && lastMove.col() == col) {
            lastMove = null;
        }
        status = Status.ONGOING;
        return PlayResult.success(I18n.t("core.deleted", stone.displayName(),
                new Move(row, col, stone).notation()), 0);
    }

    /** 单独撤销最近一次误删，不影响其他落子。 */
    public PlayResult undoDelete() {
        DeleteRecord record = deleteHistory.pollLast();
        if (record == null) {
            return PlayResult.fail(I18n.t("core.nothingToUndelete"));
        }
        board.remove(record.point().row(), record.point().col()); // 确保可放置
        board.place(record.point().row(), record.point().col(), record.stone());
        if (record.move() != null) {
            int index = Math.min(record.moveIndex(), moves.size());
            moves.add(index, record.move());
            stepCaptures.add(index, record.captured());
        }
        recountCaptures();
        lastMove = record.lastMoveBefore();
        status = record.statusBefore();
        return PlayResult.success(I18n.t("core.undeleted", record.stone().displayName()), 0);
    }

    public boolean canUndoDelete() {
        return !deleteHistory.isEmpty();
    }

    private void recountCaptures() {
        blackCaptures = 0;
        whiteCaptures = 0;
        for (int i = 0; i < moves.size(); i++) {
            if (moves.get(i).stone() == Stone.BLACK) {
                blackCaptures += stepCaptures.get(i);
            } else {
                whiteCaptures += stepCaptures.get(i);
            }
        }
    }

    /** 当前行棋方是否由 AI 控制。 */
    public boolean isAiTurn() {
        if (status != Status.ONGOING) {
            return false;
        }
        return switch (playMode) {
            case HUMAN_VS_AI -> currentPlayer == Stone.WHITE;
            case AI_VS_AI, SPECTATE -> true;
            default -> false;
        };
    }

    /** 当前行棋方是否允许人类落子。 */
    public boolean allowsHumanMove() {
        return status == Status.ONGOING && !isAiTurn();
    }

    public PlayResult play(int row, int col) {
        if (status != Status.ONGOING) {
            return PlayResult.fail(I18n.t("core.err.gameOverNew"));
        }
        if (!board.isEmpty(row, col)) {
            return PlayResult.fail(I18n.t("core.err.occupied"));
        }

        Stone player = currentPlayer;
        pushSnapshot();
        deleteHistory.clear(); // 新落子后不再允许单独撤销之前的删子

        if (mode == GameMode.GOMOKU) {
            board.place(row, col, player);
            moves.add(new Move(row, col, player));
            stepCaptures.add(0);
            lastMove = new Point(row, col);
            if (GomokuRule.isWin(board, row, col, player)) {
                status = player == Stone.BLACK ? Status.BLACK_WIN : Status.WHITE_WIN;
            } else if (board.isFull()) {
                status = Status.DRAW;
            } else {
                currentPlayer = player.opposite();
            }
            return PlayResult.success(I18n.t("core.placed",
                    player.displayName(), new Move(row, col, player).notation()), 0);
        }

        int captured = CaptureRule.placeAndCapture(board, row, col, player);
        if (captured < 0) {
            history.pop();
            return PlayResult.fail(I18n.t("core.err.suicide"));
        }
        if (player == Stone.BLACK) {
            blackCaptures += captured;
        } else {
            whiteCaptures += captured;
        }
        moves.add(new Move(row, col, player));
        stepCaptures.add(captured);
        lastMove = new Point(row, col);
        consecutivePasses = 0;

        String message = captured > 0
                ? I18n.t("core.placedCapture", player.displayName(),
                        new Move(row, col, player).notation(), captured)
                : I18n.t("core.placed", player.displayName(), new Move(row, col, player).notation());

        if (mode == GameMode.CAPTURE) {
            if (blackCaptures >= CAPTURE_TARGET) {
                status = Status.BLACK_WIN;
            } else if (whiteCaptures >= CAPTURE_TARGET) {
                status = Status.WHITE_WIN;
            } else if (board.isFull()) {
                status = compareCaptures();
            } else {
                currentPlayer = player.opposite();
            }
        } else {
            currentPlayer = player.opposite();
        }
        return PlayResult.success(message, captured);
    }

    /** 目数模式停一手；双方连续停两手则终局数子。 */
    public PlayResult pass() {
        if (mode != GameMode.TERRITORY) {
            return PlayResult.fail(I18n.t("core.err.passOnlyTerritory"));
        }
        if (status != Status.ONGOING) {
            return PlayResult.fail(I18n.t("core.err.gameOver"));
        }
        pushSnapshot();
        consecutivePasses++;
        if (consecutivePasses >= 2) {
            finishScoring();
            return PlayResult.success(I18n.t("core.bothPassed", currentScore().winnerDescription()), 0);
        }
        Stone passer = currentPlayer;
        currentPlayer = currentPlayer.opposite();
        return PlayResult.success(I18n.t("core.pass", passer.displayName()), 0);
    }

    /** 手动触发终局数子（目数模式）。 */
    public PlayResult finishScoring() {
        if (mode != GameMode.TERRITORY) {
            return PlayResult.fail(I18n.t("core.err.scoreOnlyTerritory"));
        }
        pushSnapshot();
        TerritoryScorer.Score score = currentScore();
        int margin = score.margin();
        status = margin > 0 ? Status.BLACK_WIN : margin < 0 ? Status.WHITE_WIN : Status.DRAW;
        return PlayResult.success(I18n.t("core.finalScore", score.winnerDescription()), 0);
    }

    public boolean undo() {
        Snapshot snapshot = history.pollLast();
        if (snapshot == null) {
            return false;
        }
        board.copyFrom(snapshot.board());
        currentPlayer = snapshot.currentPlayer();
        status = snapshot.status();
        blackCaptures = snapshot.blackCaptures();
        whiteCaptures = snapshot.whiteCaptures();
        consecutivePasses = snapshot.consecutivePasses();
        lastMove = snapshot.lastMove();
        moves.clear();
        moves.addAll(snapshot.moves());
        stepCaptures.clear();
        stepCaptures.addAll(snapshot.stepCaptures());
        deleteHistory.clear();
        return true;
    }

    public TerritoryScorer.Score currentScore() {
        return TerritoryScorer.score(board, blackCaptures, whiteCaptures);
    }

    private Status compareCaptures() {
        if (blackCaptures == whiteCaptures) {
            return Status.DRAW;
        }
        return blackCaptures > whiteCaptures ? Status.BLACK_WIN : Status.WHITE_WIN;
    }

    private void pushSnapshot() {
        history.addLast(new Snapshot(board.copy(), currentPlayer, status,
                blackCaptures, whiteCaptures, consecutivePasses,
                List.copyOf(moves), List.copyOf(stepCaptures), lastMove));
    }

    public Board board() {
        return board;
    }

    public GameMode mode() {
        return mode;
    }

    public PlayMode playMode() {
        return playMode;
    }

    public Stone currentPlayer() {
        return currentPlayer;
    }

    public Status status() {
        return status;
    }

    public int blackCaptures() {
        return blackCaptures;
    }

    public int whiteCaptures() {
        return whiteCaptures;
    }

    public int consecutivePasses() {
        return consecutivePasses;
    }

    public Point lastMove() {
        return lastMove;
    }

    public List<Move> moves() {
        return List.copyOf(moves);
    }

    /** 每一步对应的提子数，与 moves() 一一对应。 */
    public List<Integer> stepCaptures() {
        return List.copyOf(stepCaptures);
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }
}
