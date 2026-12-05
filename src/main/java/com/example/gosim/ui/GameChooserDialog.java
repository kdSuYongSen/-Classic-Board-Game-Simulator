package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import static com.example.gosim.i18n.I18n.t;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import java.util.List;
import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.BasicStroke;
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
import java.util.ArrayList;
import java.io.IOException;
import java.io.InputStream;

/**
 * 游戏选择对话框：以项目内 Main_menu.png 为背景，网格展示所有棋牌游戏。
 * 已实现的游戏可点击开始；未实现的显示「即将推出」占位提示。
 */
public final class GameChooserDialog extends JDialog {

    private static final String BACKGROUND_RESOURCE = "/Main_menu.png";
    private static final Color CARD_BG = new Color(255, 248, 235, 235);

    private final BufferedImage background;
    private GameCatalog selection;

    public GameChooserDialog(JFrame owner) {
        super(owner, t("chooser.title"), true);
        this.background = loadBackground();
        // 适配小屏：不超过可用桌面区域，避免卡片/取消按钮被任务栏或屏幕边缘裁掉
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1100, usable.width - 40), Math.min(780, usable.height - 40));
        setLocationRelativeTo(owner);
        setResizable(false);
        buildUI();
        Dialogs.closeOnEscape(this);
    }

    /** 显示对话框，返回用户选择的可玩游戏；取消或无选择返回 null。 */
    public GameCatalog showChooser() {
        setVisible(true);
        return selection;
    }

    /**
     * 主选择窗口只放「分类入口 + 独立玩法」：
     * 扑克（含接龙）、围棋、军棋、跳棋、象棋的玩法都收进各自的二级菜单，主窗口只留分类入口。
     */
    public static List<GameCatalog> mainMenuGames() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (game.isPoker() || game.isSolitaire() || game.isGoFamily() || game.isJunqi()
                    || game.isCheckers() || game.isDedicatedChess()) {
                continue;
            }
            out.add(game);
        }
        return out;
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
                        // 下半部分加半透明遮罩，让卡片文字更清晰
                        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
                        g2.setColor(new Color(40, 28, 16));
                        g2.fillRect(0, getHeight() / 2, getWidth(), getHeight() / 2);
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

        JPanel titlePanel = new JPanel();
        titlePanel.setOpaque(false);
        titlePanel.setBorder(BorderFactory.createEmptyBorder(20, 0, 0, 0));
        JLabel title = new JLabel(t("chooser.heading"));
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
        title.setForeground(new Color(60, 40, 22));
        titlePanel.add(title);
        root.add(titlePanel, BorderLayout.NORTH);

        List<GameCatalog> entries = mainMenuGames();
        int rows = (entries.size() + 3) / 4;
        JPanel cards = new JPanel(new GridLayout(rows, 4, 10, 10));
        cards.setOpaque(false);
        // 顶部留白展示背景图上半部分；高度不足时压缩留白，保证卡片不被压扁
        int topPad = 210;
        int needed = topPad + rows * 96 + 24 + 140;
        if (needed > getHeight()) {
            topPad = Math.max(40, topPad - (needed - getHeight()));
        }
        cards.setBorder(BorderFactory.createEmptyBorder(topPad, 28, 24, 28));
        for (GameCatalog game : entries) {
            cards.add(createCard(game));
        }
        root.add(cards, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        JButton cancel = new JButton(t("chooser.cancel"));
        cancel.addActionListener(e -> {
            selection = null;
            dispose();
        });
        bottom.add(cancel);
        root.add(bottom, BorderLayout.SOUTH);
    }

    private JButton createCard(GameCatalog game) {
        GameCard card = new GameCard();
        card.setLayout(new BorderLayout(2, 2));
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        card.setFocusPainted(false);

        JLabel icon = new JLabel(game.icon(), JLabel.CENTER);
        // 图标多为符号/表情，必须用逻辑字体，才能走系统的 emoji 回退（雅黑没有这些字形）
        icon.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 30));
        JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 0));
        textPanel.setOpaque(false);
        JLabel name = new JLabel(game.label(), JLabel.CENTER);
        name.setFont(Skin.font(Font.BOLD, 14));
        JLabel status = new JLabel(game.statusText(), JLabel.CENTER);
        status.setFont(Skin.font(Font.PLAIN, 11));
        status.setForeground(game.implemented() ? new Color(30, 120, 60) : new Color(150, 90, 40));
        textPanel.add(name);
        textPanel.add(status);

        card.add(icon, BorderLayout.CENTER);
        card.add(textPanel, BorderLayout.SOUTH);
        card.setPreferredSize(new Dimension(150, 96));
        card.setMinimumSize(new Dimension(140, 88));

        card.addActionListener(e -> {
            if (!game.implemented()) {
                JOptionPane.showMessageDialog(this,
                        t("dialog.comingSoonBody", game.label(), game.description(), t("dialog.playableList")),
                        t("dialog.comingSoonTitle"), JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            selection = game;
            dispose();
        });
        return card;
    }

    /** 圆角渐变卡片：悬浮时边框变金、阴影加深，比平面按钮更有质感。 */
    private static final class GameCard extends JButton {
        private boolean hover;

        GameCard() {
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
                Skin.shadowRect(g2, 3, 4, w - 6, h - 6, hover ? 4 : 2, hover ? 80 : 48);
                Color top = hover ? new Color(255, 252, 244) : new Color(255, 248, 235);
                Color bottom = hover ? new Color(250, 236, 208) : new Color(244, 230, 206);
                g2.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
                g2.fillRoundRect(1, 1, w - 3, h - 3, 14, 14);
                g2.setColor(hover ? new Color(202, 148, 56) : new Color(170, 128, 76));
                g2.setStroke(new BasicStroke(hover ? 1.9f : 1.1f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, 14, 14);
                g2.setColor(new Color(255, 255, 255, 115));
                g2.drawRoundRect(2, 2, w - 5, h - 6, 13, 13);
            } finally {
                g2.dispose();
            }
        }
    }

    private static BufferedImage loadBackground() {
        try (InputStream in = GameChooserDialog.class.getResourceAsStream(BACKGROUND_RESOURCE)) {
            if (in == null) {
                return null;
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }
}
