package com.example.gosim.ui;

import javax.swing.JPanel;
import javax.swing.JViewport;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;

/**
 * 居中容器：把单个子组件按自身首选尺寸居中摆放；视口比它大时撑满视口。
 * <p>棋盘区用它替代 BorderLayout，避免棋盘被拉伸变形（绘制坐标与鼠标坐标错位）或缩在左上角。</p>
 */
final class CenterPanel extends JPanel {

    CenterPanel(Component view) {
        this(view, false);
    }

    /**
     * @param fill true 时让子面板铺满整个区域（扑克/军棋/跳棋/飞行棋这类带侧栏的复合面板），
     *             false 时按子面板自身尺寸居中（象棋等固定尺寸棋盘）
     */
    CenterPanel(Component view, boolean fill) {
        super(new GridBagLayout());
        if (view != null) {
            GridBagConstraints c = new GridBagConstraints();
            if (fill) {
                c.fill = GridBagConstraints.BOTH;
                c.weightx = 1;
                c.weighty = 1;
            }
            add(view, c);
        }
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension d = super.getPreferredSize();
        int w = d.width;
        int h = d.height;
        Container parent = getParent();
        if (parent instanceof JViewport viewport) {
            w = Math.max(w, viewport.getWidth());
            h = Math.max(h, viewport.getHeight());
        }
        return new Dimension(w, h);
    }
}
