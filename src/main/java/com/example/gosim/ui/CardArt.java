package com.example.gosim.ui;

import com.example.gosim.poker.Card;
import com.example.gosim.poker.Suit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 牌面绘制：角标 + 中央点数排列 / 花牌 / 王牌，牌背为深蓝菱格。
 * <p>扑克牌桌与接龙桌面共用这一套画法，牌的大小由调用方给定，
 * 因此同一张牌既能画成 74×104 的手牌，也能画成接龙里的小牌。</p>
 */
final class CardArt {

    private CardArt() {
    }

    /**
     * 画一张牌。
     *
     * @param cw          牌宽
     * @param ch          牌高
     * @param y           牌顶的纵向位置（选中抬起的牌传更小的 y）
     * @param highlighted 是否高亮（金边加粗）
     */
    static void paint(Graphics2D g2, Card card, boolean hidden, int cw, int ch, int y, boolean highlighted) {
        int arc = Math.max(5, cw / 9);
        Skin.shadowRect(g2, 2, y + 3, cw - 4, ch - 3, 2, highlighted ? 95 : 70);
        if (hidden) {
            paintBack(g2, cw, ch, y, arc);
            return;
        }
        // 牌面：自上而下极淡的纸色渐变
        g2.setPaint(new GradientPaint(0, y, Color.WHITE, 0, y + ch, new Color(247, 244, 236)));
        g2.fill(new RoundRectangle2D.Float(1, y + 1, cw - 2, ch - 2, arc, arc));
        g2.setColor(highlighted ? new Color(226, 168, 60) : new Color(176, 166, 146));
        g2.setStroke(new BasicStroke(highlighted ? 2.2f : 1f));
        g2.draw(new RoundRectangle2D.Float(1, y + 1, cw - 2, ch - 2, arc, arc));
        // 内框细线：真牌常见的一圈浅印
        g2.setColor(new Color(206, 198, 182, 140));
        g2.setStroke(new BasicStroke(0.8f));
        g2.draw(new RoundRectangle2D.Float(3.5f, y + 3.5f, cw - 7, ch - 7, arc * 0.8f, arc * 0.8f));

        Color ink = (card.suit() == Suit.HEARTS || card.suit() == Suit.DIAMONDS)
                ? new Color(190, 34, 38) : new Color(26, 26, 32);
        String rank = card.rank().label();
        String suit = card.suit().symbol();

        if (card.isJoker()) {
            paintJoker(g2, card, cw, ch, y, ink);
            return;
        }

        // 角标（左上 + 右下旋转 180°）
        paintCorner(g2, rank, suit, ink, cw, 6, y + 5);
        Graphics2D mirrored = (Graphics2D) g2.create();
        try {
            mirrored.translate(cw, y + ch);
            mirrored.rotate(Math.PI);
            paintCorner(mirrored, rank, suit, ink, cw, 6, 5);
        } finally {
            mirrored.dispose();
        }

        // 中央图案
        int cx = cw / 2;
        int top = y + (int) (ch * 0.19);
        int bottom = y + (int) (ch * 0.79);
        int left = (int) (cw * 0.34);
        int right = cw - (int) (cw * 0.34);
        int kind = card.rank().value();
        if (kind >= 11 && kind <= 13) {
            paintFace(g2, rank, suit, ink, cw, ch, y, arc);
        } else if (kind == 14) {
            g2.setColor(ink);
            g2.setFont(new Font(Font.SERIF, Font.PLAIN, (int) (ch * 0.34)));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(suit, cx - fm.stringWidth(suit) / 2, y + ch / 2 + fm.getAscent() / 3);
        } else {
            paintPips(g2, kind, suit, ink, cw, left, right, top, bottom);
        }
    }

    /** 左上角点数与花色；右下角的镜像版用同一套坐标。 */
    private static void paintCorner(Graphics2D g2, String rank, String suit, Color ink, int cw, int x, int y) {
        g2.setColor(ink);
        int rankSize = Math.max(7, (int) (cw * (rank.length() > 1 ? 0.19 : 0.22)));
        g2.setFont(Skin.font(Font.BOLD, rank.length() > 1 ? rankSize - 3 : rankSize));
        g2.drawString(rank, x, y + rankSize);
        g2.setFont(new Font(Font.SERIF, Font.PLAIN, Math.max(6, (int) (cw * 0.18))));
        g2.drawString(suit, x, y + rankSize + (int) (cw * 0.19));
    }

    /** 2-10 的中央点数：两列均分，奇数补中央点。 */
    private static void paintPips(Graphics2D g2, int count, String suit, Color ink, int cw,
                                  int left, int right, int top, int bottom) {
        g2.setColor(ink);
        int rows0 = (count == 2 || count == 3) ? count : (count + 1) / 2;
        int size = Math.max(6, Math.min((int) (cw * 0.19),
                (int) ((bottom - top) / (float) rows0 * 1.08f)));
        g2.setFont(new Font(Font.SERIF, Font.PLAIN, size));
        FontMetrics fm = g2.getFontMetrics();
        int sw = fm.stringWidth(suit);
        int centre = (left + right) / 2;

        if (count == 2 || count == 3) {
            // 2/3 竖排更接近真牌
            int rows = count;
            for (int i = 0; i < rows; i++) {
                int y = top + (int) ((bottom - top) * (i + 0.5) / rows);
                g2.drawString(suit, centre - sw / 2, y + fm.getAscent() / 3);
            }
            return;
        }
        int rows = (count + 1) / 2;
        boolean oddCentre = count % 2 == 1;
        for (int i = 0; i < rows; i++) {
            int y = top + (int) ((bottom - top) * (i + 0.5) / rows);
            if (oddCentre && i == rows - 1) {
                g2.drawString(suit, centre - sw / 2, y + fm.getAscent() / 3);
            } else {
                g2.drawString(suit, left - sw / 2, y + fm.getAscent() / 3);
                g2.drawString(suit, right - sw / 2, y + fm.getAscent() / 3);
            }
        }
    }

    /** J/Q/K：内框 + 大字母 + 角花。 */
    private static void paintFace(Graphics2D g2, String rank, String suit, Color ink,
                                  int cw, int ch, int y, int arc) {
        int pad = (int) (cw * 0.17);
        g2.setColor(new Color(ink.getRed(), ink.getGreen(), ink.getBlue(), 60));
        g2.setStroke(new BasicStroke(1f));
        g2.draw(new RoundRectangle2D.Float(pad, y + pad, cw - pad * 2, ch - pad * 2,
                arc * 0.7f, arc * 0.7f));

        g2.setColor(new Color(238, 232, 218, 200));
        g2.fill(new RoundRectangle2D.Float(pad + 1, y + pad + 1, cw - pad * 2 - 2, ch - pad * 2 - 2,
                arc * 0.7f, arc * 0.7f));

        g2.setColor(ink);
        g2.setFont(Skin.font(Font.BOLD, (int) (cw * 0.32)));
        FontMetrics fm = g2.getFontMetrics();
        int cx = cw / 2;
        g2.drawString(rank, cx - fm.stringWidth(rank) / 2, y + ch / 2 + fm.getAscent() / 3);

        g2.setFont(new Font(Font.SERIF, Font.PLAIN, Math.max(7, (int) (cw * 0.19))));
        FontMetrics sm = g2.getFontMetrics();
        g2.drawString(suit, cx - sm.stringWidth(suit) / 2, y + (int) (ch * 0.27));
        g2.drawString(suit, cx - sm.stringWidth(suit) / 2, y + (int) (ch * 0.78));
    }

    /** 大小王：星标 + 名称（放不下就只留星标）。 */
    private static void paintJoker(Graphics2D g2, Card card, int cw, int ch, int y, Color ink) {
        g2.setColor(new Color(180, 60, 40));
        String star = "★";
        g2.setFont(new Font(Font.SERIF, Font.PLAIN, (int) (cw * 0.34)));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(star, (cw - fm.stringWidth(star)) / 2, y + (int) (ch * 0.42));

        String label = card.rank().label();
        g2.setFont(Skin.font(Font.BOLD, Math.max(7, (int) (cw * 0.17))));
        fm = g2.getFontMetrics();
        if (fm.stringWidth(label) <= cw - 6) {
            g2.drawString(label, (cw - fm.stringWidth(label)) / 2, y + (int) (ch * 0.78));
        }
    }

    /** 牌背：深蓝菱格 + 内金框 + 中央菱形。 */
    private static void paintBack(Graphics2D g2, int cw, int ch, int y, int arc) {
        g2.setPaint(new GradientPaint(0, y, new Color(54, 84, 138), 0, y + ch, new Color(24, 40, 78)));
        g2.fill(new RoundRectangle2D.Float(1, y + 1, cw - 2, ch - 2, arc, arc));

        java.awt.Shape old = g2.getClip();
        g2.clip(new RoundRectangle2D.Float(1, y + 1, cw - 2, ch - 2, arc, arc));
        g2.setColor(new Color(255, 255, 255, 26));
        g2.setStroke(new BasicStroke(1f));
        int step = Math.max(6, cw / 8);
        for (int x = -ch; x < cw + ch; x += step) {
            g2.drawLine(x, y, x + ch, y + ch);
            g2.drawLine(x, y + ch, x + ch, y);
        }
        g2.setClip(old);

        g2.setColor(new Color(214, 186, 128, 190));
        g2.setStroke(new BasicStroke(1.4f));
        g2.draw(new RoundRectangle2D.Float(4, y + 4, cw - 8, ch - 8, arc * 0.7f, arc * 0.7f));

        // 中央菱形
        Path2D diamond = new Path2D.Float();
        float cx = cw / 2f;
        float cy = y + ch / 2f;
        float r = Math.min(cw, ch) * 0.16f;
        diamond.moveTo(cx, cy - r);
        diamond.lineTo(cx + r * 0.72f, cy);
        diamond.lineTo(cx, cy + r);
        diamond.lineTo(cx - r * 0.72f, cy);
        diamond.closePath();
        g2.setColor(new Color(226, 198, 142, 150));
        g2.setStroke(new BasicStroke(1.2f));
        g2.draw(diamond);
    }
}
