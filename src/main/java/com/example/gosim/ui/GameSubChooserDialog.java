package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import static com.example.gosim.i18n.I18n.t;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 二级玩法选择器：主选择窗口只放分类入口，点进去再用这个弹窗选具体玩法。
 * <p>扑克牌、围棋共用这一套布局与交互；文案由调用方传资源键，所以新增分类不需要再画一遍界面。
 * 按下 Esc 或「返回」都回到上一层选择器。</p>
 */
public class GameSubChooserDialog extends JDialog {

    private static final String BACKGROUND_RESOURCE = "/Main_menu.png";
    private static final Color CARD_BG = new Color(255, 248, 235, 238);

    private final BufferedImage background;
    private final String titleKey;
    private final String headingKey;
    private final String subtitleKey;
    private final List<GameCatalog> games;
    private GameCatalog selection;

    /**
     * @param titleKey    窗口标题资源键
     * @param headingKey  大标题资源键
     * @param subtitleKey 说明文案资源键
     * @param games       这个分类下的玩法（顺序即显示顺序）
     */
    public GameSubChooserDialog(JFrame owner, String titleKey, String headingKey,
                                String subtitleKey, List<GameCatalog> games) {
        super(owner, t(titleKey), true);
        this.titleKey = titleKey;
        this.headingKey = headingKey;
        this.subtitleKey = subtitleKey;
        this.games = List.copyOf(games);
        this.background = loadBackground();
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(760, usable.width - 60), Math.min(520, usable.height - 60));
        setLocationRelativeTo(owner);
        setResizable(false);
        buildUI();
        Dialogs.closeOnEscape(this);
    }

    /** 显示对话框，返回选中的玩法；取消返回 null。 */
    public GameCatalog showChooser() {
        setVisible(true);
        return selection;
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    if (background != null) {
                        Skin.drawCover(g2, background, getWidth(), getHeight());
                        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.62f));
                        g2.setColor(new Color(38, 26, 16));
                        g2.fillRect(0, 0, getWidth(), getHeight());
                    } else {
                        g2.setColor(new Color(222, 194, 150));
                        g2.fillRect(0, 0, getWidth(), getHeight());
                    }
                } finally {
                    g2.dispose();
                }
            }
        };
        root.setOpaque(false);
        setContentPane(root);

        JPanel titlePanel = new JPanel(new BorderLayout(0, 4));
        titlePanel.setOpaque(false);
        titlePanel.setBorder(BorderFactory.createEmptyBorder(18, 0, 8, 0));
        String heading = t(headingKey);
        JLabel title = new JLabel(heading, JLabel.CENTER);
        // 中文标题用楷体（有书法味），英/俄标题用界面无衬线，避免楷体缺字形
        boolean cjk = heading.codePoints().anyMatch(c -> Character.UnicodeScript.of(c)
                == Character.UnicodeScript.HAN);
        title.setFont(cjk ? Skin.pieceFont(Font.BOLD, 28) : Skin.font(Font.BOLD, 28));
        title.setForeground(new Color(250, 238, 214));
        JLabel subtitle = new JLabel(t(subtitleKey), JLabel.CENTER);
        subtitle.setFont(Skin.font(Font.PLAIN, 12));
        subtitle.setForeground(new Color(226, 202, 164));
        titlePanel.add(title, BorderLayout.NORTH);
        titlePanel.add(subtitle, BorderLayout.SOUTH);
        root.add(titlePanel, BorderLayout.NORTH);

        int columns = Math.min(3, Math.max(1, games.size()));
        int rows = (games.size() + columns - 1) / columns;
        JPanel grid = new JPanel(new GridLayout(rows, columns, 14, 14));
        grid.setOpaque(false);
        grid.setBorder(BorderFactory.createEmptyBorder(18, 26, 18, 26));
        for (GameCatalog game : games) {
            grid.add(createCard(game));
        }
        root.add(grid, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
        JButton back = new JButton(t("subChooser.back"));
        back.addActionListener(e -> {
            selection = null;
            dispose();
        });
        bottom.add(back);
        root.add(bottom, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(back);
    }

    private JButton createCard(GameCatalog game) {
        Card card = new Card();
        card.setLayout(new BorderLayout(2, 2));
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createEmptyBorder(10, 8, 10, 8));
        card.setFocusPainted(false);

        JLabel icon = new JLabel(game.icon(), JLabel.CENTER);
        icon.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 32));

        JLabel name = new JLabel(game.label(), JLabel.CENTER);
        name.setFont(Skin.font(Font.BOLD, 15));
        name.setForeground(new Color(58, 36, 18));

        JLabel desc = new JLabel("<html><div style='text-align:center;width:150px'>"
                + game.description() + "</div></html>", JLabel.CENTER);
        desc.setFont(Skin.font(Font.PLAIN, 11));
        desc.setForeground(new Color(112, 88, 60));

        JPanel text = new JPanel(new GridLayout(2, 1, 0, 2));
        text.setOpaque(false);
        text.add(name);
        text.add(desc);

        card.add(icon, BorderLayout.NORTH);
        card.add(text, BorderLayout.CENTER);
        card.setPreferredSize(new Dimension(190, 140));

        card.addActionListener(e -> {
            selection = game;
            dispose();
        });
        return card;
    }

    /** 圆角渐变卡片：悬浮时边框转金，和大厅匾额同一套观感。 */
    private static final class Card extends JButton {
        private boolean hover;

        Card() {
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                int w = getWidth();
                int h = getHeight();
                Skin.shadowRect(g2, 3, 4, w - 6, h - 6, hover ? 5 : 2, hover ? 90 : 55);
                Color top = hover ? new Color(255, 252, 244) : new Color(255, 248, 235);
                Color bottom = hover ? new Color(250, 236, 208) : new Color(242, 226, 200);
                g2.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
                g2.fillRoundRect(1, 1, w - 3, h - 3, 14, 14);
                g2.setColor(hover ? new Color(202, 148, 56) : new Color(170, 128, 76));
                g2.setStroke(new BasicStroke(hover ? 2f : 1.1f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, 14, 14);
            } finally {
                g2.dispose();
            }
        }
    }

    private static BufferedImage loadBackground() {
        try (InputStream in = GameSubChooserDialog.class.getResourceAsStream(BACKGROUND_RESOURCE)) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }
}
