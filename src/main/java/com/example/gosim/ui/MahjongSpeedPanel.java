package com.example.gosim.ui;

import com.example.gosim.mahjong.MahjongGame;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

import static com.example.gosim.i18n.I18n.t;

/**
 * 右侧「抢牌手速」榜：四家各自最近一次抢牌用了多少毫秒，最快的一次标金色。
 *
 * <p>数据来自牌局本身（{@link MahjongGame#lastReactionMs(int)}），所以单机、
 * 房主、客人、观战看到的是同一份成绩；没抢过的座位显示「—」。</p>
 */
public final class MahjongSpeedPanel extends JPanel {

    private static final Color BG = new Color(30, 20, 12, 236);
    private static final Color GOLD = new Color(226, 186, 112);
    private static final Color CREAM = new Color(244, 228, 199);
    private static final Color DIM = new Color(178, 158, 130);
    private static final Color TRACK = new Color(70, 52, 34);

    /** 条形长度的参考上限：超过这个毫秒数就画满。 */
    private static final int REFERENCE_MS = 1600;

    private MahjongGame game;
    private int localSeat = MahjongGame.HUMAN;

    public MahjongSpeedPanel() {
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
    }

    /** 刷新数据；game 为 null 时清空。 */
    public void update(MahjongGame game, int localSeat) {
        this.game = game;
        this.localSeat = localSeat;
        repaint();
    }

    public boolean hasData() {
        return game != null;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(340, 24 + MahjongGame.SEATS * 24 + 12);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 12, 12));
            g2.setColor(new Color(186, 140, 74, 180));
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 2, h - 2, 12, 12));

            g2.setFont(Skin.font(Font.BOLD, 12));
            g2.setColor(CREAM);
            g2.drawString(t("mahjong.speed.title"), 12, 18);

            if (game == null) {
                return;
            }
            int fastestSeat = -1;
            int fastest = Integer.MAX_VALUE;
            for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
                int ms = game.lastReactionMs(seat);
                if (ms >= 0 && ms < fastest) {
                    fastest = ms;
                    fastestSeat = seat;
                }
            }
            int rowY = 26;
            for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
                paintRow(g2, seat, rowY, w, seat == fastestSeat);
                rowY += 24;
            }
        } finally {
            g2.dispose();
        }
    }

    private void paintRow(Graphics2D g2, int seat, int y, int width, boolean fastest) {
        int ms = game.lastReactionMs(seat);
        String name = game.player(seat).name();
        if (seat == localSeat) {
            name += t("mahjong.youMark");
        }
        g2.setFont(Skin.font(fastest ? Font.BOLD : Font.PLAIN, 11));
        g2.setColor(fastest ? GOLD : CREAM);
        g2.drawString(name, 12, y + 12);

        // 条形起点固定在 96px，避免四个名字长短不一导致条形参差
        int barX = 96;
        int barW = Math.max(40, width - barX - 62);
        g2.setColor(TRACK);
        g2.fill(new RoundRectangle2D.Float(barX, y + 4, barW, 9, 5, 5));
        String value;
        if (ms < 0) {
            value = t("mahjong.speed.none");
        } else {
            int filled = Math.max(6, (int) Math.round(barW * Math.min(1.0, (double) ms / REFERENCE_MS)));
            g2.setColor(fastest ? GOLD : new Color(120, 176, 132));
            g2.fill(new RoundRectangle2D.Float(barX, y + 4, filled, 9, 5, 5));
            value = String.format(java.util.Locale.ROOT, "%.2fs", ms / 1000.0);
        }
        g2.setFont(Skin.font(Font.PLAIN, 10));
        g2.setColor(ms < 0 ? DIM : (fastest ? GOLD : CREAM));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(value, width - 12 - fm.stringWidth(value), y + 13);
    }
}
