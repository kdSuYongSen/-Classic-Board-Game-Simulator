package com.example.gosim.ui;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.WeakHashMap;

/**
 * 浮层提示：在窗口底部飘一条小卡片，几秒后自动消失。
 *
 * <p>用它而不是 {@code JOptionPane}，是因为「AI 超时降档」这类消息属于通报而非阻断——
 * 弹模态框会打断对局（尤其 AI 对战 AI 时没人去点确定），窗口就永远停在那里了。
 * 离屏/无窗口环境下静默跳过，测试里调用是安全的。</p>
 */
final class Toast {

    private static final int DURATION_MS = 3200;
    private static final int FADE_MS = 500;
    private static final int TICK_MS = 40;
    /** 同一窗口只保留一条，新消息直接顶掉旧的。 */
    private static final WeakHashMap<JRootPane, Bubble> LIVE = new WeakHashMap<>();

    private Toast() {
    }

    /** 在 {@code anchor} 所属窗口底部提示一句话；窗口不可见时什么也不做。 */
    static void show(Component anchor, String text) {
        if (anchor == null || text == null || text.isBlank() || !anchor.isShowing()) {
            return;
        }
        JRootPane root = SwingUtilities.getRootPane(anchor);
        if (root == null) {
            return;
        }
        JLayeredPane layer = root.getLayeredPane();
        Bubble previous = LIVE.remove(root);
        if (previous != null) {
            layer.remove(previous);
        }
        Bubble bubble = new Bubble(text);
        bubble.setSize(bubble.getPreferredSize());
        int x = Math.max(0, (layer.getWidth() - bubble.getWidth()) / 2);
        int y = Math.max(0, layer.getHeight() - bubble.getHeight() - 28);
        bubble.setLocation(x, y);
        layer.add(bubble, JLayeredPane.POPUP_LAYER);
        layer.repaint();
        LIVE.put(root, bubble);
        bubble.run(layer, root);
    }

    /** 一条提示卡片：圆角深色底 + 奶白文字，淡出后自行摘掉。 */
    private static final class Bubble extends JComponent {

        private static final Color BACKGROUND = new Color(38, 30, 22, 232);
        private static final Color BORDER = new Color(198, 156, 88, 210);
        private static final Color TEXT = new Color(246, 233, 208);
        private static final int PAD_X = 18;
        private static final int PAD_Y = 10;

        private final String text;
        private float alpha = 1f;

        private Bubble(String text) {
            this.text = text;
            setOpaque(false);
            setFont(Skin.font(java.awt.Font.BOLD, 12));
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(getFont());
            return new Dimension(metrics.stringWidth(text) + PAD_X * 2,
                    metrics.getHeight() + PAD_Y * 2);
        }

        private void run(JLayeredPane layer, JRootPane root) {
            long startedAt = System.currentTimeMillis();
            Timer timer = new Timer(TICK_MS, null);
            timer.addActionListener(e -> {
                long elapsed = System.currentTimeMillis() - startedAt;
                if (elapsed >= DURATION_MS) {
                    timer.stop();
                    layer.remove(this);
                    LIVE.remove(root);
                    layer.repaint();
                    return;
                }
                long fadeLeft = DURATION_MS - elapsed;
                float next = fadeLeft < FADE_MS ? fadeLeft / (float) FADE_MS : 1f;
                if (Math.abs(next - alpha) > 0.01f) {
                    alpha = next;
                    repaint();
                }
            });
            timer.start();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                RoundRectangle2D shape = new RoundRectangle2D.Float(
                        0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, 14f, 14f);
                g2.setColor(BACKGROUND);
                g2.fill(shape);
                g2.setColor(BORDER);
                g2.draw(shape);
                g2.setColor(TEXT);
                g2.setFont(getFont());
                FontMetrics metrics = g2.getFontMetrics();
                int x = PAD_X;
                int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
                g2.drawString(text, x, y);
            } finally {
                g2.dispose();
            }
        }
    }
}
