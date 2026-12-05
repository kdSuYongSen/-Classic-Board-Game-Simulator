package com.example.gosim.net;

import com.example.gosim.checkers.ChineseCheckersGame;
import com.example.gosim.checkers.HexBoard;
import com.example.gosim.checkers.InternationalCheckersGame;
import com.example.gosim.chess.ChessGame;
import com.example.gosim.chess.ChessMove;
import com.example.gosim.chess.PieceKind;
import com.example.gosim.core.Game;
import com.example.gosim.model.Point;
import com.example.gosim.tictactoe.TicTacToeGame;

import java.util.Comparator;

/**
 * 一手棋的网络表示（纯文本，字段用竖线分隔）。
 * <p>棋盘类：{@code board|行|列} 或 {@code board|pass}；
 * 象棋：{@code chess|起行|起列|终行|终列|升变兵种或 -}。
 * 编码与解析放在一处，界面只负责调用，测试可以直接对同一份实现做回归。</p>
 */
public final class GamePayload {

    private GamePayload() {
    }

    public static String encodeBoard(int row, int col) {
        return "board|" + row + "|" + col;
    }

    public static String encodePass() {
        return "board|pass";
    }

    public static String encodeTicTacToe(int cell) {
        return "ttt|" + cell;
    }

    /** 井字棋重开一局（只有房主发，双方同步清盘）。 */
    public static String encodeReset(String prefix) {
        return prefix + "|reset";
    }

    /** 中国跳棋一步：六角格用轴向坐标 (q,r)，两端都可还原成格子。 */
    public static String encodeChineseCheckers(HexBoard.Cell from, HexBoard.Cell to) {
        return "cc|" + from.q() + "|" + from.r() + "|" + to.q() + "|" + to.r();
    }

    /** 国际跳棋一步：只发起止格，吃子列表由本地 legalMoves 还原（同一走法吃子固定）。 */
    public static String encodeInternationalCheckers(InternationalCheckersGame.Move move) {
        return "ic|" + move.fr() + "|" + move.fc() + "|" + move.tr() + "|" + move.tc();
    }

    public static String encodeChess(ChessMove move) {
        return "chess|" + move.from().row() + "|" + move.from().col() + "|"
                + move.to().row() + "|" + move.to().col() + "|"
                + (move.promotion() == null ? "-" : move.promotion().name());
    }

    /** 井字棋消息。 */
    public static boolean isTicTacToe(String payload) {
        return payload != null && payload.startsWith("ttt|");
    }

    /** 跳棋消息（中国 cc / 国际 ic）。 */
    public static boolean isCheckers(String payload) {
        return payload != null && (payload.startsWith("cc|") || payload.startsWith("ic|"));
    }

    /** 是否是「重开一局」指令。 */
    public static boolean isReset(String payload) {
        return payload != null && payload.endsWith("|reset");
    }

    /** 从井字棋消息里取出格号；格式不对返回 -1。 */
    public static int ticTacToeCell(String payload) {
        if (!isTicTacToe(payload) || isReset(payload)) {
            return -1;
        }
        String[] p = payload.split("\\|");
        try {
            return Integer.parseInt(p[1]);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** 把一条井字棋消息应用到本地棋局；坏消息返回 false，不抛异常。 */
    public static boolean applyTicTacToe(String payload, TicTacToeGame game) {
        if (game == null) {
            return false;
        }
        String[] p = payload == null ? new String[0] : payload.split("\\|");
        if (p.length < 2 || !"ttt".equals(p[0]) || "reset".equals(p[1])) {
            return false;   // reset 由面板处理，这里不碰棋局
        }
        try {
            return game.play(Integer.parseInt(p[1]));
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /**
     * 把一条跳棋消息应用到本地棋局。
     * <p>国际跳棋只传起止格：走法对象里的吃子列表必须与本地 legalMoves 对上，
     * 否则 {@code play} 会拒绝——这样两端不会因为吃子路径不同而分叉。</p>
     */
    public static boolean applyCheckers(String payload, ChineseCheckersGame chinese,
                                        InternationalCheckersGame international) {
        String[] p = payload == null ? new String[0] : payload.split("\\|");
        if (p.length < 2) {
            return false;
        }
        try {
            if ("cc".equals(p[0]) && chinese != null) {
                if ("reset".equals(p[1])) {
                    return false;
                }
                if (p.length < 5) {
                    return false;
                }
                return chinese.move(new HexBoard.Cell(Integer.parseInt(p[1]), Integer.parseInt(p[2])),
                        new HexBoard.Cell(Integer.parseInt(p[3]), Integer.parseInt(p[4])));
            }
            if ("ic".equals(p[0]) && international != null) {
                if ("reset".equals(p[1])) {
                    return false;
                }
                if (p.length < 5) {
                    return false;
                }
                int fr = Integer.parseInt(p[1]);
                int fc = Integer.parseInt(p[2]);
                int tr = Integer.parseInt(p[3]);
                int tc = Integer.parseInt(p[4]);
                InternationalCheckersGame.Move move = international.legalMoves().stream()
                        .filter(m -> m.fr() == fr && m.fc() == fc && m.tr() == tr && m.tc() == tc)
                        .max(Comparator.comparingInt(m -> m.captured().size()))
                        .orElse(null);
                return move != null && international.play(move);
            }
        } catch (RuntimeException ignored) {
            // 对手版本不同或消息损坏：丢弃这一手
        }
        return false;
    }

    /**
     * 把一条棋谱消息应用到本地棋局。
     *
     * @param payload  对方发来的消息
     * @param board    棋盘类对局（可为 null）
     * @param chess    象棋对局（可为 null）
     * @return 是否成功应用；格式不认识或版本不一致时返回 false，不抛异常
     */
    public static boolean apply(String payload, Game board, ChessGame chess) {
        String[] p = payload == null ? new String[0] : payload.split("\\|");
        if (p.length < 2) {
            return false;
        }
        try {
            if ("board".equals(p[0]) && board != null) {
                if ("pass".equals(p[1])) {
                    return board.pass().ok();
                }
                if (p.length < 3) {
                    return false;
                }
                return board.play(Integer.parseInt(p[1]), Integer.parseInt(p[2])).ok();
            }
            if ("chess".equals(p[0]) && chess != null && p.length >= 5) {
                Point from = new Point(Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                Point to = new Point(Integer.parseInt(p[3]), Integer.parseInt(p[4]));
                PieceKind promotion = p.length >= 6 && !"-".equals(p[5])
                        ? PieceKind.valueOf(p[5]) : null;
                return chess.play(new ChessMove(from, to, promotion)).ok();
            }
        } catch (RuntimeException ignored) {
            // 对手版本不同、消息损坏或非法走子：丢弃这一手，不影响后续对局
        }
        return false;
    }
}
