package com.example.gosim.junqi;

import com.example.gosim.chess.PieceColor;
import java.util.*;

/** 军棋规则：移动合法性、可达点、吃子判定、胜负。 */
public final class JunqiRules {

    /** 吃子结果。 */
    public enum AttackResult {
        ATTACKER_WINS,   // 攻方吃掉守方并占位
        DEFENDER_WINS,   // 守方存活，攻方阵亡
        BOTH_DIE,        // 同归于尽
        FLAG_CAPTURED,   // 攻方扛旗（守方军旗被夺）
        ILLEGAL          // 非法攻击（如攻击行营内棋子）
    }

    private JunqiRules() { }

    /** 棋子是否可移动（地雷/军旗固定）。 */
    public static boolean canMove(JunqiPiece p) {
        return p != null && p.kind().movable();
    }

    /**
     * 从 (r,c) 出发的所有合法落点（空位或敌子位置）。
     * 公路一格；铁路直线任意距离；工兵可沿铁路拐弯（BFS）。
     */
    public static List<int[]> reachable(JunqiBoard board, int r, int c) {
        List<int[]> out = new ArrayList<>();
        JunqiPiece p = board.get(r, c);
        if (!canMove(p)) return out;
        // 大本营里的棋子不能动：进得去出不来是军棋的基本约束
        if (board.cellType(r, c) == JunqiBoard.CellType.CAMP) return out;
        boolean engineer = p.kind() == JunqiKind.ENGINEER;
        // 只有站在铁路上的棋子才能沿铁路滑行；公路格挪一格上铁路就到头了
        boolean onRailway = board.cellType(r, c) == JunqiBoard.CellType.RAILWAY;

        // 公路：四邻一格
        int[][] dirs = {{-1,0},{1,0},{0,-1},{0,1}};
        for (int[] d : dirs) {
            int nr = r + d[0], nc = c + d[1];
            if (board.inBounds(nr, nc) && canEnter(board, p, nr, nc) && !out.contains(new int[]{nr,nc})) {
                out.add(new int[]{nr,nc});
            }
        }
        // 铁路：直线任意距离，不能越过棋子
        if (onRailway) {
            for (int[] d : dirs) {
                int nr = r + d[0], nc = c + d[1];
                while (board.inBounds(nr, nc) && board.cellType(nr, nc) == JunqiBoard.CellType.RAILWAY) {
                    if (!canEnter(board, p, nr, nc)) break;
                    if (!out.contains(new int[]{nr,nc})) out.add(new int[]{nr,nc});
                    if (!board.isEmpty(nr, nc)) break; // 遇到棋子停止（可吃但不能越过）
                    nr += d[0]; nc += d[1];
                }
            }
        }
        // 工兵：沿铁路 BFS 拐弯（铁路格之间可拐弯，不能越过棋子）
        if (engineer && onRailway) {
            Set<String> visited = new HashSet<>();
            Deque<int[]> queue = new ArrayDeque<>();
            // 从相邻铁路格开始
            for (int[] d : dirs) {
                int nr = r + d[0], nc = c + d[1];
                if (board.inBounds(nr, nc) && board.cellType(nr, nc) == JunqiBoard.CellType.RAILWAY
                        && canEnter(board, p, nr, nc)) {
                    queue.add(new int[]{nr,nc});
                    visited.add(nr+","+nc);
                }
            }
            while (!queue.isEmpty()) {
                int[] cur = queue.poll();
                if (!out.contains(new int[]{cur[0],cur[1]})) out.add(new int[]{cur[0],cur[1]});
                if (!board.isEmpty(cur[0], cur[1])) continue; // 遇棋子停止延伸（该格可吃但不可越过）
                for (int[] d : dirs) {
                    int nr = cur[0] + d[0], nc = cur[1] + d[1];
                    String key = nr+","+nc;
                    if (board.inBounds(nr, nc) && board.cellType(nr, nc) == JunqiBoard.CellType.RAILWAY
                            && !visited.contains(key) && canEnter(board, p, nr, nc)) {
                        visited.add(key);
                        queue.add(new int[]{nr,nc});
                    }
                }
            }
        }
        return out;
    }

    /** 能否进入/停留该格（己方棋子不可，敌方可以）。 */
    private static boolean canEnter(JunqiBoard board, JunqiPiece p, int r, int c) {
        JunqiPiece target = board.get(r, c);
        return target == null || target.color() != p.color();
    }

    /** 落点是否合法（reachable 中包含）。 */
    public static boolean isLegalMove(JunqiBoard board, int fr, int fc, int tr, int tc) {
        for (int[] p : reachable(board, fr, fc)) {
            if (p[0] == tr && p[1] == tc) return true;
        }
        return false;
    }

    /** 吃子判定。 */
    public static AttackResult attack(JunqiPiece attacker, JunqiPiece defender, int tr, int tc, JunqiBoard board) {
        if (attacker == null || defender == null) return AttackResult.ILLEGAL;
        if (attacker.color() == defender.color()) return AttackResult.ILLEGAL;
        // 行营内棋子不可被吃
        if (board.cellType(tr, tc) == JunqiBoard.CellType.CAMP_HEADQUARTER) return AttackResult.ILLEGAL;
        // 军旗没有战斗力：任何子（含炸弹）碰到即扛旗获胜，所以要排在炸弹之前判
        if (defender.kind() == JunqiKind.FLAG) return AttackResult.FLAG_CAPTURED;
        // 炸弹：同归于尽
        if (attacker.kind() == JunqiKind.BOMB || defender.kind() == JunqiKind.BOMB) {
            return AttackResult.BOTH_DIE;
        }
        // 地雷：只能工兵挖（工兵存活），其他同归于尽
        if (defender.kind() == JunqiKind.LANDMINE) {
            return attacker.kind() == JunqiKind.ENGINEER
                    ? AttackResult.ATTACKER_WINS : AttackResult.BOTH_DIE;
        }
        // 地雷不能主动吃（攻方为地雷时，Reachable 已禁止移动，这里兜底）
        if (attacker.kind() == JunqiKind.LANDMINE) return AttackResult.BOTH_DIE;
        // 大小比较
        int a = attacker.kind().rank(), d = defender.kind().rank();
        if (a > d) return AttackResult.ATTACKER_WINS;
        if (a == d) return AttackResult.BOTH_DIE;
        return AttackResult.DEFENDER_WINS;
    }

    /**
     * 该方是否还有真正可执行的一步：走到空位，或吃掉一个能吃的敌子。
     * <p>{@link #reachable} 会把「对方行营里的棋子」也列为落点，但那是非法攻击，
     * 不能算作有棋可走。</p>
     */
    public static boolean canAct(JunqiBoard board, PieceColor color) {
        for (int r = 0; r < JunqiBoard.ROWS; r++) {
            for (int c = 0; c < JunqiBoard.COLS; c++) {
                JunqiPiece p = board.get(r, c);
                if (p == null || p.color() != color || !canMove(p)) continue;
                for (int[] to : reachable(board, r, c)) {
                    JunqiPiece target = board.get(to[0], to[1]);
                    if (target == null) return true;
                    if (attack(p, target, to[0], to[1], board) != AttackResult.ILLEGAL) return true;
                }
            }
        }
        return false;
    }

    /** 胜负判断：某方军旗被夺或无可动棋子。 */
    public static PieceColor winner(JunqiBoard board) {
        for (PieceColor color : new PieceColor[]{PieceColor.RED, PieceColor.BLACK}) {
            if (board.findFlag(color) == null) {
                return color == PieceColor.RED ? PieceColor.BLACK : PieceColor.RED;
            }
            // 「有可动棋子」要按真正能执行一步来算：被钉在大本营、被自己人围死、
            // 或者唯一能去的格子是对方行营里的子，都等于没得走，按规则该判负。
            if (!canAct(board, color)) {
                return color == PieceColor.RED ? PieceColor.BLACK : PieceColor.RED;
            }
        }
        return null;
    }
}
