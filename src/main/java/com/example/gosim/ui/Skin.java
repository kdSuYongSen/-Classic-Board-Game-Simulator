package com.example.gosim.ui;

// i18n-ignore-file: 这里的字符串是系统字体族名，必须原样保留，不能翻译

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;

import java.util.EnumMap;
import java.util.Map;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 统一的绘制质感工具：高质量插值、径向渐变棋子、柔和阴影、高光。
 * <p>只负责“画得好看”，不参与任何规则/交互。</p>
 */
final class Skin {

    /** 系统字体表只取一次：每帧绘制都会取字体，不能反复枚举字体族。 */
    private static final Set<String> FAMILIES = new HashSet<>(Arrays.asList(
            GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));

    /** 每种语言选一套合适的界面字体（俄语需要 Cyrillic 覆盖好的字体）。 */
    private static final Map<Lang, String> UI_FAMILY = new EnumMap<>(Lang.class);

    private Skin() {
    }

    private static String pickFamily(String... candidates) {
        for (String c : candidates) {
            if (FAMILIES.contains(c)) {
                return c;
            }
        }
        return Font.SANS_SERIF;
    }

    static Font font(int style, int size) {
        return new Font(uiFamily(), style, size);
    }

    private static String uiFamily() {
        return UI_FAMILY.computeIfAbsent(I18n.lang(), lang -> switch (lang) {
            case RU -> pickFamily("Segoe UI", "Tahoma", "Arial", "Microsoft YaHei");
            case EN -> pickFamily("Segoe UI", "Arial", "Tahoma", "Microsoft YaHei");
            case ZH_TW -> pickFamily("Microsoft JhengHei", "微軟正黑體", "PingFang TC",
                    "Microsoft YaHei", "Noto Sans CJK TC");
            case ZH_CN -> pickFamily("Microsoft YaHei", "微软雅黑", "PingFang SC", "Noto Sans CJK SC");
        });
    }

    /** 棋子汉字字体：优先楷体，其次宋体，最后 Serif。 */
    static Font pieceFont(int style, int size) {
        return new Font(pickFamily("KaiTi", "楷体", "STKaiti", "SimSun", "宋体"), style, size);
    }

    /**
     * 以 cover 方式铺满整个绘制区：等比放大到刚好遮住区域，再居中裁掉多余部分。
     * <p>直接 {@code drawImage(img, 0, 0, w, h, null)} 会把图拉扁/拉长（大厅封面 16:9 塞进 4:3 的
     * 对话框就是这样变形的），所以背景一律走这个入口。</p>
     */
    static void drawCover(Graphics2D g2, java.awt.image.BufferedImage img, int w, int h) {
        if (img == null || w <= 0 || h <= 0) {
            return;
        }
        double scale = Math.max(w / (double) img.getWidth(), h / (double) img.getHeight());
        int dw = (int) Math.ceil(img.getWidth() * scale);
        int dh = (int) Math.ceil(img.getHeight() * scale);
        g2.drawImage(img, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
    }

    /** 高质量缩放与抗锯齿（每个绘制入口先调一次）。 */
    static void quality(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    /** 柔和椭圆阴影：多层半透明叠加，边缘更像真实投影。 */
    static void shadowOval(Graphics2D g2, int x, int y, int w, int h, int spread, int alpha) {
        for (int i = spread; i >= 1; i--) {
            g2.setColor(new Color(0, 0, 0, Math.max(2, alpha / spread)));
            g2.fillOval(x - i, y - i + 1, w + i * 2, h + i * 2);
        }
    }

    /** 柔和矩形阴影（给卡片/面板用）。 */
    static void shadowRect(Graphics2D g2, int x, int y, int w, int h, int spread, int alpha) {
        for (int i = spread; i >= 1; i--) {
            g2.setColor(new Color(0, 0, 0, Math.max(2, alpha / spread)));
            g2.fillRoundRect(x - i, y - i + 1, w + i * 2, h + i * 2, 10 + i, 10 + i);
        }
    }

    /** 圆形径向渐变：光源在左上，中心亮、边缘暗，形成球面感。 */
    static RadialGradientPaint sphere(float cx, float cy, float radius,
                                      Color light, Color mid, Color edge) {
        return new RadialGradientPaint(
                new Point2D.Float(cx - radius * 0.32f, cy - radius * 0.34f),
                radius * 1.25f,
                new float[]{0f, 0.55f, 1f},
                new Color[]{light, mid, edge});
    }

    /** 棋子左上角高光：一小片柔光 + 一个更亮的反光点，接近瓷/玻璃质感。 */
    static void gloss(Graphics2D g2, float cx, float cy, float radius, int alpha) {
        int soft = Math.min(150, alpha);
        g2.setColor(new Color(255, 255, 255, soft));
        g2.fillOval(Math.round(cx - radius * 0.52f), Math.round(cy - radius * 0.58f),
                Math.round(radius * 0.52f), Math.round(radius * 0.34f));
        g2.setColor(new Color(255, 255, 255, Math.min(235, alpha + 80)));
        g2.fillOval(Math.round(cx - radius * 0.4f), Math.round(cy - radius * 0.46f),
                Math.round(radius * 0.2f), Math.round(radius * 0.13f));
    }

    /** 内圈描边（棋子边缘的立体感）。 */
    static void rim(Graphics2D g2, int x, int y, int d, Color color, float width) {
        g2.setColor(color);
        g2.setStroke(new BasicStroke(width));
        g2.drawOval(x, y, d, d);
    }

    /** 半透明色混合，用于统一色调。 */
    static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    /** 微微提亮/压暗。 */
    static Color mix(Color c, Color other, double ratio) {
        double r = 1 - ratio;
        return new Color(
                (int) Math.round(c.getRed() * r + other.getRed() * ratio),
                (int) Math.round(c.getGreen() * r + other.getGreen() * ratio),
                (int) Math.round(c.getBlue() * r + other.getBlue() * ratio));
    }
}
