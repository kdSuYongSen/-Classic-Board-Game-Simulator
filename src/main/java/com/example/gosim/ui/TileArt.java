package com.example.gosim.ui;

import com.example.gosim.mahjong.Tile;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 麻将牌面绘制：按官方标准图案画万/筒/条/字，不依赖任何贴图。
 * <p>万子上汉字数字、下「萬」；筒子是蓝白红三环圆点；条子是一索画鸟、
 * 其余画竹节；字牌东南西北用蓝黑、中红、发绿、白板画蓝框。
 * 所有尺寸都按牌宽等比缩放，因此手牌（大）和牌河（小）共用同一套画法。</p>
 */
final class TileArt {

    static final Color FACE = new Color(250, 246, 232);
    static final Color EDGE = new Color(188, 172, 142);
    static final Color BACK = new Color(28, 76, 108);
    static final Color WAN = new Color(172, 44, 44);
    static final Color TONG = new Color(36, 74, 146);
    static final Color TIAO = new Color(26, 106, 58);
    static final Color INK = new Color(28, 38, 66);

    private static final String[] WAN_NUMERALS =
            {"一", "二", "三", "四", "五", "六", "七", "八", "九"};

    private TileArt() {
    }

    /**
     * 画一张牌。
     *
     * @param hidden 画牌背
     * @param highlighted 选中时向上抬起
     */
    static void paint(Graphics2D g2, Tile tile, int x, int y,
                      int w, int h, boolean hidden, boolean highlighted) {
        Graphics2D g = (Graphics2D) g2.create();
        try {
            int top = highlighted ? y - Math.max(4, h / 9) : y;
            g.setColor(new Color(0, 0, 0, 55));
            g.fill(new RoundRectangle2D.Float(x + 1, top + 2, w, h, w * 0.18f, w * 0.18f));
            if (hidden) {
                g.setPaint(new GradientPaint(x, top, BACK, x, top + h, BACK.darker()));
                g.fill(new RoundRectangle2D.Float(x, top, w, h, w * 0.18f, w * 0.18f));
                g.setColor(new Color(255, 255, 255, 38));
                g.setStroke(new BasicStroke(1f));
                for (int i = -h; i < w; i += 7) {
                    g.drawLine(x + Math.max(0, i), top + Math.max(0, -i),
                            x + Math.min(w, i + h), top + Math.min(h, w - i));
                }
                return;
            }
            g.setPaint(new GradientPaint(x, top, FACE, x, top + h, FACE.darker()));
            g.fill(new RoundRectangle2D.Float(x, top, w, h, w * 0.18f, w * 0.18f));
            g.setColor(EDGE);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(x + 0.5f, top + 0.5f, w - 1, h - 1,
                    w * 0.18f, w * 0.18f));
            switch (tile.suit()) {
                case WAN -> paintWan(g, tile.rank(), x, top, w, h);
                case TONG -> paintTong(g, tile.rank(), x, top, w, h);
                case TIAO -> paintTiao(g, tile.rank(), x, top, w, h);
                default -> paintHonor(g, tile, x, top, w, h);
            }
        } finally {
            g.dispose();
        }
    }

    /** 万子：上汉字数字、下「萬」。 */
    private static void paintWan(Graphics2D g, int rank, int x, int y, int w, int h) {
        int cx = x + w / 2;
        g.setFont(Skin.font(Font.BOLD, Math.max(7, (int) (w * 0.36))));
        g.setColor(INK);
        drawCentered(g, WAN_NUMERALS[rank - 1], cx, y + (int) (h * 0.38));
        g.setFont(Skin.font(Font.BOLD, Math.max(9, (int) (w * 0.50))));
        g.setColor(WAN);
        drawCentered(g, "萬", cx, y + (int) (h * 0.80));
    }

    /** 筒子：蓝白红三环圆点。 */
    private static void paintTong(Graphics2D g, int rank, int x, int y, int w, int h) {
        double[][] points = pipLayout(rank);
        float r = (float) (Math.min(w, h) * (rank == 1 ? 0.27 : rank >= 7 ? 0.095 : 0.115));
        for (double[] point : points) {
            float cx = x + (float) (point[0] * w);
            float cy = y + (float) (point[1] * h);
            g.setColor(TONG);
            g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
            g.setColor(FACE);
            g.fill(new Ellipse2D.Float(cx - r * 0.66f, cy - r * 0.66f, 1.32f * r, 1.32f * r));
            g.setColor(rank % 2 == 1 ? WAN : TONG);
            g.fill(new Ellipse2D.Float(cx - r * 0.30f, cy - r * 0.30f, 0.60f * r, 0.60f * r));
        }
    }

    /** 条子：一索画鸟，其余画竹节；五/七/九条中间一点红。 */
    private static void paintTiao(Graphics2D g, int rank, int x, int y, int w, int h) {
        if (rank == 1) {
            paintBird(g, x, y, w, h);
            return;
        }
        double[][] points = pipLayout(rank);
        float bw = Math.max(3f, (float) (w * 0.16));
        float bh = Math.max(7f, (float) (h * 0.22));
        int redIndex = switch (rank) {
            case 5 -> 2;
            case 7 -> 1;
            case 9 -> 4;
            default -> -1;
        };
        for (int i = 0; i < points.length; i++) {
            float cx = x + (float) (points[i][0] * w);
            float cy = y + (float) (points[i][1] * h);
            g.setColor(i == redIndex ? WAN : TIAO);
            g.fill(new RoundRectangle2D.Float(cx - bw / 2, cy - bh / 2, bw, bh,
                    bw * 0.55f, bw * 0.55f));
            g.setColor(new Color(250, 246, 232, 150));
            g.setStroke(new BasicStroke(Math.max(0.7f, bw * 0.10f)));
            g.drawLine((int) (cx - bw / 2 + 1), (int) cy, (int) (cx + bw / 2 - 1), (int) cy);
        }
    }

    /** 一索的鸟：身体、头、嘴、尾、眼。 */
    private static void paintBird(Graphics2D g, int x, int y, int w, int h) {
        float s = Math.min(w, h);
        float cx = x + w / 2f;
        float cy = y + h / 2f;
        g.setColor(TIAO);
        g.fill(new Ellipse2D.Float(cx - s * 0.20f, cy - s * 0.02f, s * 0.36f, s * 0.26f));
        g.fill(new Ellipse2D.Float(cx + s * 0.02f, cy - s * 0.30f, s * 0.22f, s * 0.22f));
        g.fill(new Ellipse2D.Float(cx - s * 0.36f, cy + s * 0.02f, s * 0.24f, s * 0.11f));
        g.setColor(WAN);
        g.fill(new Polygon(
                new int[]{(int) (cx + s * 0.22f), (int) (cx + s * 0.36f), (int) (cx + s * 0.22f)},
                new int[]{(int) (cy - s * 0.28f), (int) (cy - s * 0.21f), (int) (cy - s * 0.14f)},
                3));
        g.setColor(new Color(30, 30, 30));
        g.fill(new Ellipse2D.Float(cx + s * 0.12f, cy - s * 0.26f,
                Math.max(1.5f, s * 0.045f), Math.max(1.5f, s * 0.045f)));
    }

    /** 字牌：东南西北蓝黑，中红，发绿，白板蓝框。 */
    private static void paintHonor(Graphics2D g, Tile tile, int x, int y, int w, int h) {
        if (tile.suit() == Tile.Suit.WHITE) {
            g.setColor(TONG);
            g.setStroke(new BasicStroke(Math.max(1.2f, w * 0.06f)));
            g.draw(new RoundRectangle2D.Float(x + w * 0.24f, y + h * 0.16f,
                    w * 0.52f, h * 0.68f, w * 0.08f, w * 0.08f));
            return;
        }
        String glyph = switch (tile.suit()) {
            case EAST -> "东";
            case SOUTH -> "南";
            case WEST -> "西";
            case NORTH -> "北";
            case RED -> "中";
            case GREEN -> "發";
            default -> "";
        };
        Color color = switch (tile.suit()) {
            case RED -> WAN;
            case GREEN -> TIAO;
            default -> INK;
        };
        g.setFont(Skin.font(Font.BOLD, Math.max(10, (int) (w * 0.54))));
        g.setColor(color);
        drawCentered(g, glyph, x + w / 2, y + (int) (h * 0.68));
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }

    /** 筒/条的归一化落点，按点数给出标准排布。 */
    private static double[][] pipLayout(int rank) {
        return switch (rank) {
            case 2 -> new double[][]{{0.5, 0.30}, {0.5, 0.70}};
            case 3 -> new double[][]{{0.28, 0.24}, {0.5, 0.50}, {0.72, 0.76}};
            case 4 -> new double[][]{{0.32, 0.32}, {0.68, 0.32}, {0.32, 0.68}, {0.68, 0.68}};
            case 5 -> new double[][]{{0.32, 0.26}, {0.68, 0.26}, {0.5, 0.50},
                    {0.32, 0.74}, {0.68, 0.74}};
            case 6 -> new double[][]{{0.32, 0.22}, {0.68, 0.22}, {0.32, 0.50},
                    {0.68, 0.50}, {0.32, 0.78}, {0.68, 0.78}};
            case 7 -> new double[][]{{0.25, 0.16}, {0.5, 0.16}, {0.75, 0.16},
                    {0.32, 0.48}, {0.68, 0.48}, {0.32, 0.78}, {0.68, 0.78}};
            case 8 -> new double[][]{{0.32, 0.14}, {0.68, 0.14}, {0.32, 0.38}, {0.68, 0.38},
                    {0.32, 0.62}, {0.68, 0.62}, {0.32, 0.86}, {0.68, 0.86}};
            case 9 -> new double[][]{{0.25, 0.20}, {0.5, 0.20}, {0.75, 0.20},
                    {0.25, 0.50}, {0.5, 0.50}, {0.75, 0.50},
                    {0.25, 0.80}, {0.5, 0.80}, {0.75, 0.80}};
            default -> new double[][]{{0.5, 0.5}};
        };
    }
}
