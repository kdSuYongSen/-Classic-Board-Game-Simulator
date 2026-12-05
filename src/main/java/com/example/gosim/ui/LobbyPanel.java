package com.example.gosim.ui;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import static com.example.gosim.i18n.I18n.t;

/**
 * 主菜单大厅：宣纸远山背景 + 书法标题 + 四枚木匾按钮。
 * <p>这是程序的第一屏；点「开始游戏」后才弹出 {@link GameChooserDialog} 选具体玩法，
 * 游戏中「主菜单」与对局结束自动返回也都回到这里。</p>
 * <p>标题与按钮全部按窗口比例绘制，背景图按 cover 方式裁切填充，任意窗口尺寸都不变形。</p>
 */
public final class LobbyPanel extends JPanel {

    private static final String BACKGROUND = "/Main_menu.png";

    private static final int ICON_START = 0;
    private static final int ICON_JOIN = 1;
    private static final int ICON_SETTINGS = 2;
    private static final int ICON_GITHUB = 3;

    private static final Color INK = new Color(38, 26, 16);
    private static final Color PLAQUE_TEXT = new Color(244, 228, 199);
    private static final Color PLAQUE_ICON = new Color(232, 197, 133);
    private static final Color GOLD = new Color(186, 140, 74);
    private static final Color GOLD_LIGHT = new Color(226, 190, 126);

    // 木底三态：常态 / 悬停（提亮、微升）/ 按下（压暗、内凹）
    private static final Color WOOD_TOP = new Color(74, 47, 27);
    private static final Color WOOD_BOTTOM = new Color(42, 24, 12);
    private static final Color WOOD_TOP_HOVER = new Color(142, 96, 58);
    private static final Color WOOD_BOTTOM_HOVER = new Color(70, 43, 23);
    private static final Color WOOD_TOP_PRESS = new Color(44, 27, 14);
    private static final Color WOOD_BOTTOM_PRESS = new Color(23, 12, 5);

    private final BufferedImage background;
    private PlaqueButton[] buttons;   // 定时器里要用，需在构造中后赋值
    /** 悬停渐变动画：只在需要时运行，静止时不占 CPU。 */
    private final Timer hoverTicker;

    public LobbyPanel(Runnable onStart, Runnable onJoin, Runnable onSettings, Runnable onGithub) {
        setLayout(null);
        setOpaque(true);
        setBackground(new Color(231, 214, 186));
        background = loadBackground();
        // 1200×676 ≈ 16:9，与背景图比例一致，窗口初开时刚好铺满
        setPreferredSize(new Dimension(1200, 676));

        hoverTicker = new Timer(16, e -> {
            boolean running = false;
            for (PlaqueButton b : buttons) {
                running |= b.animate();
            }
            if (!running) {
                ((Timer) e.getSource()).stop();
            }
        });
        Runnable wake = () -> {
            if (!hoverTicker.isRunning()) {
                hoverTicker.start();
            }
        };

        buttons = new PlaqueButton[]{
                new PlaqueButton(t("menu.start"), ICON_START, onStart, wake),
                new PlaqueButton(t("menu.join"), ICON_JOIN, onJoin, wake),
                new PlaqueButton(t("menu.settings"), ICON_SETTINGS, onSettings, wake),
                new PlaqueButton(t("menu.github"), ICON_GITHUB, onGithub, wake)
        };
        for (PlaqueButton b : buttons) {
            add(b);
        }
    }

    private static BufferedImage loadBackground() {
        try (InputStream in = LobbyPanel.class.getResourceAsStream(BACKGROUND)) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException e) {
            return null; // 缺图时退化为纯色宣纸底，不影响使用
        }
    }

    /** 键盘辅助：进入大厅时把焦点放在第一枚匾额上，Tab 轮转、空格/回车进入。 */
    public void focusFirstPlaque() {
        if (buttons != null && buttons.length > 0) {
            buttons[0].requestFocusInWindow();
        }
    }

    /** 图宽高比，供窗口初始化时参考。 */
    public Dimension artworkSize() {
        return background == null ? new Dimension(16, 9)
                : new Dimension(background.getWidth(), background.getHeight());
    }

    // ---------------------------------------------------------------- 布局

    @Override
    public void doLayout() {
        int w = getWidth();
        int h = getHeight();
        int bh = clamp((int) (h * 0.083), 42, 64);
        int gap = Math.max(10, (int) (h * 0.022));

        int total = 0;
        for (PlaqueButton b : buttons) {
            b.setPlaqueSize(bh);
            total += b.prefWidth();
        }
        total += gap * (buttons.length - 1);

        int x = Math.max(12, (w - total) / 2);
        int y = (int) (h * 0.355);
        for (PlaqueButton b : buttons) {
            int bw = b.prefWidth();
            b.setBounds(x, y, bw, bh);
            x += bw + gap;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    // ---------------------------------------------------------------- 绘制

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            Skin.quality(g2);
            int w = getWidth();
            int h = getHeight();
            paintBackground(g2, w, h);
            paintTopShade(g2, w, h);
            paintTitle(g2, w, h);
        } finally {
            g2.dispose();
        }
    }

    /** 背景按 cover 裁切，保证不留边、不变形。 */
    private void paintBackground(Graphics2D g2, int w, int h) {
        if (background == null) {
            g2.setPaint(new GradientPaint(0, 0, new Color(238, 224, 199), 0, h, new Color(196, 160, 116)));
            g2.fillRect(0, 0, w, h);
            return;
        }
        double scale = Math.max((double) w / background.getWidth(), (double) h / background.getHeight());
        int dw = (int) Math.ceil(background.getWidth() * scale);
        int dh = (int) Math.ceil(background.getHeight() * scale);
        g2.drawImage(background, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
    }

    /** 顶部压一层很淡的青灰，标题才压得住背景的山雾。 */
    private void paintTopShade(Graphics2D g2, int w, int h) {
        g2.setPaint(new GradientPaint(0, 0, new Color(46, 34, 20, 60), 0, h * 0.55f, new Color(46, 34, 20, 0)));
        g2.fillRect(0, 0, w, (int) (h * 0.55));
    }

    /** 标题：墨色书法字 + 淡墨圆圈 + 朱红印章。 */
    private void paintTitle(Graphics2D g2, int w, int h) {
        String title = t("lobby.title");
        boolean cjk = title.codePoints().anyMatch(c -> Character.UnicodeScript.of(c)
                == Character.UnicodeScript.HAN);
        int size = clamp((int) (h * (cjk ? 0.145 : 0.115)), 32, 120);
        Font font = titleFont(cjk, size);
        FontMetrics fm = g2.getFontMetrics(font);

        // 留出右侧印章的位置：标题最多占画布 62%，放不下就缩字号
        int maxWidth = (int) (w * 0.62);
        while (fm.stringWidth(title) > maxWidth && size > 18) {
            size -= 2;
            font = titleFont(cjk, size);
            fm = g2.getFontMetrics(font);
        }

        int textW = fm.stringWidth(title);
        int seal = (int) (size * 0.58);           // 印章边长
        int sealGap = (int) (size * 0.24);
        int cx = (w - textW) / 2;
        int baseline = (int) (h * 0.245);

        // 淡墨圆：先铺一层极淡的墨晕，再勾两圈笔触
        float r = h * 0.185f;
        float ccx = cx + textW / 2f;
        float ccy = baseline - size * 0.34f;
        g2.setPaint(new RadialGradientPaint(new Point2D.Float(ccx, ccy), r,
                new float[]{0.45f, 1f},
                new Color[]{new Color(60, 42, 24, 8), new Color(60, 42, 24, 34)}));
        g2.fill(new Ellipse2D.Float(ccx - r, ccy - r, r * 2, r * 2));
        g2.setColor(new Color(60, 42, 24, 26));
        g2.setStroke(new BasicStroke(Math.max(1.5f, h * 0.004f)));
        g2.draw(new Ellipse2D.Float(ccx - r, ccy - r, r * 2, r * 2));

        // 标题：先投影再落墨
        g2.setFont(font);
        g2.setColor(new Color(255, 250, 238, 120));
        g2.drawString(title, cx + 2, baseline + 3);
        g2.setColor(INK);
        g2.drawString(title, cx, baseline);

        paintSeal(g2, cx + textW + sealGap, baseline - (int) (size * 0.65), seal);
    }

    /** 中文用楷体（有书法味），拉丁/西里尔标题用界面无衬线，避免楷体拉丁字形发虚。 */
    private static Font titleFont(boolean cjk, int size) {
        return cjk ? Skin.pieceFont(Font.BOLD, size) : Skin.font(Font.BOLD, size);
    }

    /** 朱红印章：白文，1-4 字分成两行竖排。 */
    private void paintSeal(Graphics2D g2, int x, int y, int side) {
        g2.setColor(new Color(158, 43, 37, 235));
        g2.fill(new RoundRectangle2D.Float(x, y, side, side, side * 0.14f, side * 0.14f));
        g2.setColor(new Color(232, 210, 176, 90));
        g2.setStroke(new BasicStroke(Math.max(1f, side * 0.06f)));
        g2.draw(new RoundRectangle2D.Float(x + side * 0.09f, y + side * 0.09f,
                side * 0.82f, side * 0.82f, side * 0.1f, side * 0.1f));

        String text = t("lobby.seal");
        int n = Math.min(4, text.length());
        String line1 = text.substring(0, (n + 1) / 2);
        String line2 = text.substring((n + 1) / 2, n);

        int fs = (int) (side * 0.46f);
        Font f = Skin.pieceFont(Font.BOLD, fs);
        FontMetrics fm = g2.getFontMetrics(f);
        // 一行放两字时缩小字号，保证不撑出印面
        while (fm.stringWidth(line1) > side * 0.76f && fs > 6) {
            fs -= 1;
            f = Skin.pieceFont(Font.BOLD, fs);
            fm = g2.getFontMetrics(f);
        }
        g2.setFont(f);
        g2.setColor(new Color(246, 236, 220));
        int lineH = (int) (side * 0.44f);
        for (int i = 0; i < 2; i++) {
            String line = i == 0 ? line1 : line2;
            if (line.isEmpty()) continue;
            int tw = fm.stringWidth(line);
            g2.drawString(line, x + (side - tw) / 2, y + (int) (side * 0.44f) + i * lineH);
        }
    }

    // ---------------------------------------------------------------- 木匾按钮

    /**
     * 深木色双线匾额按钮：左图标 + 文字。
     * <p>三态分明：悬停时整体上浮 2px、木色提亮、外圈透出金色柔光；按下时下沉 2px、木色压暗、
     * 顶部压一道内阴影，像真按进去一样。悬停用 60fps 定时器做缓动，不做生硬的瞬间切换。</p>
     */
    private static final class PlaqueButton extends JButton {

        private final int iconKind;
        private final Runnable wake;
        private int plaqueHeight = 52;
        /** 0 = 常态，1 = 完全悬停；向 target 缓动。 */
        private float hover;
        private float hoverTarget;

        PlaqueButton(String text, int iconKind, Runnable action, Runnable wake) {
            super(text);
            this.iconKind = iconKind;
            this.wake = wake;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setForeground(PLAQUE_TEXT);
            setMargin(new Insets(0, 0, 0, 0));
            addActionListener(e -> action.run());
            // 悬停/按下/焦点变化都要唤醒动画
            getModel().addChangeListener(e -> {
                hoverTarget = getModel().isRollover() && isEnabled() ? 1f : 0f;
                wake.run();
                repaint();
            });
            addFocusListener(new java.awt.event.FocusAdapter() {
                @Override
                public void focusGained(java.awt.event.FocusEvent e) {
                    repaint();
                }

                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    repaint();
                }
            });
        }

        void setPlaqueSize(int h) {
            plaqueHeight = h;
        }

        /** 由外层定时器驱动，返回是否还需要继续动画。 */
        boolean animate() {
            float next = hover + (hoverTarget - hover) * 0.35f;
            if (Math.abs(next - hoverTarget) < 0.01f) {
                next = hoverTarget;
            }
            boolean changed = Math.abs(next - hover) > 0.001f;
            if (changed) {
                hover = next;
                repaint();
            }
            return changed || Math.abs(hover - hoverTarget) > 0.001f;
        }

        int prefWidth() {
            Font f = Skin.font(Font.BOLD, fontHeight());
            FontMetrics fm = getFontMetrics(f);
            return Math.max(118, fm.stringWidth(getText()) + iconBox() * 2 + 46);
        }

        private int fontHeight() {
            return Math.max(11, (int) (plaqueHeight * 0.40));
        }

        private int iconBox() {
            return Math.max(12, (int) (plaqueHeight * 0.36));
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(prefWidth(), plaqueHeight);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                boolean press = getModel().isPressed() && getModel().isArmed() && isEnabled();
                float h = hover;

                int w = getWidth();
                int bh = getHeight();
                float arc = bh * 0.16f;

                // 悬停上浮 3px、按下下沉 3px；两者互斥（按下时贴底）
                float lift = press ? 3.5f : h * 3.5f;
                g2.translate(0, -h * 3f + lift);
                if (press) {
                    // 按下时整体略缩一圈，配合下沉与内阴影，触感更像真按进去
                    g2.translate(w * 0.008, bh * 0.02);
                    g2.scale(0.984, 0.96);
                }

                // 悬停时外圈金色柔光（画在匾额外侧，渐变到透明）
                if (h > 0.01f) {
                    for (int i = 4; i >= 1; i--) {
                        float grow = i * 2.4f;
                        g2.setColor(new Color(236, 192, 118, (int) (9 * h)));
                        g2.setStroke(new BasicStroke(2.2f));
                        g2.draw(new RoundRectangle2D.Float(-grow, -grow, w - 1 + grow * 2,
                                bh - 1 + grow * 2, arc + grow, arc + grow));
                    }
                }

                // 投影：浮起越高，影子越大越淡
                int shadowDy = press ? 1 : (int) (4 - h * 2);
                int shadowAlpha = press ? 130 : (int) (90 + h * 40);
                g2.setColor(new Color(22, 13, 6, shadowAlpha));
                g2.fill(new RoundRectangle2D.Float(2, shadowDy, w - 4, bh - 2, arc, arc));

                // 木底：常态 ↔ 悬停 ↔ 按下 三组颜色插值
                Color top;
                Color bottom;
                if (press) {
                    top = WOOD_TOP_PRESS;
                    bottom = WOOD_BOTTOM_PRESS;
                } else {
                    top = lerp(WOOD_TOP, WOOD_TOP_HOVER, h);
                    bottom = lerp(WOOD_BOTTOM, WOOD_BOTTOM_HOVER, h);
                }
                g2.setPaint(new GradientPaint(0, 1, top, 0, bh - 1, bottom));
                g2.fill(new RoundRectangle2D.Float(1, 1, w - 2, bh - 2, arc, arc));

                // 悬停时上半部透一层清漆高光，木面更有"被照亮"的观感
                if (h > 0.01f && !press) {
                    java.awt.Shape oldClip = g2.getClip();
                    g2.clip(new RoundRectangle2D.Float(1, 1, w - 2, bh - 2, arc, arc));
                    g2.setPaint(new GradientPaint(0, 1, new Color(255, 236, 196, (int) (40 * h)),
                            0, bh * 0.55f, new Color(255, 236, 196, 0)));
                    g2.fillRect(1, 1, w - 2, (int) (bh * 0.55f));
                    // 顶部 2px 受光边：像光打在木匾的上棱
                    g2.setColor(new Color(255, 232, 178, (int) (95 * h)));
                    g2.fillRect(1, 1, w - 2, 2);
                    g2.setClip(oldClip);
                }

                // 按下时顶部内阴影：匾额像是凹进去
                if (press) {
                    java.awt.Shape old = g2.getClip();
                    g2.clip(new RoundRectangle2D.Float(1, 1, w - 2, bh - 2, arc, arc));
                    g2.setPaint(new GradientPaint(0, 1, new Color(0, 0, 0, 195),
                            0, bh * 0.62f, new Color(0, 0, 0, 0)));
                    g2.fillRect(1, 1, w - 2, (int) (bh * 0.62f));
                    g2.setClip(old);
                }

                // 双线金边：悬停更亮，按下转暗
                Color goldOuter = press ? new Color(126, 96, 50) : lerp(GOLD, new Color(250, 218, 158), h);
                Color goldInner = press ? new Color(150, 116, 62) : lerp(GOLD_LIGHT, new Color(255, 240, 198), h);
                g2.setColor(goldOuter);
                g2.setStroke(new BasicStroke(Math.max(1.6f, bh * 0.045f)));
                g2.draw(new RoundRectangle2D.Float(1.5f, 1.5f, w - 3, bh - 3, arc, arc));
                g2.setColor(goldInner);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Float(5.5f, 5.5f, w - 11, bh - 11, arc * 0.8f, arc * 0.8f));

                // 图标与文字
                int ib = iconBox();
                Font f = Skin.font(Font.BOLD, fontHeight());
                g2.setFont(f);
                FontMetrics fm = g2.getFontMetrics();
                int textW = fm.stringWidth(getText());
                int contentW = ib + (int) (bh * 0.22) + textW;
                int startX = (w - contentW) / 2;
                int iconY = (bh - ib) / 2;

                Color ink = press ? new Color(214, 192, 158) : lerp(PLAQUE_ICON, new Color(255, 228, 170), h);
                g2.setColor(ink);
                paintIcon(g2, startX, iconY, ib);

                g2.setColor(press ? new Color(228, 210, 180) : lerp(PLAQUE_TEXT, new Color(255, 245, 222), h));
                int baseline = (bh - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(getText(), startX + ib + (int) (bh * 0.22), baseline);

                // 键盘焦点：内圈细虚线，区别于悬停
                if (isFocusOwner()) {
                    g2.setColor(new Color(255, 240, 208, 170));
                    g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                            10f, new float[]{3f, 3f}, 0f));
                    g2.draw(new RoundRectangle2D.Float(7.5f, 7.5f, w - 15, bh - 15, arc * 0.7f, arc * 0.7f));
                }
            } finally {
                g2.dispose();
            }
        }

        private static Color lerp(Color a, Color b, float t) {
            t = Math.max(0f, Math.min(1f, t));
            return new Color(
                    Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                    Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                    Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
        }

        /** 四种图标都用矢量画，避免依赖 emoji 字体。 */
        private void paintIcon(Graphics2D g2, int x, int y, int s) {
            Graphics2D g = (Graphics2D) g2.create();
            try {
                g.translate(x, y);
                switch (iconKind) {
                    case ICON_START -> {
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.18, s * 0.08);
                        p.lineTo(s * 0.92, s * 0.5);
                        p.lineTo(s * 0.18, s * 0.92);
                        p.closePath();
                        g.fill(p);
                    }
                    case ICON_JOIN -> {
                        float head = s * 0.30f;
                        g.fill(new Ellipse2D.Float(s * 0.05f, s * 0.10f, head, head));
                        g.fill(new Ellipse2D.Float(s * 0.52f, s * 0.10f, head, head));
                        Area shoulders = new Area(new RoundRectangle2D.Float(
                                s * 0.02f, s * 0.50f, s * 0.40f, s * 0.42f, s * 0.30f, s * 0.30f));
                        shoulders.add(new Area(new RoundRectangle2D.Float(
                                s * 0.50f, s * 0.50f, s * 0.40f, s * 0.42f, s * 0.30f, s * 0.30f)));
                        g.fill(shoulders);
                    }
                    case ICON_SETTINGS -> {
                        float cx = s * 0.5f;
                        float cy = s * 0.5f;
                        float outer = s * 0.46f;
                        float inner = s * 0.30f;
                        for (int i = 0; i < 8; i++) {
                            Graphics2D t2 = (Graphics2D) g.create();
                            try {
                                t2.translate(cx, cy);
                                t2.rotate(i * Math.PI / 4);
                                t2.fill(new RoundRectangle2D.Float(-s * 0.07f, -outer,
                                        s * 0.14f, s * 0.22f, s * 0.06f, s * 0.06f));
                            } finally {
                                t2.dispose();
                            }
                        }
                        g.setStroke(new BasicStroke(Math.max(1.4f, s * 0.10f)));
                        g.draw(new Ellipse2D.Float(cx - inner, cy - inner, inner * 2, inner * 2));
                        g.fill(new Ellipse2D.Float(cx - s * 0.09f, cy - s * 0.09f, s * 0.18f, s * 0.18f));
                    }
                    default -> {
                        // GitHub：猫头轮廓（圆 + 两耳 + 两只眼）
                        float r = s * 0.44f;
                        float cx = s * 0.5f;
                        float cy = s * 0.52f;
                        Path2D ears = new Path2D.Float();
                        ears.moveTo(cx - r * 0.82f, cy - r * 0.52f);
                        ears.lineTo(cx - r * 0.92f, cy - r * 1.28f);
                        ears.lineTo(cx - r * 0.18f, cy - r * 0.86f);
                        ears.closePath();
                        ears.moveTo(cx + r * 0.82f, cy - r * 0.52f);
                        ears.lineTo(cx + r * 0.92f, cy - r * 1.28f);
                        ears.lineTo(cx + r * 0.18f, cy - r * 0.86f);
                        ears.closePath();
                        Area cat = new Area(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
                        cat.add(new Area(ears));
                        g.fill(cat);
                        g.setColor(new Color(42, 24, 12));
                        float eye = Math.max(1.5f, s * 0.11f);
                        g.fill(new Ellipse2D.Float(cx - r * 0.45f, cy - r * 0.15f, eye, eye));
                        g.fill(new Ellipse2D.Float(cx + r * 0.28f, cy - r * 0.15f, eye, eye));
                    }
                }
            } finally {
                g.dispose();
            }
        }
    }
}
