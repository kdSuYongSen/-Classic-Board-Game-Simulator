package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.core.Game;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/**
 * 棋盘绘制与交互面板。
 * <p>自身跟随视口尺寸并等比缩放棋格（19 路也能整盘可见），横向/纵向分别居中，不依赖外层滚动条。</p>
 */
public final class BoardPanel extends JPanel implements Scrollable {

    private static final Color BOARD_COLOR = new Color(224, 187, 128);
    private static final Color LINE_COLOR = new Color(70, 50, 30);
    private static final Color HIGHLIGHT = new Color(220, 60, 60);
    private static final int MARGIN_PREF = 34;
    private static final int CELL_PREF = 42;
    private static final int CELL_MAX = 42;
    private static final int CELL_MIN = 10;

    /** 当前实际使用的格距与横向/纵向边距（随面板尺寸与棋盘路数变化）。 */
    private int cell = CELL_PREF;
    private int marginX = MARGIN_PREF;
    private int marginY = MARGIN_PREF;

    private Game game;
    private final Runnable onChange;

    /** 联机时用来拦住「不是自己的回合」的点击；默认永远放行。 */
    private java.util.function.BooleanSupplier moveGate = () -> true;
    /** 本地走出合法一手后的回调（联机时用于广播）。 */
    private java.util.function.BiConsumer<Integer, Integer> localMoveHook;
    private final Runnable onIllegalMove;
    private final Runnable onDeleteResult;
    private final BufferedImage background;

    public BoardPanel(Game game, Runnable onChange, Runnable onIllegalMove, Runnable onDeleteResult) {
        this.game = game;
        this.onChange = onChange;
        this.onIllegalMove = onIllegalMove;
        this.onDeleteResult = onDeleteResult;
        this.background = BoardBackground.load();
        setBackground(BOARD_COLOR);
        setPreferredSize(preferredSizeFor(game.board().size()));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                handleClick(e);
            }
        });
    }

    public void setGame(Game game) {
        this.game = game;
        setPreferredSize(preferredSizeFor(game.board().size()));
        revalidate();
        repaint();
    }

    /** 视口比棋盘大时撑满视口，保证棋盘在可用区域内居中（而不是缩在左上角）。 */
    @Override
    public Dimension getPreferredSize() {
        Dimension d = super.getPreferredSize();
        Container parent = getParent();
        if (parent instanceof JViewport viewport) {
            return new Dimension(Math.max(d.width, viewport.getWidth()),
                    Math.max(d.height, viewport.getHeight()));
        }
        return d;
    }

    private static Dimension preferredSizeFor(int size) {
        int side = MARGIN_PREF * 2 + CELL_PREF * (size - 1);
        return new Dimension(side, side);
    }

    /** 按当前面板尺寸算格距：优先 42px，放不下时缩小；棋盘横向/纵向分别居中。 */
    private void updateMetrics() {
        int size = game.board().size();
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || size < 2) {
            cell = CELL_PREF;
            marginX = MARGIN_PREF;
            marginY = MARGIN_PREF;
            return;
        }
        int side = Math.min(w, h);
        int c = (side - MARGIN_PREF * 2) / (size - 1);
        cell = Math.min(CELL_MAX, Math.max(CELL_MIN, c));
        int boardSide = cell * (size - 1);
        marginX = Math.max(12, (w - boardSide) / 2);
        marginY = Math.max(12, (h - boardSide) / 2);
    }

    private void handleClick(MouseEvent e) {
        updateMetrics();
        int size = game.board().size();
        int px = e.getX(), py = e.getY();

        // 判定区取「半格」：比棋子贴图（cell-4）略大一点，点击更容易命中。
        // 半格正好让相邻两点的判定区在中线相接——不会重叠，
        // 也不会留下「点了没反应」的死区：中线上的点归更近的那一侧。
        List<HitTest.Target> points = new ArrayList<>(size * size);
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                points.add(HitTest.circle(marginX + c * cell, marginY + r * cell,
                        cell / 2.0, r * size + c));
            }
        }
        HitTest.Target hit = HitTest.pick(px, py, points, cell / 2.0);
        if (hit == null) {
            return;
        }
        int index = (Integer) hit.id;
        int row = index / size;
        int col = index % size;

        if (SwingUtilities.isRightMouseButton(e)) {
            handleRightClick(row, col);
        } else if (SwingUtilities.isLeftMouseButton(e)) {
            handleLeftClick(row, col);
        }
    }

    private void handleLeftClick(int row, int col) {
        if (game.playMode() == PlayMode.SPECTATE) {
            onIllegalMove.run();
            return;
        }
        if (!game.allowsHumanMove()) {
            onIllegalMove.run();
            return;
        }
        if (!moveGate.getAsBoolean()) {
            onIllegalMove.run();
            return;
        }
        Game.PlayResult result = game.play(row, col);
        if (!result.ok()) {
            onIllegalMove.run();
        } else {
            SoundController.get().play(result.captured() > 0 ? SoundEffect.CAPTURE : SoundEffect.STONE);
            if (localMoveHook != null) {
                localMoveHook.accept(row, col);
            }
        }
        onChange.run();
        repaint();
    }

    /** 设置落子闸门：返回 false 时这次点击不生效（联机等待对方回合）。 */
    public void setMoveGate(java.util.function.BooleanSupplier gate) {
        this.moveGate = gate == null ? () -> true : gate;
    }

    /** 设置本地成功落子的回调，联机时用来把这一手发给对方。 */
    public void setLocalMoveHook(java.util.function.BiConsumer<Integer, Integer> hook) {
        this.localMoveHook = hook;
    }

    private void handleRightClick(int row, int col) {
        if (game.playMode() != PlayMode.SINGLE) {
            onIllegalMove.run();
            return;
        }
        Game.PlayResult result = game.removeStone(row, col);
        if (!result.ok()) {
            onDeleteResult.run();
        }
        onChange.run();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            Skin.quality(g2);
            updateMetrics();
            int size = game.board().size();
            int lastX = marginX + cell * (size - 1);
            int lastY = marginY + cell * (size - 1);

            // 预留背景 PNG：加载成功则铺满面板，失败时 super.paintComponent 的纯色兜底
            BoardBackground.draw(g2, background, getWidth(), getHeight());

            g2.setColor(LINE_COLOR);
            g2.setStroke(new BasicStroke(1.4f));
            for (int i = 0; i < size; i++) {
                int px = marginX + i * cell;
                int py = marginY + i * cell;
                g2.drawLine(marginX, py, lastX, py);
                g2.drawLine(px, marginY, px, lastY);
            }
            g2.setStroke(new BasicStroke(2.2f));
            g2.drawRect(marginX, marginY, lastX - marginX, lastY - marginY);

            drawStarPoints(g2, size);
            drawCoordinates(g2, size);

            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    Stone stone = game.board().get(r, c);
                    if (stone != Stone.EMPTY) {
                        drawStone(g2, marginX + c * cell, marginY + r * cell, stone);
                    }
                }
            }

            Point lastMove = game.lastMove();
            if (lastMove != null) {
                int x = marginX + lastMove.col() * cell;
                int y = marginY + lastMove.row() * cell;
                g2.setColor(HIGHLIGHT);
                g2.setStroke(new BasicStroke(2.0f));
                g2.drawOval(x - 7, y - 7, 14, 14);
            }
        } finally {
            g2.dispose();
        }
    }

    private void drawStarPoints(Graphics2D g2, int size) {
        int[] stars = size >= 17 ? new int[]{3, 9, 15}
                : size >= 13 ? new int[]{3, size / 2, size - 4}
                : new int[]{2, size / 2, size - 3};
        g2.setColor(LINE_COLOR);
        for (int r : stars) {
            for (int c : stars) {
                if (r < size && c < size) {
                    int x = marginX + c * cell;
                    int y = marginY + r * cell;
                    g2.fillOval(x - 3, y - 3, 6, 6);
                }
            }
        }
    }

    private void drawCoordinates(Graphics2D g2, int size) {
        g2.setColor(LINE_COLOR);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        for (int i = 0; i < size; i++) {
            String col = String.valueOf((char) ('A' + i));
            String row = String.valueOf(i + 1);
            int x = marginX + i * cell;
            int y = marginY + i * cell;
            g2.drawString(col, x - 3, marginY - 12);
            g2.drawString(row, marginX - 24, y + 4);
        }
    }

    private void drawStone(Graphics2D g2, int x, int y, Stone stone) {
        int d = Math.max(8, cell - 4);
        int left = x - d / 2;
        int top = y - d / 2;
        // 投影：右下偏移，做出棋子厚度
        g2.setColor(new Color(60, 40, 20, 62));
        g2.fillOval(left + Math.max(1, cell / 18), top + Math.max(2, cell / 14), d, d);
        if (stone == Stone.BLACK) {
            g2.setPaint(Skin.sphere(x, y, d / 2f,
                    new Color(82, 86, 94), new Color(30, 32, 37), new Color(4, 4, 6)));
        } else {
            g2.setPaint(Skin.sphere(x, y, d / 2f,
                    new Color(255, 255, 255), new Color(242, 239, 231), new Color(198, 192, 180)));
        }
        g2.fillOval(left, top, d, d);
        g2.setColor(stone == Stone.BLACK ? new Color(0, 0, 0, 110) : new Color(120, 110, 95, 120));
        g2.setStroke(new BasicStroke(Math.max(1f, cell / 30f)));
        g2.drawOval(left, top, d, d);
        Skin.gloss(g2, x, y, d / 2f, stone == Stone.BLACK ? 90 : 130);
    }

    // ---------------------------------------------------------- Scrollable：跟随视口大小，整盘缩放

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 16;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 120;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return true;
    }
}
