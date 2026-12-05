package com.example.gosim.chess;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 棋类对局管理器：统一封装国际象棋与中国象棋的行棋、吃子、将军/将死、悔棋与模式。
 * 复用现有 PlayMode（人机/双人/机机/观战）与 Difficulty，由 UI 驱动 AI。
 */
public final class ChessGame {

    public enum Status {
        ONGOING, RED_WIN, BLACK_WIN, DRAW;

        /** 文案取自 chess.status.* 资源键。 */
        public String label() { return t("chess.status." + name()); }
    }

    public record MoveRecord(ChessMove move, Piece mover, Piece captured,
                             PieceColor actor, String notation, boolean check, String remark) {
    }

    public record PlayResult(boolean ok, String message, Piece captured, boolean check) {
        public static PlayResult success(String message, Piece captured, boolean check) {
            return new PlayResult(true, message, captured, check);
        }
        public static PlayResult fail(String message) {
            return new PlayResult(false, message, null, false);
        }
    }

    private record Snapshot(PieceBoard board, PieceColor current, Status status,
                            Castling castling, List<MoveRecord> history) {
    }

    private final ChessVariant variant;
    private final PlayMode playMode;
    private PieceBoard board;
    private PieceColor current;
    private Status status;
    private Castling castling;
    private final List<MoveRecord> history = new ArrayList<>();
    private final Deque<Snapshot> snapshots = new ArrayDeque<>();

    public ChessGame(ChessVariant variant) {
        this(variant, PlayMode.DOUBLE);
    }

    public ChessGame(ChessVariant variant, PlayMode playMode) {
        this.variant = variant;
        this.playMode = playMode;
        reset();
    }

    /** 从指定局面构造对局（用于棋谱回放与测试）。 */
    public ChessGame(ChessVariant variant, PlayMode playMode, PieceBoard initialBoard,
                     PieceColor initialPlayer, Castling initialCastling) {
        this.variant = variant;
        this.playMode = playMode;
        this.board = initialBoard.copy();
        this.castling = initialCastling;
        this.current = initialPlayer;
        this.status = Status.ONGOING;
    }

    public void reset() {
        board = variant.initialBoard();
        castling = variant.initialCastling();
        current = PieceColor.RED; // 红先
        status = Status.ONGOING;
        history.clear();
        snapshots.clear();
    }

    public ChessVariant variant() { return variant; }
    public PlayMode playMode() { return playMode; }
    public PieceBoard board() { return board; }
    public PieceColor currentPlayer() { return current; }
    public Status status() { return status; }
    public Castling castling() { return castling; }
    public List<MoveRecord> history() { return List.copyOf(history); }
    public int moveCount() { return history.size(); }

    /** 生成当前行棋方的所有合法着法。 */
    public List<ChessMove> legalMoves() {
        if (status != Status.ONGOING) return List.of();
        return variant == ChessVariant.INTERNATIONAL
                ? ChessRules.legalMoves(board, current, castling)
                : XiangqiRules.legalMoves(board, current);
    }

    /** 判断某着法是否合法。 */
    public boolean isLegal(ChessMove move) {
        return legalMoves().contains(move);
    }

    /** 执行着法。 */
    public PlayResult play(ChessMove move) {
        if (status != Status.ONGOING) return PlayResult.fail(t("chess.game.over"));
        if (move == null || !isLegal(move)) return PlayResult.fail(t("chess.game.illegalMove"));

        snapshots.push(new Snapshot(board.copy(), current, status, castling, new ArrayList<>(history)));

        Piece mover = board.get(move.from().row(), move.from().col());
        Piece captured;
        boolean enPassant = false;
        PieceBoard nextBoard;
        Castling nextCastling = castling;
        if (variant == ChessVariant.INTERNATIONAL) {
            ChessRules.Applied applied = ChessRules.apply(board, move, castling);
            nextBoard = applied.board();
            captured = applied.captured();
            nextCastling = applied.castling();
            enPassant = applied.enPassant();
        } else {
            XiangqiRules.Applied applied = XiangqiRules.apply(board, move);
            nextBoard = applied.board();
            captured = applied.captured();
        }
        board = nextBoard;
        castling = nextCastling;

        String notation = variant == ChessVariant.INTERNATIONAL
                ? ChessNotation.algebraic(mover, move, captured, history.size() + 1)
                : ChessNotation.chinese(mover, move, captured, history.size() + 1);

        boolean check = variant == ChessVariant.INTERNATIONAL
                ? ChessRules.inCheck(board, current.opposite())
                : XiangqiRules.inCheck(board, current.opposite());

        String remark = describeSpecial(mover, move, captured, enPassant);
        history.add(new MoveRecord(move, mover, captured, current, notation, check, remark));

        // 判定对方是否被将死/困毙
        PieceColor opponent = current.opposite();
        boolean opponentInCheck = variant == ChessVariant.INTERNATIONAL
                ? ChessRules.inCheck(board, opponent)
                : XiangqiRules.inCheck(board, opponent);
        List<ChessMove> opponentMoves = variant == ChessVariant.INTERNATIONAL
                ? ChessRules.legalMoves(board, opponent, castling)
                : XiangqiRules.legalMoves(board, opponent);
        if (opponentMoves.isEmpty()) {
            if (opponentInCheck) {
                status = current == PieceColor.RED ? Status.RED_WIN : Status.BLACK_WIN;
            } else {
                status = Status.DRAW;
            }
        } else {
            current = opponent;
        }

        String message = notation + (status != Status.ONGOING
                ? t("chess.game.overSuffix", status.label())
                : check ? t("chess.game.checkSuffix") : "");
        return PlayResult.success(message, captured, check || opponentInCheck);
    }

    private static String describeSpecial(Piece mover, ChessMove move, Piece captured, boolean enPassant) {
        StringBuilder sb = new StringBuilder();
        if (captured != null) sb.append(t("chess.game.captured", captured.kind().label()));
        if (enPassant) sb.append(t("chess.game.enPassant"));
        if (move.isPromotion()) sb.append(t("chess.game.promotion", move.promotion().label()));
        if (mover != null && mover.kind() == PieceKind.KING
                && Math.abs(move.to().col() - move.from().col()) == 2) {
            sb.append(t("chess.game.castling"));
        }
        return sb.toString();
    }

    /** 悔棋：回退一步。 */
    public boolean undo() {
        if (snapshots.isEmpty()) return false;
        Snapshot s = snapshots.pop();
        board = s.board();
        current = s.current();
        status = s.status();
        castling = s.castling();
        history.clear();
        history.addAll(s.history());
        return true;
    }

    public boolean canUndo() {
        return !snapshots.isEmpty();
    }

    /** 人机模式下是否轮到 AI。 */
    public boolean isAiTurn() {
        if (status != Status.ONGOING) return false;
        return switch (playMode) {
            case HUMAN_VS_AI -> current == PieceColor.BLACK; // 玩家执红先手
            case AI_VS_AI, SPECTATE -> true;
            default -> false;
        };
    }

    public boolean allowsHumanMove() {
        return status == Status.ONGOING && !isAiTurn();
    }

    /** 将死/被将状态文本，供 UI 展示。 */
    public String checkText() {
        if (status != Status.ONGOING) return status.label();
        boolean checked = variant == ChessVariant.INTERNATIONAL
                ? ChessRules.inCheck(board, current)
                : XiangqiRules.inCheck(board, current);
        return checked ? t("chess.check", current.label()) : "";
    }
}
