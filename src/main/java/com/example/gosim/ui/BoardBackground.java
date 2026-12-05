package com.example.gosim.ui;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

/** 棋盘背景图加载器：从 classpath 读取 board-background.png，失败时返回 null 由调用方降级。 */
public final class BoardBackground {

    public static final String RESOURCE = "/board-background.png";

    /** 背景图只解码一次并复用，避免每次构造面板都重新读盘/解码。 */
    private static final BufferedImage CACHED = loadInternal();

    private BoardBackground() {
    }

    /** 加载背景图；资源缺失或格式错误时返回 null。 */
    public static BufferedImage load() {
        return CACHED;
    }

    private static BufferedImage loadInternal() {
        try (InputStream in = BoardBackground.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return null;
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * 把木纹背景绘制到指定区域：等比例“铺满”裁切（不再拉伸变形），
     * 用双三次插值保持纹路清晰，并叠加轻微暗角让棋盘更聚焦。
     */
    public static void draw(Graphics g, BufferedImage background, int width, int height) {
        if (background == null || width <= 0 || height <= 0) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            double scale = Math.max(width / (double) background.getWidth(),
                    height / (double) background.getHeight());
            int dw = (int) Math.ceil(background.getWidth() * scale);
            int dh = (int) Math.ceil(background.getHeight() * scale);
            g2.drawImage(background, (width - dw) / 2, (height - dh) / 2, dw, dh, null);

            // 暗角：中心透明，四周轻微压暗，避免大面积木纹显得平
            float radius = Math.max(width, height) * 0.78f;
            g2.setPaint(new RadialGradientPaint(
                    new Point2D.Float(width / 2f, height / 2f), radius,
                    new float[]{0.55f, 1f},
                    new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 48)}));
            g2.fillRect(0, 0, width, height);
        } finally {
            g2.dispose();
        }
    }
}
