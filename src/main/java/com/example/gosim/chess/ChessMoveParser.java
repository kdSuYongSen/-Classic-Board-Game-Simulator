package com.example.gosim.chess;

import com.example.gosim.i18n.I18n;
import com.example.gosim.model.Point;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文字走棋解析器：把文字指令解析为合法着法。
 * 中国象棋：支持汉字/阿拉伯数字混用、繁简兵种字，如 "马8进7"、"马八进七"、"炮二平五"。
 * 国际象棋：支持标准代数记谱 SAN，如 "e4"、"Nf3"、"exd5"、"O-O"、"e8=Q"、"Qh4#"；
 *           支持起止列/行消歧（如 "Nbd7"、"N1f3"）与大小写。
 * 解析后只在合法着法集合中匹配，故不会返回非法着法。
 */
public final class ChessMoveParser {

    public record ParseResult(boolean ok, ChessMove move, String message) {
        public static ParseResult fail(String message) {
            return new ParseResult(false, null, message);
        }
        public static ParseResult success(ChessMove move, String message) {
            return new ParseResult(true, move, message);
        }
    }

    /** 兵种字 → 兵种。含繁体、异体与红黑不同叫法。 */
    private static final Map<Character, PieceKind> PIECE_CHARS = Map.ofEntries(
            Map.entry('马', PieceKind.HORSE), Map.entry('馬', PieceKind.HORSE), Map.entry('傌', PieceKind.HORSE),
            Map.entry('车', PieceKind.CHARIOT), Map.entry('車', PieceKind.CHARIOT), Map.entry('俥', PieceKind.CHARIOT),
            Map.entry('炮', PieceKind.CANNON), Map.entry('砲', PieceKind.CANNON),
            Map.entry('兵', PieceKind.SOLDIER), Map.entry('卒', PieceKind.SOLDIER),
            Map.entry('将', PieceKind.GENERAL), Map.entry('將', PieceKind.GENERAL),
            Map.entry('帅', PieceKind.GENERAL), Map.entry('帥', PieceKind.GENERAL),
            Map.entry('士', PieceKind.ADVISOR), Map.entry('仕', PieceKind.ADVISOR),
            Map.entry('象', PieceKind.ELEPHANT), Map.entry('相', PieceKind.ELEPHANT)
    );

    private ChessMoveParser() {
    }

    /** 按当前棋类分派文字走棋解析。 */
    public static ParseResult parse(ChessGame game, String input) {
        if (game == null) {
            return ParseResult.fail(I18n.t("chess.parse.noGame"));
        }
        if (input == null || input.isBlank()) {
            return ParseResult.fail(I18n.t("chess.parse.empty"));
        }
        if (game.variant() == ChessVariant.INTERNATIONAL) {
            return parseAlgebraic(game, input);
        }
        if (game.variant() != ChessVariant.XIANGQI) {
            return ParseResult.fail(I18n.t("chess.parse.unsupported"));
        }
        String text = input.trim()
                .replaceAll("[\\s，,。.、]", "")   // 去空白与常见标点
                .replace("０", "0").replace("１", "1").replace("２", "2")
                .replace("３", "3").replace("４", "4").replace("５", "5")
                .replace("６", "6").replace("７", "7").replace("８", "8")
                .replace("９", "9");
        if (text.length() < 4) {
            return ParseResult.fail(I18n.t("chess.parse.tooShort"));
        }

        PieceKind kind = PIECE_CHARS.get(text.charAt(0));
        if (kind == null) {
            return ParseResult.fail(I18n.t("chess.parse.badPiece", text.charAt(0)));
        }
        char verbChar = text.charAt(2);
        Action action;
        if (verbChar == '平') action = Action.FLAT;
        else if (verbChar == '进' || verbChar == '進') action = Action.ADVANCE;
        else if (verbChar == '退') action = Action.RETREAT;
        else return ParseResult.fail(I18n.t("chess.parse.badAction", verbChar));

        Integer fromNum = number(text.substring(1, 2));
        Integer targetNum = number(text.substring(3));
        if (fromNum == null || targetNum == null || fromNum < 1 || fromNum > 9 || targetNum < 1 || targetNum > 9) {
            return ParseResult.fail(I18n.t("chess.parse.badNumber"));
        }

        PieceColor side = game.currentPlayer();
        // 红方列号 = col+1；黑方列号 = 9-col
        int fromCol = side == PieceColor.RED ? fromNum - 1 : 9 - fromNum;
        boolean slanted = kind == PieceKind.HORSE || kind == PieceKind.ELEPHANT || kind == PieceKind.ADVISOR;

        List<ChessMove> candidates = new ArrayList<>();
        for (ChessMove m : game.legalMoves()) {
            if (m.from().col() != fromCol) continue;
            Piece p = game.board().get(m.from().row(), m.from().col());
            if (p == null || p.kind() != kind) continue;
            if (matches(m, action, side, slanted, targetNum)) {
                candidates.add(m);
            }
        }
        if (candidates.isEmpty()) {
            return ParseResult.fail(I18n.t("chess.parse.noMatchXiangqi", text));
        }
        if (candidates.size() > 1) {
            return ParseResult.fail(I18n.t("chess.parse.ambiguousXiangqi", candidates.size()));
        }
        ChessMove move = candidates.get(0);
        return ParseResult.success(move, I18n.t("chess.parse.recognized", describe(kind, fromNum, action, targetNum)));
    }

    private enum Action { FLAT, ADVANCE, RETREAT }

    /** 判断着法是否匹配动作与目标。 */
    private static boolean matches(ChessMove m, Action action, PieceColor side,
                                   boolean slanted, int targetNum) {
        int fromRow = m.from().row();
        int toRow = m.to().row();
        int toCol = m.to().col();
        boolean forward = side == PieceColor.RED ? toRow < fromRow : toRow > fromRow;
        return switch (action) {
            case FLAT -> toRow == fromRow && toCol == (side == PieceColor.RED ? targetNum - 1 : 9 - targetNum);
            case ADVANCE, RETREAT -> {
                if (slanted) {
                    // 马/象/士：进退跟的是目标列
                    int expectedCol = side == PieceColor.RED ? targetNum - 1 : 9 - targetNum;
                    yield toCol == expectedCol && (action == Action.ADVANCE ? forward : !forward);
                } else {
                    // 车/炮/兵/将：进退跟的是步数
                    int steps = Math.abs(toRow - fromRow);
                    yield steps == targetNum && (action == Action.ADVANCE ? forward : !forward);
                }
            }
        };
    }

    /** 汉字/阿拉伯数字 → 数值。 */
    private static Integer number(String s) {
        if (s == null || s.isEmpty()) return null;
        if (s.length() == 1) {
            char c = s.charAt(0);
            if (c >= '1' && c <= '9') return c - '0';
            return cnDigit(c);
        }
        // 处理"十"开头（如 十、十一、十二）
        if (s.charAt(0) == '十') {
            int v = s.length() == 1 ? 10 : cnDigit(s.charAt(1));
            return v < 0 ? null : 10 + v;
        }
        if (s.length() == 2 && s.charAt(1) == '十') {
            int tens = cnDigit(s.charAt(0));
            return tens < 0 ? null : tens * 10;
        }
        return null;
    }

    private static int cnDigit(char c) {
        return switch (c) {
            case '零', '〇', '0' -> 0;
            case '一', '壹' -> 1;
            case '二', '贰', '两' -> 2;
            case '三', '叁' -> 3;
            case '四', '肆' -> 4;
            case '五', '伍' -> 5;
            case '六', '陆' -> 6;
            case '七', '柒' -> 7;
            case '八', '捌' -> 8;
            case '九', '玖' -> 9;
            default -> -1;
        };
    }

    private static String describe(PieceKind kind, int from, Action action, int target) {
        String verb = action == Action.FLAT ? "平" : action == Action.ADVANCE ? "进" : "退";
        return kind.chinese() + from + verb + target;
    }

    // ---------------------------------------------------------------- 国际象棋 SAN

    /** SAN 正则：兵种 起始列 起始行 [x] 目标列 目标行 [=升变] [+/#/!/?] */
    private static final Pattern SAN = Pattern.compile(
            "^([KQRBN]?)([a-h]?)([1-8]?)(x?)([a-h])([1-8])(?:=[KQRBN])?[+#?!]*$",
            Pattern.CASE_INSENSITIVE);

    private static final Map<Character, PieceKind> SAN_KIND = Map.of(
            'K', PieceKind.KING, 'Q', PieceKind.QUEEN, 'R', PieceKind.ROOK,
            'B', PieceKind.BISHOP, 'N', PieceKind.KNIGHT);

    /** 解析国际象棋代数记谱（SAN）。 */
    private static ParseResult parseAlgebraic(ChessGame game, String input) {
        String text = input.trim().replaceAll("[\\s，,。.、]", "");

        // 易位：O-O / O-O-O（兼容数字 0）
        String castle = text.toUpperCase().replace('0', 'O');
        if (castle.equals("O-O") || castle.equals("O-O-O")) {
            return matchAlgebraic(game, text, null, null, null, null,
                    castle.equals("O-O-O") ? 2 : 6, -1, null, true);
        }

        Matcher m = SAN.matcher(text);
        if (!m.matches()) {
            return ParseResult.fail(I18n.t("chess.parse.badSan", text));
        }
        String kindToken = m.group(1).toUpperCase();
        PieceKind kind = kindToken.isEmpty() ? PieceKind.PAWN : SAN_KIND.get(kindToken.charAt(0));
        String fromFile = m.group(2).isEmpty() ? null : m.group(2).toLowerCase();
        String fromRank = m.group(3).isEmpty() ? null : m.group(3);
        boolean capture = !m.group(4).isEmpty();
        String toFile = m.group(5).toLowerCase();
        int toRank = Integer.parseInt(m.group(6));
        Character promotion = null;
        int eq = text.indexOf('=');
        if (eq >= 0 && eq + 1 < text.length()) {
            promotion = Character.toUpperCase(text.charAt(eq + 1));
        }
        // 项目坐标：row 0 是黑方底线(rank 8)，row 7 是白方底线(rank 1)
        int toRow = 8 - toRank;
        int toCol = toFile.charAt(0) - 'a';
        Integer fromCol = fromFile == null ? null : fromFile.charAt(0) - 'a';
        Integer fromRow = fromRank == null ? null : 8 - Integer.parseInt(fromRank);

        return matchAlgebraic(game, text, kind, fromCol, fromRow, capture, toCol, toRow,
                promotion, false);
    }

    /** 在国际象棋合法着法中匹配解析结果。 */
    private static ParseResult matchAlgebraic(ChessGame game, String text, PieceKind kind,
                                              Integer fromCol, Integer fromRow, Boolean capture,
                                              int toCol, int toRow, Character promotion, boolean castle) {
        List<ChessMove> candidates = new ArrayList<>();
        for (ChessMove m : game.legalMoves()) {
            if (!castle && (m.to().col() != toCol || m.to().row() != toRow)) continue;
            if (castle && m.to().col() != toCol) continue;
            Piece p = game.board().get(m.from().row(), m.from().col());
            if (p == null) continue;
            if (castle) {
                if (p.kind() != PieceKind.KING || Math.abs(m.to().col() - m.from().col()) != 2) continue;
            } else {
                if (kind != null && p.kind() != kind) continue;
                if (fromCol != null && m.from().col() != fromCol) continue;
                if (fromRow != null && m.from().row() != fromRow) continue;
                if (promotion != null) {
                    PieceKind promoKind = SAN_KIND.get(promotion);
                    if (!m.isPromotion() || m.promotion() != promoKind) continue;
                }
                if (Boolean.TRUE.equals(capture)) {
                    boolean actualCapture = game.board().get(m.to().row(), m.to().col()) != null;
                    if (!actualCapture && p.kind() != PieceKind.PAWN) continue; // 吃过路兵仅兵可
                }
            }
            candidates.add(m);
        }
        if (candidates.isEmpty()) {
            return ParseResult.fail(I18n.t("chess.parse.noMatchSan", text));
        }
        if (candidates.size() > 1) {
            return ParseResult.fail(I18n.t("chess.parse.ambiguousSan", candidates.size()));
        }
        return ParseResult.success(candidates.get(0), I18n.t("chess.parse.recognized", text));
    }
}
