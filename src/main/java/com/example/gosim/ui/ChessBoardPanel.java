package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.chess.ChessGame;
import com.example.gosim.chess.ChessMove;
import com.example.gosim.chess.ChessRules;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.chess.Piece;
import com.example.gosim.chess.PieceBoard;
import com.example.gosim.chess.PieceColor;
import com.example.gosim.chess.XiangqiRules;
import com.example.gosim.model.Point;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.GradientPaint;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * 棋类棋盘面板：绘制国际象棋 / 中国象棋棋盘与兵种汉字，支持选子→走子交互、
 * 合法落点高亮、最后一手标记。背景复用项目内 board-background.png。
 */
public final class ChessBoardPanel extends JPanel {

    private static final int MARGIN = 46;
    private static final int CELL = 58;
    private static final Color RED_PIECE = new Color(190, 45, 40);
    private static final Color DARK_PIECE = new Color(35, 35, 40);

    private ChessGame game;
    private final Runnable onChange;
    private final Runnable onIllegal;
    private final BufferedImage background;
    private Point selected;
    private List<ChessMove> selectedMoves = List.of();
    /** 联机时拦住非本方回合的点击；默认放行。 */
    private java.util.function.BooleanSupplier moveGate = () -> true;
    /** 本地走出合法一手后的回调。 */
    private java.util.function.Consumer<ChessMove> localMoveHook;

    /** 设置走子闸门：返回 false 时这一手不生效（联机等待对方回合）。 */
    public void setMoveGate(java.util.function.BooleanSupplier gate) {
        this.moveGate = gate == null ? () -> true : gate;
    }

    /** 设置本地成功走子的回调，联机时用来把这手发给对方。 */
    public void setLocalMoveHook(java.util.function.Consumer<ChessMove> hook) {
        this.localMoveHook = hook;
    }

    public ChessBoardPanel(ChessGame game, Runnable onChange, Runnable onIllegal) {
        this.game = game;
        this.onChange = onChange;
        this.onIllegal = onIllegal;
        this.background = BoardBackground.load();
        setBackground(new Color(222, 194, 150));
        updatePreferredSize();
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                handleClick(e);
            }
        });
    }

    /** 供测试读取当前棋局。 */
    ChessGame game() {
        return game;
    }

    public void setGame(ChessGame game) {
        this.game = game;
        clearSelection();
        updatePreferredSize();
        revalidate();
        repaint();
    }

    public void clearSelection() {
        selected = null;
        selectedMoves = List.of();
    }

    private void updatePreferredSize() {
        int rows = game.board().rows();
        int cols = game.board().cols();
        if (squareBoard()) {
            // 8×8 方格盘：棋子占满格子，棋盘尺寸按格数算
            // 底部多留 12px 放 a-h 坐标，避免压在木框上
            setPreferredSize(new Dimension(MARGIN * 2 + CELL * cols,
                    MARGIN * 2 + CELL * rows + 12));
        } else {
            setPreferredSize(new Dimension(MARGIN * 2 + CELL * (cols - 1),
                    MARGIN * 2 + CELL * (rows - 1)));
        }
    }

    /** 国际象棋按方格走子，中国象棋按交叉点走子。 */
    private boolean squareBoard() {
        return game.variant() == ChessVariant.INTERNATIONAL;
    }

    private int squareX(int col) {
        return MARGIN + CELL * col;
    }

    private int squareY(int row) {
        return MARGIN + CELL * row;
    }

    private int centerX(int col) {
        return squareBoard() ? squareX(col) + CELL / 2 : squareX(col);
    }

    private int centerY(int row) {
        return squareBoard() ? squareY(row) + CELL / 2 : squareY(row);
    }

    /** 方格盘：点在哪个格子里（含整格范围），越界返回 -1。 */
    private int squareCellAt(int px, int py) {
        PieceBoard b = game.board();
        if (px < MARGIN || py < MARGIN
                || px >= MARGIN + CELL * b.cols() || py >= MARGIN + CELL * b.rows()) {
            return -1;
        }
        int c = (px - MARGIN) / CELL;
        int r = (py - MARGIN) / CELL;
        return r * b.cols() + c;
    }

    private void handleClick(MouseEvent e) {
        if (!game.allowsHumanMove()) {
            onIllegal.run();
            return;
        }
        PieceBoard b = game.board();
        int px = e.getX(), py = e.getY();
        int col;
        int row;
        // 判定区按棋子贴图大小给：棋子半径是 CELL/2-5，
        // 比整格小一圈——点击落在棋子附近（而不是格子空白处）就能选中。
        // 相邻两点的判定区互不重叠，判定由 HitTest 统一分配。
        // 方格盘与交叉点盘的判定方式不同：
        // 方格盘每格独立，点在格内（含边缘）都算这一格——否则边缘点击会被邻格抢走；
        // 交叉点盘棋子就在交叉点上，判定区取棋子贴图大小，点在交叉点附近即可。
        int index;
        if (squareBoard()) {
            index = squareCellAt(px, py);
        } else {
            // 半格：相邻交叉点的判定区在中线相接，不重叠也不留死区
            double spriteRadius = CELL / 2.0;
            List<HitTest.Target> points = new ArrayList<>(b.rows() * b.cols());
            for (int r = 0; r < b.rows(); r++) {
                for (int c = 0; c < b.cols(); c++) {
                    points.add(HitTest.circle(MARGIN + c * CELL, MARGIN + r * CELL,
                            spriteRadius, r * b.cols() + c));
                }
            }
            HitTest.Target hit = HitTest.pick(px, py, points, spriteRadius);
            if (hit == null) {
                clearSelection();
                repaint();
                return;
            }
            index = (Integer) hit.id;
        }
        if (index < 0) {
            clearSelection();
            repaint();
            return;
        }
        row = index / b.cols();
        col = index % b.cols();

        Point clicked = new Point(row, col);
        // 已选中：尝试走到该点
        if (selected != null) {
            ChessMove move = selectedMoves.stream()
                    .filter(m -> m.to().equals(clicked))
                    .findFirst().orElse(null);
            if (move != null) {
                if (!moveGate.getAsBoolean()) {
                    onIllegal.run();
                    clearSelection();
                    repaint();
                    return;
                }
                ChessGame.PlayResult result = game.play(move);
                clearSelection();
                onChange.run();
                repaint();
                if (!result.ok()) {
                    onIllegal.run();
                } else {
                    SoundController.get().play(result.captured() != null
                            ? SoundEffect.CAPTURE : SoundEffect.STONE);
                    if (localMoveHook != null) {
                        localMoveHook.accept(move);
                    }
                }
                return;
            }
        }
        // 点击己方棋子：选中它
        Piece p = b.get(row, col);
        if (p != null && p.color() == game.currentPlayer()) {
            selected = clicked;
            List<ChessMove> all = game.legalMoves();
            selectedMoves = all.stream().filter(m -> m.from().equals(clicked)).toList();
            repaint();
        } else {
            clearSelection();
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            Skin.quality(g2);
            BoardBackground.draw(g2, background, getWidth(), getHeight());
            int rows = game.board().rows();
            int cols = game.board().cols();

            if (squareBoard()) {
                drawInternationalBoard(g2, rows, cols);
                drawChessCoordinates(g2, rows, cols);
            } else {
                int right = MARGIN + CELL * (cols - 1);
                int bottom = MARGIN + CELL * (rows - 1);
                drawGrid(g2, rows, cols, right, bottom);
                drawXiangqiExtras(g2);
            }
            drawLastMove(g2);
            drawSelection(g2);
            drawPieces(g2);
        } finally {
            g2.dispose();
        }
    }

    /** 国际象棋：8×8 深浅格 + 木框；棋子站在方格中央。 */
    private void drawInternationalBoard(Graphics2D g2, int rows, int cols) {
        int left = squareX(0);
        int top = squareY(0);
        int size = CELL * Math.min(rows, cols);

        // 木框：外投影 + 渐变木边
        g2.setColor(new Color(40, 26, 12, 100));
        g2.fill(new RoundRectangle2D.Float(left - 16, top - 14, size + 32, size + 34, 16, 16));
        g2.setPaint(new GradientPaint(0, top - 14, new Color(132, 92, 52),
                0, top + size + 14, new Color(70, 45, 24)));
        g2.fill(new RoundRectangle2D.Float(left - 13, top - 13, size + 26, size + 26, 14, 14));

        // 深浅格
        Color light = new Color(244, 226, 194);
        Color dark = new Color(158, 114, 72);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                g2.setColor(((r + c) & 1) == 0 ? light : dark);
                g2.fillRect(left + c * CELL, top + r * CELL, CELL, CELL);
            }
        }

        // 叠一层木纹（低透明度），让纯色格子也有材质
        Shape oldClip = g2.getClip();
        Composite oldComposite = g2.getComposite();
        g2.clipRect(left, top, size, size);
        if (background != null) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f));
            Skin.drawCover(g2, background, getWidth(), getHeight());
        }
        g2.setComposite(oldComposite);
        g2.setClip(oldClip);

        // 很浅的格线，仅用于收边
        g2.setColor(new Color(70, 46, 24, 55));
        g2.setStroke(new BasicStroke(1f));
        for (int i = 0; i <= Math.min(rows, cols); i++) {
            g2.drawLine(left + i * CELL, top, left + i * CELL, top + size);
            g2.drawLine(left, top + i * CELL, left + size, top + i * CELL);
        }

        g2.setColor(new Color(46, 30, 16));
        g2.setStroke(new BasicStroke(3f));
        g2.drawRect(left - 1, top - 1, size + 2, size + 2);
        g2.setColor(new Color(255, 246, 226, 80));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRect(left + 3, top + 3, size - 6, size - 6);
    }

    private void drawGrid(Graphics2D g2, int rows, int cols, int right, int bottom) {
        boolean xiangqi = game.variant() == ChessVariant.XIANGQI;
        int riverTop = MARGIN + CELL * 4;
        int riverBottom = MARGIN + CELL * 5;

        // 棋盘外框：外侧柔光阴影 + 内侧高光，让木盘从背景中“浮”起来
        g2.setColor(new Color(60, 40, 20, 50));
        g2.setStroke(new BasicStroke(5f));
        g2.drawRect(MARGIN - 5, MARGIN - 5, right - MARGIN + 10, bottom - MARGIN + 10);
        g2.setColor(new Color(255, 250, 235, 50));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRect(MARGIN + 1, MARGIN + 1, right - MARGIN - 2, bottom - MARGIN - 2);

        g2.setColor(new Color(78, 56, 32));
        g2.setStroke(new BasicStroke(1.5f));
        for (int r = 0; r < rows; r++) {
            int y = MARGIN + CELL * r;
            g2.drawLine(MARGIN, y, right, y);
        }
        for (int c = 0; c < cols; c++) {
            int x = MARGIN + CELL * c;
            if (xiangqi && c > 0 && c < cols - 1) {
                // 楚河汉界处竖线中断，符合真实棋盘
                g2.drawLine(x, MARGIN, x, riverTop);
                g2.drawLine(x, riverBottom, x, bottom);
            } else {
                g2.drawLine(x, MARGIN, x, bottom);
            }
        }
        g2.setStroke(new BasicStroke(2.6f));
        g2.drawRect(MARGIN, MARGIN, right - MARGIN, bottom - MARGIN);
    }

    /** 中国象棋：楚河汉界文字 + 双方九宫斜线。 */
    private void drawXiangqiExtras(Graphics2D g2) {
        int riverTop = MARGIN + CELL * 4;
        int riverBottom = MARGIN + CELL * 5;
        // 河界薄雾：中间略亮、两端透明，让“河”有空间感
        g2.setPaint(new java.awt.GradientPaint(MARGIN, 0, new Color(255, 251, 238, 6),
                (MARGIN + MARGIN + CELL * 8) / 2f, 0, new Color(255, 251, 238, 44)));
        g2.fillRect(MARGIN, riverTop, CELL * 8, riverBottom - riverTop);

        int riverY = riverTop + CELL / 2 + 9;
        g2.setFont(Skin.pieceFont(Font.BOLD, 25));
        g2.setColor(new Color(112, 78, 40));
        g2.drawString("楚  河", MARGIN + CELL, riverY); // i18n-ignore: 象棋盘面固定字样
        g2.drawString("汉  界", MARGIN + CELL * 5, riverY); // i18n-ignore: 象棋盘面固定字样

        g2.setColor(new Color(78, 56, 32));
        g2.setStroke(new BasicStroke(1.4f));
        drawPalace(g2, 0, 3, 2, 5); // 黑方九宫
        drawPalace(g2, 7, 3, 9, 5); // 红方九宫
    }

    private void drawPalace(Graphics2D g2, int topRow, int leftCol, int bottomRow, int rightCol) {
        int x1 = MARGIN + CELL * leftCol;
        int x2 = MARGIN + CELL * rightCol;
        int y1 = MARGIN + CELL * topRow;
        int y2 = MARGIN + CELL * bottomRow;
        g2.drawLine(x1, y1, x2, y2);
        g2.drawLine(x2, y1, x1, y2);
    }

    /** 方格盘的坐标：字母在下方格子中央，数字在左侧格子中央。 */
    private void drawChessCoordinates(Graphics2D g2, int rows, int cols) {
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g2.setColor(new Color(90, 66, 40));
        FontMetrics fm = g2.getFontMetrics();
        for (int c = 0; c < cols; c++) {
            String label = String.valueOf((char) ('a' + c));
            g2.drawString(label, squareX(c) + (CELL - fm.stringWidth(label)) / 2,
                    squareY(rows) + 28);
        }
        for (int r = 0; r < rows; r++) {
            String label = String.valueOf(rows - r);
            g2.drawString(label, MARGIN - 16 - fm.stringWidth(label),
                    squareY(r) + CELL / 2 + 4);
        }
    }

    private void drawLastMove(Graphics2D g2) {
        List<ChessGame.MoveRecord> history = game.history();
        if (history.isEmpty()) return;
        ChessMove last = history.get(history.size() - 1).move();
        if (squareBoard()) {
            g2.setColor(new Color(245, 199, 84, 95));
            g2.fillRect(squareX(last.from().col()), squareY(last.from().row()), CELL, CELL);
            g2.fillRect(squareX(last.to().col()), squareY(last.to().row()), CELL, CELL);
            g2.setColor(new Color(210, 146, 38, 210));
            g2.setStroke(new BasicStroke(2.4f));
            g2.drawRect(squareX(last.to().col()) + 1, squareY(last.to().row()) + 1,
                    CELL - 2, CELL - 2);
            return;
        }
        Point to = last.to();
        int x = centerX(to.col());
        int y = centerY(to.row());
        g2.setColor(new Color(220, 60, 60));
        g2.setStroke(new BasicStroke(2.2f));
        g2.drawOval(x - CELL / 2 + 4, y - CELL / 2 + 4, CELL - 8, CELL - 8);
    }

    private void drawSelection(Graphics2D g2) {
        if (selected == null) return;
        if (squareBoard()) {
            int sx = squareX(selected.col());
            int sy = squareY(selected.row());
            g2.setColor(new Color(40, 130, 220, 46));
            g2.fillRect(sx, sy, CELL, CELL);
            g2.setColor(new Color(28, 112, 204));
            g2.setStroke(new BasicStroke(3f));
            g2.drawRect(sx + 2, sy + 2, CELL - 4, CELL - 4);

            for (ChessMove m : selectedMoves) {
                int tx = centerX(m.to().col());
                int ty = centerY(m.to().row());
                boolean capture = game.board().get(m.to().row(), m.to().col()) != null;
                if (capture) {
                    g2.setColor(new Color(206, 70, 52, 220));
                    g2.setStroke(new BasicStroke(3f));
                    int inset = 6;
                    g2.drawOval(squareX(m.to().col()) + inset, squareY(m.to().row()) + inset,
                            CELL - inset * 2, CELL - inset * 2);
                } else {
                    g2.setColor(new Color(30, 150, 84, 190));
                    g2.fillOval(tx - 7, ty - 7, 14, 14);
                }
            }
            return;
        }

        int x = centerX(selected.col());
        int y = centerY(selected.row());
        g2.setColor(new Color(40, 130, 220));
        g2.setStroke(new BasicStroke(3f));
        g2.drawRect(x - CELL / 2 + 3, y - CELL / 2 + 3, CELL - 6, CELL - 6);
        // 合法落点
        g2.setColor(new Color(30, 160, 90, 150));
        for (ChessMove m : selectedMoves) {
            int tx = centerX(m.to().col());
            int ty = centerY(m.to().row());
            boolean capture = game.board().get(m.to().row(), m.to().col()) != null;
            if (capture) {
                g2.setStroke(new BasicStroke(3f));
                g2.drawOval(tx - CELL / 2 + 5, ty - CELL / 2 + 5, CELL - 10, CELL - 10);
            } else {
                g2.fillOval(tx - 6, ty - 6, 12, 12);
            }
        }
    }

    private void drawPieces(Graphics2D g2) {
        PieceBoard b = game.board();
        int radius = CELL / 2 - 5;
        boolean useImages = game.variant() == ChessVariant.INTERNATIONAL
                && com.example.gosim.chess.ChessPieceImages.available();
        for (int r = 0; r < b.rows(); r++) {
            for (int c = 0; c < b.cols(); c++) {
                Piece p = b.get(r, c);
                if (p == null) continue;
                int x = centerX(c);
                int y = centerY(r);
                if (useImages) {
                    drawPieceImage(g2, p, x, y);
                } else {
                    // 中国象棋（或贴图缺失时降级）：象牙圆子 + 双圈 + 楷体字
                    drawXiangqiPiece(g2, p, x, y);
                }
            }
        }
    }

    /** 缩放后的棋子贴图缓存（CELL 固定，按 色+兵种 缓存一次即可）。 */
    private final java.util.Map<String, java.awt.image.BufferedImage> scaledCache = new java.util.HashMap<>();

    /** 按比例把贴图缩放至格子大小并居中绘制（缩放/描边结果缓存，避免每帧重复计算）。 */
    private void drawPieceImage(Graphics2D g2, Piece p, int cx, int cy) {
        String key = (p.color() == PieceColor.RED ? "w" : "b") + p.kind().letter();
        java.awt.image.BufferedImage scaled = scaledCache.get(key);
        if (scaled == null) {
            java.awt.image.BufferedImage img = com.example.gosim.chess.ChessPieceImages.get(p.color(), p.kind());
            if (img == null) return;
            // 统一比例：以最高的棋子（王）为基准，兵/车/马自然矮一截；
            // 再限制宽度，避免马/后这类宽棋子在窄格里溢出
            int box = squareBoard() ? CELL - 5 : CELL - 10;
            double unit = com.example.gosim.chess.ChessPieceImages.unitHeight();
            double scale = Math.min(box / unit, box / (double) img.getWidth());
            int targetW = Math.max(8, (int) Math.round(img.getWidth() * scale));
            int targetH = Math.max(8, (int) Math.round(img.getHeight() * scale));
            // 面积平均缩放：双三次会在透明边缘产生过冲（白点），箱式滤波不会
            scaled = scaleDown(img, targetW, targetH);
            scaledCache.put(key, scaled);
        }
        int dx = cx - scaled.getWidth() / 2;
        int dy = cy - scaled.getHeight() / 2 + (squareBoard() ? 0 : 1);
        // 落地阴影：让棋子站在棋盘上而不是浮着
        g2.setColor(new Color(35, 22, 10, 48));
        g2.fillOval(dx + scaled.getWidth() / 4, dy + scaled.getHeight() - 6,
                Math.max(10, scaled.getWidth() / 2), 6);
        // 只保留柔和投影，不做硬描边：黑白棋子都保持贴图本身的木质感
        g2.drawImage(scaled, dx, dy, null);
    }

    /** 面积平均缩小：按覆盖率对预乘颜色取均值，边缘不会过冲出白点。 */
    private static java.awt.image.BufferedImage scaleDown(java.awt.image.BufferedImage src, int tw, int th) {
        int sw = src.getWidth();
        int sh = src.getHeight();
        int[] pixels = src.getRGB(0, 0, sw, sh, null, 0, sw);
        int[] out = new int[tw * th];
        for (int ty = 0; ty < th; ty++) {
            int y0 = ty * sh / th;
            int y1 = Math.max(y0 + 1, (ty + 1) * sh / th);
            for (int tx = 0; tx < tw; tx++) {
                int x0 = tx * sw / tw;
                int x1 = Math.max(x0 + 1, (tx + 1) * sw / tw);
                long r = 0, g = 0, b = 0, alphaSum = 0;
                int count = 0;
                for (int y = y0; y < y1; y++) {
                    int row = y * sw;
                    for (int x = x0; x < x1; x++) {
                        int argb = pixels[row + x];
                        int a = (argb >>> 24) & 0xFF;
                        r += ((argb >> 16) & 0xFF) * (long) a;
                        g += ((argb >> 8) & 0xFF) * (long) a;
                        b += (argb & 0xFF) * (long) a;
                        alphaSum += a;
                        count++;
                    }
                }
                if (alphaSum == 0 || count == 0) {
                    out[ty * tw + tx] = 0;
                } else {
                    int a = (int) (alphaSum / count);
                    int cr = (int) (r / alphaSum);
                    int cg = (int) (g / alphaSum);
                    int cb = (int) (b / alphaSum);
                    out[ty * tw + tx] = (a << 24) | (cr << 16) | (cg << 8) | cb;
                }
            }
        }
        java.awt.image.BufferedImage result = new java.awt.image.BufferedImage(tw, th,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        result.setRGB(0, 0, tw, th, out, 0, tw);
        return result;
    }

    /** 中国象棋棋子：象牙底、双圈、楷体字、投影与高光。 */
    private void drawXiangqiPiece(Graphics2D g2, Piece p, int x, int y) {
        int radius = CELL / 2 - 4;
        int d = radius * 2;
        int left = x - radius;
        int top = y - radius;
        Skin.shadowOval(g2, left + 2, top + 3, d, d, 3, 62);
        g2.setPaint(Skin.sphere(x, y, radius,
                new Color(255, 253, 246), new Color(246, 233, 208), new Color(203, 183, 149)));
        g2.fillOval(left, top, d, d);

        Color ink = p.color() == PieceColor.RED ? RED_PIECE : DARK_PIECE;
        g2.setColor(Skin.alpha(ink, 70));
        g2.setStroke(new BasicStroke(1.2f));
        g2.drawOval(left, top, d, d);
        g2.setColor(ink);
        g2.setStroke(new BasicStroke(2.1f));
        g2.drawOval(left + 3, top + 3, d - 6, d - 6);
        g2.setColor(Skin.alpha(ink, 140));
        g2.setStroke(new BasicStroke(1f));
        g2.drawOval(left + 6, top + 6, d - 12, d - 12);
        Skin.gloss(g2, x, y, radius, 75);

        String text = p.display();
        g2.setFont(Skin.pieceFont(Font.BOLD, 21));
        FontMetrics fm = g2.getFontMetrics();
        int tx = x - fm.stringWidth(text) / 2;
        int ty = y + (fm.getAscent() - fm.getDescent()) / 2;
        g2.setColor(new Color(255, 255, 255, 140));
        g2.drawString(text, tx + 1, ty + 1);
        g2.setColor(ink);
        g2.drawString(text, tx, ty);
    }
}
