package com.example.gosim.ui;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.model.GameCatalog;
import com.example.gosim.net.GameKeys;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * 「加入游戏」对话框：加载存档 / 加入房间 / 创建房间三选一。
 * <p>加入房间时可以填六位房间号（走局域网广播）或 {@code IP:端口}；
 * 创建房间时选玩法并设密码，进入对局后由房间面板显示房间号与密码。</p>
 */
public final class JoinGameDialog extends JDialog {

    /** 用户选择的结果。 */
    public record Choice(Kind kind, String target, String password, GameCatalog game,
                         int players) {

        public Choice(Kind kind, String target, String password, GameCatalog game) {
            this(kind, target, password, game, 2);
        }
    }

    public enum Kind {
        LOAD_SAVE, JOIN_ROOM, HOST_ROOM
    }

    private static final Color CREAM = new Color(246, 236, 216);
    private static final Color INK = new Color(42, 27, 15);
    private static final Color DIM = new Color(108, 88, 64);
    private static final Color GOLD = new Color(186, 140, 74);
    private static final Color CARD = new Color(250, 242, 226);
    private static final Color CARD_HOVER = new Color(255, 250, 238);

    private final CardLayout cards = new CardLayout();
    private final JPanel screens = new JPanel(cards);
    private final BufferedImage background;

    private Choice choice;

    private JTextField targetField;
    private JTextField joinPassword;
    private JLabel joinStatus;

    private JComboBox<GameCatalog> gameBox;
    private JPanel playersRow;
    private JComboBox<Integer> playersBox;
    private JLabel playersHint;
    private JTextField hostPassword;
    private JLabel hostStatus;

    public JoinGameDialog(JFrame owner) {
        super(owner, t("join.title"), true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);
        background = loadBackground();
        setContentPane(new Backdrop());
        setSize(780, 560);
        setLocationRelativeTo(owner);

        screens.setOpaque(false);
        screens.add(choiceScreen(), "choice");
        screens.add(joinScreen(), "join");
        screens.add(hostScreen(), "host");
        add(screens);

        // Esc 关闭（与其它对话框共用同一套全局辅助行为）
        Dialogs.closeOnEscape(this);
    }

    /** 直接切到某一屏（choice / join / host），供预览与自动化测试使用。 */
    public void showScreen(String name) {
        cards.show(screens, name);
    }

    public Choice showDialog() {
        setVisible(true);
        return choice;
    }

    // ---------------------------------------------------------------- 第一屏：三选一

    private JPanel choiceScreen() {
        JPanel screen = new JPanel(new BorderLayout(0, 16));
        screen.setOpaque(false);
        screen.setBorder(BorderFactory.createEmptyBorder(28, 34, 26, 34));
        screen.add(header(t("join.title"), t("join.lead")), BorderLayout.NORTH);

        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.add(optionCard(0, t("join.save.title"), t("join.save.desc"), () -> {
            choice = new Choice(Kind.LOAD_SAVE, null, null, null);
            dispose();
        }));
        list.add(Box.createVerticalStrut(12));
        list.add(optionCard(1, t("join.room.title"), t("join.room.desc"),
                () -> cards.show(screens, "join")));
        list.add(Box.createVerticalStrut(12));
        list.add(optionCard(2, t("join.host.title"), t("join.host.desc"),
                () -> cards.show(screens, "host")));
        screen.add(list, BorderLayout.CENTER);
        screen.add(footer(t("join.hint"), true, this::dispose), BorderLayout.SOUTH);
        return screen;
    }

    // ---------------------------------------------------------------- 第二屏：加入房间

    private JPanel joinScreen() {
        JPanel screen = new JPanel(new BorderLayout(0, 12));
        screen.setOpaque(false);
        screen.setBorder(BorderFactory.createEmptyBorder(28, 34, 26, 34));
        screen.add(header(t("join.room.title"), t("join.room.desc")), BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 4, 0);

        form.add(label(t("join.room.target")), c);
        targetField = field();
        c.gridy = 1;
        form.add(targetField, c);
        c.gridy = 2;
        form.add(hint(t("join.room.targetHint")), c);
        c.gridy = 3;
        c.insets = new Insets(14, 0, 4, 0);
        form.add(label(t("join.room.password")), c);
        joinPassword = field();
        c.gridy = 4;
        c.insets = new Insets(0, 0, 4, 0);
        form.add(joinPassword, c);
        c.gridy = 5;
        form.add(hint(t("join.room.passwordHint")), c);
        c.gridy = 6;
        c.insets = new Insets(10, 0, 0, 0);
        joinStatus = new JLabel(" ");
        joinStatus.setFont(Skin.font(Font.PLAIN, 12));
        joinStatus.setForeground(new Color(168, 62, 44));
        form.add(joinStatus, c);

        screen.add(centeredCard(form, 470, 252), BorderLayout.CENTER);

        JPanel actions = new JPanel(new BorderLayout());
        actions.setOpaque(false);
        actions.add(linkButton("← " + t("join.back"), () -> cards.show(screens, "choice")), BorderLayout.WEST);
        JButton connect = new WoodButton(t("join.room.action"));
        connect.addActionListener(e -> submitJoin());
        actions.add(connect, BorderLayout.EAST);
        screen.add(actions, BorderLayout.SOUTH);

        // 回车即连接
        targetField.addActionListener(e -> submitJoin());
        joinPassword.addActionListener(e -> submitJoin());
        return screen;
    }

    private void submitJoin() {
        String target = targetField.getText() == null ? "" : targetField.getText().trim();
        if (target.isEmpty()) {
            joinStatus.setText(t("join.room.badTarget"));
            targetField.requestFocusInWindow();
            return;
        }
        choice = new Choice(Kind.JOIN_ROOM, target, joinPassword.getText(), null);
        dispose();
    }

    // ---------------------------------------------------------------- 第三屏：创建房间

    private JPanel hostScreen() {
        JPanel screen = new JPanel(new BorderLayout(0, 12));
        screen.setOpaque(false);
        screen.setBorder(BorderFactory.createEmptyBorder(28, 34, 26, 34));
        screen.add(header(t("join.host.title"), t("join.host.desc")), BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 4, 0);
        form.add(label(t("join.host.game")), c);

        GameCatalog[] hostables = Arrays.stream(GameCatalog.values())
                .filter(GameKeys::supports)
                .toArray(GameCatalog[]::new);
        gameBox = new JComboBox<>(hostables);
        gameBox.setRenderer((list, value, index, selected, focus) -> {
            JLabel cell = new JLabel(value == null ? "" : value.label());
            cell.setOpaque(true);
            cell.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            cell.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            cell.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
            return cell;
        });
        gameBox.setFont(Skin.font(Font.PLAIN, 14));
        c.gridy = 1;
        form.add(gameBox, c);

        // 所有玩法都有「玩家数」与 6 个观战位；可选范围由该玩法真正能上桌的人数决定
        playersRow = new JPanel(new java.awt.BorderLayout(8, 2));
        playersRow.setOpaque(false);
        JPanel playersTop = new JPanel(new java.awt.BorderLayout(8, 0));
        playersTop.setOpaque(false);
        playersTop.add(label(t("join.host.players")), java.awt.BorderLayout.WEST);
        playersBox = new JComboBox<>();
        playersBox.setFont(Skin.font(Font.PLAIN, 13));
        playersTop.add(playersBox, java.awt.BorderLayout.CENTER);
        playersHint = hint(" ");
        playersRow.add(playersTop, java.awt.BorderLayout.NORTH);
        playersRow.add(playersHint, java.awt.BorderLayout.SOUTH);
        c.gridy = 2;
        c.insets = new Insets(12, 0, 4, 0);
        form.add(playersRow, c);

        c.gridy = 3;
        c.insets = new Insets(14, 0, 4, 0);
        form.add(label(t("join.host.password")), c);
        hostPassword = field();
        c.gridy = 4;
        c.insets = new Insets(0, 0, 4, 0);
        form.add(hostPassword, c);
        c.gridy = 5;
        form.add(hint(t("join.host.passwordHint")), c);
        c.gridy = 6;
        c.insets = new Insets(10, 0, 0, 0);
        hostStatus = new JLabel(" ");
        hostStatus.setFont(Skin.font(Font.PLAIN, 12));
        hostStatus.setForeground(new Color(168, 62, 44));
        form.add(hostStatus, c);

        gameBox.addActionListener(e -> syncPlayerChoices());
        syncPlayerChoices();

        screen.add(centeredCard(form, 470, 316), BorderLayout.CENTER);

        JPanel actions = new JPanel(new BorderLayout());
        actions.setOpaque(false);
        actions.add(linkButton("← " + t("join.back"), () -> cards.show(screens, "choice")), BorderLayout.WEST);
        JButton create = new WoodButton(t("join.host.action"));
        create.addActionListener(e -> {
            GameCatalog selected = (GameCatalog) gameBox.getSelectedItem();
            if (selected == null || !GameKeys.supports(selected)) {
                hostStatus.setText(t("room.unsupported"));
                return;
            }
            int players = playersBox.getSelectedItem() == null
                    ? 2 : (Integer) playersBox.getSelectedItem();
            choice = new Choice(Kind.HOST_ROOM, null, hostPassword.getText(), selected, players);
            dispose();
        });
        actions.add(create, BorderLayout.EAST);
        screen.add(actions, BorderLayout.SOUTH);
        hostPassword.addActionListener(e -> create.doClick());
        return screen;
    }

    /** 按所选玩法重建「玩家数」下拉：麻将 2~12，其它玩法只有 2（观战位固定 6 个）。 */
    private void syncPlayerChoices() {
        GameCatalog selected = (GameCatalog) gameBox.getSelectedItem();
        int max = com.example.gosim.net.GameKeys.maxPlayers(selected);
        int keep = playersBox.getSelectedItem() == null ? max : (Integer) playersBox.getSelectedItem();
        playersBox.removeAllItems();
        for (int i = 2; i <= max; i++) {
            playersBox.addItem(i);
        }
        playersBox.setSelectedItem(Math.max(2, Math.min(keep, max)));
        playersBox.setEnabled(max > 2);
        playersHint.setText(t("join.host.playersHint", max,
                com.example.gosim.net.MultiplayerSession.MAX_SPECTATORS));
        playersRow.revalidate();
        playersRow.repaint();
    }

    // ---------------------------------------------------------------- 组件

    /** 把表单装进一块半透明深色玻璃卡片，宽度固定，避免输入框横贯整屏。 */
    private JPanel centeredCard(JPanel form, int width, int height) {
        JPanel card = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(28, 18, 10, 170));
                    g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 14, 14));
                    g2.setColor(new Color(186, 140, 74, 150));
                    g2.setStroke(new BasicStroke(1f));
                    g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2, getHeight() - 2, 14, 14));
                } finally {
                    g2.dispose();
                }
                super.paintComponent(g);
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        card.add(form, BorderLayout.CENTER);
        card.setPreferredSize(new Dimension(width, height));

        JPanel holder = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 8));
        holder.setOpaque(false);
        holder.add(card);
        return holder;
    }

    private JPanel header(String title, String subtitle) {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel name = new JLabel(title);
        name.setFont(Skin.pieceFont(Font.BOLD, 30));
        name.setForeground(CREAM);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel lead = new JLabel(subtitle);
        lead.setFont(Skin.font(Font.PLAIN, 13));
        lead.setForeground(new Color(226, 208, 178));
        lead.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(name);
        panel.add(Box.createVerticalStrut(4));
        panel.add(lead);
        return panel;
    }

    private JPanel footer(String hint, boolean withCancel, Runnable onCancel) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        JLabel label = new JLabel(hint);
        label.setFont(Skin.font(Font.PLAIN, 12));
        label.setForeground(new Color(226, 208, 178, 220));
        panel.add(label, BorderLayout.WEST);
        if (withCancel) {
            panel.add(linkButton(t("common.cancel"), onCancel), BorderLayout.EAST);
        }
        return panel;
    }

    private JPanel optionCard(int icon, String title, String desc, Runnable onClick) {
        JPanel card = new JPanel(new BorderLayout(14, 0)) {
            private boolean hover;

            {
                setOpaque(false);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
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

                    @Override
                    public void mouseReleased(MouseEvent e) {
                        if (e.getX() >= 0 && e.getY() >= 0 && e.getX() < getWidth() && e.getY() < getHeight()) {
                            onClick.run();
                        }
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int w = getWidth();
                    int h = getHeight();
                    g2.setColor(hover ? CARD_HOVER : CARD);
                    g2.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 14, 14));
                    g2.setColor(hover ? GOLD : new Color(196, 172, 132));
                    g2.setStroke(new BasicStroke(hover ? 2f : 1f));
                    g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 2, h - 2, 14, 14));
                } finally {
                    g2.dispose();
                }
                super.paintComponent(g);
            }
        };
        card.setOpaque(false);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));

        JPanel iconHolder = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(60, 40, 22));
                    g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
                    g2.setColor(new Color(226, 190, 126));
                    paintIcon(g2, icon);
                } finally {
                    g2.dispose();
                }
            }
        };
        iconHolder.setOpaque(false);
        iconHolder.setPreferredSize(new Dimension(52, 52));
        card.add(iconHolder, BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel name = new JLabel(title);
        name.setFont(Skin.font(Font.BOLD, 17));
        name.setForeground(INK);
        JLabel sub = new JLabel(desc);
        sub.setFont(Skin.font(Font.PLAIN, 12));
        sub.setForeground(DIM);
        text.add(name);
        text.add(Box.createVerticalStrut(5));
        text.add(sub);
        card.add(text, BorderLayout.CENTER);

        JLabel arrow = new JLabel("›");
        arrow.setFont(Skin.font(Font.BOLD, 26));
        arrow.setForeground(new Color(150, 120, 78));
        arrow.setHorizontalAlignment(SwingConstants.RIGHT);
        card.add(arrow, BorderLayout.EAST);
        return card;
    }

    /** 三个图标：存档（文件夹）、加入（双人）、创建（信号塔）。 */
    private static void paintIcon(Graphics2D g, int kind) {
        int s = 24;
        g.translate((52 - s) / 2.0, (52 - s) / 2.0);
        switch (kind) {
            case 0 -> {
                Path2D folder = new Path2D.Float();
                folder.moveTo(1, 5);
                folder.lineTo(9, 5);
                folder.lineTo(11, 8);
                folder.lineTo(23, 8);
                folder.lineTo(23, 20);
                folder.lineTo(1, 20);
                folder.closePath();
                g.fill(folder);
            }
            case 1 -> {
                g.fill(new Ellipse2D.Float(3, 3, 8, 8));
                g.fill(new Ellipse2D.Float(13, 3, 8, 8));
                g.fill(new RoundRectangle2D.Float(1, 12, 12, 10, 8, 8));
                g.fill(new RoundRectangle2D.Float(11, 12, 12, 10, 8, 8));
            }
            default -> {
                g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Ellipse2D.Float(9, 17, 6, 6));
                g.drawArc(-1, 7, 26, 26, 45, 90);
                g.drawArc(3, 11, 18, 18, 45, 90);
            }
        }
    }

    private JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 6));
        label.setFont(Skin.font(Font.BOLD, 12));
        label.setForeground(new Color(238, 222, 192));
        return label;
    }

    private JLabel hint(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Skin.font(Font.PLAIN, 11));
        label.setForeground(new Color(206, 186, 156));
        return label;
    }

    private JTextField field() {
        JTextField field = new JTextField();
        field.setFont(Skin.font(Font.PLAIN, 14));
        field.setForeground(INK);
        field.setBackground(new Color(255, 250, 240));
        field.setCaretColor(INK);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(176, 146, 100), 1),
                BorderFactory.createEmptyBorder(7, 9, 7, 9)));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        return field;
    }

    private JButton linkButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(Skin.font(Font.PLAIN, 13));
        button.setForeground(new Color(226, 208, 178));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.run());
        return button;
    }

    /** 深木金边主按钮，与大厅匾额同一套配色。 */
    private static final class WoodButton extends JButton {
        private boolean hover;

        WoodButton(String text) {
            super(text);
            setFont(Skin.font(Font.BOLD, 14));
            setForeground(new Color(248, 232, 202));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(9, 22, 9, 22));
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
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(hover ? new Color(96, 62, 34) : new Color(66, 42, 24));
                g2.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 10, 10));
                g2.setColor(hover ? new Color(246, 214, 156) : new Color(186, 140, 74));
                g2.setStroke(new BasicStroke(1.4f));
                g2.draw(new RoundRectangle2D.Float(0.7f, 0.7f, w - 2, h - 2, 10, 10));
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** 背景：主菜单图 + 深色纱罩，保证表单文字对比度。 */
    private final class Backdrop extends JPanel {
        Backdrop() {
            setLayout(new BorderLayout());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                if (background != null) {
                    Skin.drawCover(g2, background, getWidth(), getHeight());
                } else {
                    g2.setColor(new Color(58, 40, 24));
                    g2.fillRect(0, 0, getWidth(), getHeight());
                }
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.66f));
                g2.setColor(new Color(30, 20, 12));
                g2.fillRect(0, 0, getWidth(), getHeight());
            } finally {
                g2.dispose();
            }
        }
    }

    private static BufferedImage loadBackground() {
        try (InputStream in = JoinGameDialog.class.getResourceAsStream("/Main_menu.png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }
}
