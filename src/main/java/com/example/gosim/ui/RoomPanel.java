package com.example.gosim.ui;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

/**
 * 对局界面里的房间信息牌：房间号、密码（可改）、我方座位、对手连接状态。
 * <p>只在联机时显示；房主可以改密码，客人只能看。房间号一键复制，方便口头/聊天报给好友。</p>
 */
public final class RoomPanel extends JPanel {

    private static final Color BG = new Color(30, 20, 12, 236);
    private static final Color GOLD = new Color(186, 140, 74);
    private static final Color CREAM = new Color(244, 228, 199);
    private static final Color DIM = new Color(196, 176, 146);

    private final JLabel roleLabel = new JLabel();
    private final JLabel codeLabel = new JLabel();
    private final JLabel passwordLabel = new JLabel();
    private final JLabel seatLabel = new JLabel();
    private final JLabel peerLabel = new JLabel();
    private final JLabel statusLabel = new JLabel();
    private final JLabel cryptoLabel = new JLabel(t("room.encrypted"));
    private final JButton changeButton;
    private boolean host;

    public RoomPanel(Runnable onCopy, Runnable onChangePassword, Runnable onLeave) {
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        setAlignmentX(LEFT_ALIGNMENT);
        setMaximumSize(new Dimension(340, 250));

        JPanel titleRow = new JPanel();
        titleRow.setOpaque(false);
        titleRow.setLayout(new BoxLayout(titleRow, BoxLayout.X_AXIS));
        JLabel title = new JLabel(t("room.title"));
        title.setFont(Skin.font(Font.BOLD, 13));
        title.setForeground(CREAM);
        roleLabel.setFont(Skin.font(Font.BOLD, 10));
        roleLabel.setForeground(new Color(44, 28, 14));
        roleLabel.setBorder(BorderFactory.createEmptyBorder(2, 7, 2, 7));
        titleRow.add(title);
        titleRow.add(Box.createHorizontalGlue());
        titleRow.add(roleLabel);
        add(titleRow);
        add(Box.createVerticalStrut(9));

        add(codeRow(t("room.code"), codeLabel, t("room.copy"), onCopy, true));
        add(Box.createVerticalStrut(6));
        changeButton = link(t("room.change"), onChangePassword);
        add(codeRow(t("room.password"), passwordLabel, null, null, false, changeButton));
        add(Box.createVerticalStrut(6));

        JPanel meta = new JPanel();
        meta.setOpaque(false);
        meta.setLayout(new BoxLayout(meta, BoxLayout.X_AXIS));
        style(seatLabel, 12, DIM);
        style(peerLabel, 12, DIM);
        meta.add(seatLabel);
        meta.add(Box.createHorizontalGlue());
        meta.add(peerLabel);
        add(meta);
        add(Box.createVerticalStrut(4));

        cryptoLabel.setFont(Skin.font(Font.PLAIN, 10));
        cryptoLabel.setForeground(new Color(152, 192, 150));
        JPanel cryptoRow = new JPanel(new java.awt.BorderLayout());
        cryptoRow.setOpaque(false);
        cryptoRow.add(cryptoLabel, java.awt.BorderLayout.CENTER);
        add(cryptoRow);
        add(Box.createVerticalStrut(6));

        statusLabel.setFont(Skin.font(Font.PLAIN, 11));
        statusLabel.setForeground(new Color(214, 194, 164));
        // 用整行容器定位：BoxLayout 会按子项 alignment 归一化，直接设 LEFT 仍可能被居中
        JPanel statusRow = new JPanel(new java.awt.BorderLayout());
        statusRow.setOpaque(false);
        statusRow.add(statusLabel, java.awt.BorderLayout.CENTER);
        add(statusRow);
        add(Box.createVerticalStrut(8));

        JButton leave = link(t("room.leave"), onLeave);
        leave.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        JPanel leaveRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        leaveRow.setOpaque(false);
        leaveRow.add(leave);
        add(leaveRow);
    }

    /** 房间号一行：标签 + 大号房间号 + 右侧动作。 */
    private JPanel codeRow(String caption, JLabel value, String actionText, Runnable action, boolean big) {
        return codeRow(caption, value, actionText, action, big, null);
    }

    private JPanel codeRow(String caption, JLabel value, String actionText, Runnable action,
                           boolean big, JButton extra) {
        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        JLabel label = new JLabel(caption + " ");
        style(label, 11, DIM);
        style(value, big ? 19 : 14, big ? new Color(255, 238, 200) : CREAM);
        row.add(label);
        row.add(value);
        row.add(Box.createHorizontalGlue());
        if (actionText != null && action != null) {
            row.add(link(actionText, action));
        }
        if (extra != null) {
            row.add(extra);
        }
        return row;
    }

    private static void style(JLabel label, int size, Color color) {
        label.setFont(Skin.font(size >= 16 ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
    }

    private static JButton link(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(Skin.font(Font.PLAIN, 11));
        button.setForeground(new Color(226, 190, 126));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setMargin(new java.awt.Insets(0, 4, 0, 0));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (action != null) {
            button.addActionListener(e -> action.run());
        }
        return button;
    }

    /** 填充房间基本信息；password 为空时显示「无密码」。 */
    public void setRoom(String code, String password, boolean host, int seat) {
        setRoom(code, password, host, seat, false);
    }

    /** spectator = true 时座位行显示「观战中」，不暴露座位号。 */
    public void setRoom(String code, String password, boolean host, int seat, boolean spectator) {
        this.host = host;
        codeLabel.setText(code);
        passwordLabel.setText(password == null || password.isEmpty() ? t("room.noPassword") : password);
        changeButton.setVisible(host);
        roleLabel.setText(t(host ? "room.hosting" : "room.joined"));
        roleLabel.setOpaque(true);
        roleLabel.setBackground(host ? new Color(226, 186, 112) : new Color(168, 196, 160));
        seatLabel.setText(spectator
                ? t("room.spectating")
                : t("room.seat") + " " + t("room.seatValue", seat + 1));
        setPeers(host ? 1 : 2, 2);
        revalidate();
        repaint();
    }

    /** 房间号上挂 IP:端口，鼠标悬停即可看到，方便跨网段手动连接。 */
    public void setAddress(String address) {
        codeLabel.setToolTipText(address);
    }

    public void setPassword(String password) {
        passwordLabel.setText(password == null || password.isEmpty() ? t("room.noPassword") : password);
        repaint();
    }

    public void setPeers(int connected, int maxSeats) {
        setPeers(connected, maxSeats, 0, 0);
    }

    /** 带观战人数的版本：麻将房间会显示「玩家 3/12 · 观战 1/6」。 */
    public void setPeers(int connected, int maxSeats, int spectators, int maxSpectators) {
        boolean alone = connected <= 1;
        if (maxSpectators > 0) {
            peerLabel.setText(t("room.players") + " " + connected + "/" + maxSeats
                    + " · " + t("room.spectators") + " " + spectators + "/" + maxSpectators);
        } else {
            peerLabel.setText(t("room.opponent") + " "
                    + t(alone ? "room.opponentWaiting" : "room.opponentConnected")
                    + " " + connected + "/" + maxSeats);
        }
        peerLabel.setForeground(alone ? new Color(210, 170, 120) : new Color(178, 210, 168));
    }

    public void setStatus(String text, boolean error) {
        statusLabel.setText("<html><body style='width:246px'>" + escape(text) + "</body></html>");
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);
        statusLabel.setForeground(error ? new Color(224, 132, 108) : new Color(214, 194, 164));
        revalidate();
    }

    private static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** 侧栏固定 340 宽，这里收紧首选宽度，避免整块面板被视口裁掉右侧。 */
    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        return new Dimension(Math.min(size.width, 340), size.height);
    }

    public boolean isHost() {
        return host;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 12, 12));
            g2.setColor(GOLD);
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2, getHeight() - 2, 12, 12));
        } finally {
            g2.dispose();
        }
        super.paintComponent(g);
    }
}
