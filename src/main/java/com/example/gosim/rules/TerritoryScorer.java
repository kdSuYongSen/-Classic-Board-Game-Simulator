package com.example.gosim.rules;

import com.example.gosim.i18n.I18n;
import com.example.gosim.model.Board;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 目数计算：空点按其边界棋子颜色归属，双方都有边界则为公气（不计）。
 * 最终得分 = 地域 + 提子数。
 */
public final class TerritoryScorer {

    private TerritoryScorer() {
    }

    public record Score(int blackTerritory, int whiteTerritory, int blackCaptures, int whiteCaptures,
                        int blackTotal, int whiteTotal) {

        public Score(int blackTerritory, int whiteTerritory, int blackCaptures, int whiteCaptures) {
            this(blackTerritory, whiteTerritory, blackCaptures, whiteCaptures,
                    blackTerritory + blackCaptures, whiteTerritory + whiteCaptures);
        }

        /** 黑棋领先为正，白棋领先为负。 */
        public int margin() {
            return blackTotal - whiteTotal;
        }

        public String winnerDescription() {
            int margin = margin();
            if (margin == 0) {
                return I18n.t("rules.score.draw");
            }
            return I18n.t("rules.score.win",
                    I18n.t(margin > 0 ? "stone.black" : "stone.white"), Math.abs(margin));
        }
    }

    public static Score score(Board board, int blackCaptures, int whiteCaptures) {
        int size = board.size();
        boolean[][] visited = new boolean[size][size];
        int blackTerritory = 0;
        int whiteTerritory = 0;

        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (!board.isEmpty(r, c) || visited[r][c]) {
                    continue;
                }
                int regionSize = 0;
                boolean touchesBlack = false;
                boolean touchesWhite = false;
                Deque<Point> queue = new ArrayDeque<>();
                queue.add(new Point(r, c));
                visited[r][c] = true;

                while (!queue.isEmpty()) {
                    Point p = queue.poll();
                    regionSize++;
                    for (Point nb : board.neighbors(p.row(), p.col())) {
                        Stone s = board.get(nb.row(), nb.col());
                        if (s == Stone.EMPTY) {
                            if (!visited[nb.row()][nb.col()]) {
                                visited[nb.row()][nb.col()] = true;
                                queue.add(nb);
                            }
                        } else if (s == Stone.BLACK) {
                            touchesBlack = true;
                        } else {
                            touchesWhite = true;
                        }
                    }
                }

                if (touchesBlack && !touchesWhite) {
                    blackTerritory += regionSize;
                } else if (touchesWhite && !touchesBlack) {
                    whiteTerritory += regionSize;
                }
                // 双方相邻或无人相邻的空点不计入任何一方
            }
        }
        return new Score(blackTerritory, whiteTerritory, blackCaptures, whiteCaptures);
    }
}
