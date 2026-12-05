package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;

import com.example.gosim.flight.*;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/** 飞行棋面板：绘制十字/方形棋盘、四色基地与飞机，支持玩家红方掷骰走子、三方 AI。 */
public final class FlightPanel extends JPanel {

    private final Runnable onChange;
    private FlightGame game;
    private final JLabel statusLabel = new JLabel();
    private final JTextArea logArea = new JTextArea(4, 22);
    private final JButton rollButton = new JButton(t("flight.roll"));
    private final JButton aiButton = new JButton(t("flight.aiAct"));
    private final AutoAiToggle autoAi;
    /** 本地执子颜色：单机是红方，联机时客人执蓝。 */
    private FlightColor playerColor = FlightColor.RED;
    /** 联机权威链路；非空时本地只发意图，结果由房主裁决。 */
    private FlightAuthority authority;

    public FlightPanel(Runnable onChange) {
        this.onChange = onChange;
        setLayout(new BorderLayout(6, 6));
        buildUI();
        autoAi = new AutoAiToggle(aiButton, this::isAiTurn, this::doAiMove);
        newGame();
    }

    public FlightPanel() { this(null); }

    private void buildUI() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        top.add(new JLabel(t("flight.tip")));
        top.add(Box.createHorizontalStrut(10));
        top.add(new JButton(t("flight.newGame")) {{ addActionListener(e -> newGame()); }});
        top.add(rollButton);
        top.add(aiButton);
        add(top, BorderLayout.NORTH);

        add(new JScrollPane(new CenterPanel(new BoardCanvas())), BorderLayout.CENTER);

        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        add(statusLabel, BorderLayout.SOUTH);
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(190, 110));
        logScroll.setBorder(BorderFactory.createTitledBorder(t("flight.log")));
        add(logScroll, BorderLayout.EAST);

        rollButton.addActionListener(e -> {
            if (authority != null) {
                // 联机：骰子由房主掷，这里只表达「我要掷」
                authority.perform("roll");
                refresh();
                return;
            }
            game.roll();
            SoundController.get().play(SoundEffect.DICE);
            log(t("flight.rolled", game.dice()));
            refresh();
        });
    }

    /** 当前是否轮到 AI（联机/终局不走）。 */
    private boolean isAiTurn() {
        return authority == null && game != null && !game.isFinished()
                && game.current() != playerColor;
    }

    /** AI 走一步；持续模式由 {@link AutoAiToggle} 在每次 refresh 后续上。 */
    private void doAiMove() {
        if (!isAiTurn()) return;
        FlightColor before = game.current();
        int rollsBefore = game.rollCount();
        game.aiAct();
        if (game.rollCount() > rollsBefore) {
            SoundController.get().play(SoundEffect.DICE);
        }
        log(t("flight.aiAction", before.label(), game.lastAction()));
        refresh();
    }

    /** 离开本玩法时停掉自动走子计时。 */
    public void stopAutoAi() { autoAi.setOn(false); }

    public void newGame() {
        game = new FlightGame();
        logArea.setText("");
        log(t("flight.newGameLog"));
        refresh();
    }

    public boolean isFinished() { return game != null && game.isFinished(); }

    /**
     * 接入联机权威对局。
     * <p>面板改用权威对象里的对局实例渲染：客人那边这个实例是被房主广播的快照还原出来的。</p>
     */
    public void setAuthority(FlightAuthority authority) {
        this.authority = authority;
        if (authority == null) {
            return;
        }
        this.game = authority.game();
        this.playerColor = authority.localColor();
        autoAi.setOn(false);
        aiButton.setVisible(false);   // 联机里没有 AI 方
        refresh();
    }

    /** 本地执子颜色（联机验证用）。 */
    public FlightColor currentColor() {
        return playerColor;
    }

    /** 联机下刷新（收到权威快照后调用）。 */
    public void refreshRemote() {
        refresh();
    }

    private void log(String msg) {
        if (msg == null || msg.isBlank()) return;
        logArea.append(msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void refresh() {
        boolean playerTurn = game.current() == playerColor && !game.isFinished();
        StringBuilder prog = new StringBuilder();
        for (FlightColor c : FlightColor.values()) {
            prog.append(c.label()).append(playerColor == c ? t("flight.you") : "").append(":")
                    .append(game.finishedCount(c)).append("/4  ");
        }
        String turn = game.isFinished()
                ? t("flight.winner", game.winner() == null ? t("common.none") : game.winner().label())
                : t("flight.turn", game.current().label());
        String action = game.round() <= 1 ? t("flight.startStatus") : game.lastAction();
        statusLabel.setText(t("flight.status", game.round(), turn,
                game.dice() == 0 ? "-" : game.dice(), prog.toString(), action));
        // 掷过一次就必须先走子（或由引擎自动轮空），不能反复重掷挑点数
        rollButton.setEnabled(playerTurn && game.dice() == 0);
        autoAi.refresh(isAiTurn());
        repaint();
        if (onChange != null) onChange.run();
    }

    private final class BoardCanvas extends JPanel {
        private static final int CELL = 34;
        private static final int MARGIN = 16;

        BoardCanvas() {
            setBackground(new Color(245, 240, 225));
            // 每个格子占 CELL 宽，需算满 GRID 个格子（不是 GRID-1），否则底/右格被裁剪
            int side = MARGIN * 2 + CELL * FlightLayout.GRID;
            setPreferredSize(new Dimension(side, side));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { onBoardClick(e); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                // 棋布底色：暖色渐变 + 中心柔光
                g2.setPaint(new GradientPaint(0, 0, new Color(250, 245, 232), 0, getHeight(), new Color(230, 218, 194)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(getWidth() / 2f, getHeight() / 2f),
                        Math.max(getWidth(), getHeight()) * 0.62f, new float[]{0f, 1f},
                        new Color[]{new Color(255, 255, 255, 70), new Color(255, 255, 255, 0)}));
                g2.fillRect(0, 0, getWidth(), getHeight());

                // 四角基地：合并成一整块半透明底座
                FlightColor[] order = {FlightColor.RED, FlightColor.YELLOW, FlightColor.BLUE, FlightColor.GREEN};
                for (FlightColor c : order) {
                    int minR = Integer.MAX_VALUE, minC = Integer.MAX_VALUE, maxR = -1, maxC = -1;
                    for (int[] slot : FlightLayout.baseSlots(c)) {
                        minC = Math.min(minC, slot[0]);
                        maxC = Math.max(maxC, slot[0]);
                        minR = Math.min(minR, slot[1]);
                        maxR = Math.max(maxR, slot[1]);
                    }
                    int x = MARGIN + minC * CELL;
                    int y = MARGIN + minR * CELL;
                    int w = (maxC - minC + 1) * CELL;
                    int h = (maxR - minR + 1) * CELL;
                    g2.setColor(Skin.alpha(colorOf(c), 42));
                    g2.fillRoundRect(x - 6, y - 6, w + 12, h + 12, 22, 22);
                    g2.setColor(Skin.alpha(colorOf(c), 95));
                    g2.setStroke(new BasicStroke(1.4f));
                    g2.drawRoundRect(x - 6, y - 6, w + 12, h + 12, 22, 22);
                }

                // 52 格环形航线，每 13 格一色
                for (int i = 0; i < 52; i++) {
                    int[] rc = FlightLayout.ring(i);
                    int x = MARGIN + rc[0] * CELL;
                    int y = MARGIN + rc[1] * CELL;
                    FlightColor seg = FlightColor.values()[i / 13];
                    Color base = colorOf(seg);
                    g2.setPaint(new GradientPaint(x, y, Skin.mix(base, Color.WHITE, 0.55),
                            x, y + CELL, Skin.mix(base, Color.WHITE, 0.22)));
                    g2.fillRoundRect(x + 2, y + 2, CELL - 4, CELL - 4, 9, 9);
                    g2.setColor(Skin.alpha(base, 170));
                    g2.setStroke(new BasicStroke(1f));
                    g2.drawRoundRect(x + 2, y + 2, CELL - 4, CELL - 4, 9, 9);
                }

                // 四色终点通道
                for (FlightColor c : FlightColor.values()) {
                    for (int s = 0; s < FlightLayout.HOME_LEN; s++) {
                        int[] rc = FlightLayout.homeLane(c, s);
                        int x = MARGIN + rc[0] * CELL;
                        int y = MARGIN + rc[1] * CELL;
                        Color base = colorOf(c);
                        g2.setPaint(new GradientPaint(x, y, Skin.mix(base, Color.WHITE, 0.6),
                                x, y + CELL, Skin.mix(base, Color.WHITE, 0.3)));
                        g2.fillRoundRect(x + 5, y + 5, CELL - 10, CELL - 10, 10, 10);
                        g2.setColor(Skin.alpha(base, 150));
                        g2.setStroke(new BasicStroke(1f));
                        g2.drawRoundRect(x + 5, y + 5, CELL - 10, CELL - 10, 10, 10);
                    }
                }

                // 飞机：球面渐变 + 白圈 + 阴影
                for (FlightColor c : FlightColor.values()) {
                    for (int i = 0; i < 4; i++) {
                        FlightGame.Plane p = game.plane(c, i);
                        int[] rc = FlightLayout.planeCell(p, game);
                        int cx = MARGIN + rc[0] * CELL + CELL / 2;
                        int cy = MARGIN + rc[1] * CELL + CELL / 2;
                        int d = 27;
                        Skin.shadowOval(g2, cx - d / 2 + 1, cy - d / 2 + 2, d, d, 2, 70);
                        Color base = colorOf(c);
                        g2.setPaint(Skin.sphere(cx, cy, d / 2f,
                                Skin.mix(base, Color.WHITE, 0.45), base, Skin.mix(base, Color.BLACK, 0.35)));
                        g2.fillOval(cx - d / 2, cy - d / 2, d, d);
                        g2.setColor(new Color(255, 255, 255, 200));
                        g2.setStroke(new BasicStroke(1.4f));
                        g2.drawOval(cx - d / 2, cy - d / 2, d, d);
                        Skin.gloss(g2, cx, cy, d / 2f, 75);
                        g2.setColor(new Color(40, 30, 20, 150));
                        g2.setFont(Skin.font(Font.BOLD, 12));
                        FontMetrics fm = g2.getFontMetrics();
                        String num = String.valueOf(i + 1);
                        g2.drawString(num, cx - fm.stringWidth(num) / 2, cy + fm.getAscent() / 2 - 2);
                        // 玩家可移动的飞机加金色光圈
                        if (c == playerColor && game.current() == playerColor
                                && game.dice() > 0 && game.canMove(p)) {
                            g2.setColor(new Color(255, 196, 40, 230));
                            g2.setStroke(new BasicStroke(2.6f));
                            g2.drawOval(cx - 17, cy - 17, 34, 34);
                            g2.setColor(new Color(255, 214, 90, 60));
                            g2.fillOval(cx - 17, cy - 17, 34, 34);
                        }
                    }
                }
            } finally { g2.dispose(); }
        }

        private void onBoardClick(MouseEvent e) {
            if (game.isFinished() || game.current() != playerColor) {
                log(game.isFinished() ? t("flight.finished") : t("flight.waitTurn"));
                return;
            }
            if (game.dice() == 0) { log(t("flight.rollFirst")); return; }
            // 找点击位置附近的玩家飞机。
            // 判定区按飞机的贴图大小给（飞机画在格中央，占 0.6 格），
            // 但相邻飞机的判定区不能重叠——挤在基地里时四架飞机挨得很近，
            // 靠「谁近归谁」统一分配才不会点错。
            List<HitTest.Target> planes = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) {
                FlightGame.Plane p = game.plane(playerColor, i);
                int[] rc = FlightLayout.planeCell(p, game);
                double cx = MARGIN + rc[0] * CELL + CELL / 2f;
                double cy = MARGIN + rc[1] * CELL + CELL / 2f;
                // 半格：相邻格的判定区在中线相接，不重叠也不留死区
                planes.add(HitTest.circle(cx, cy, CELL / 2.0, p));
            }
            HitTest.Target hit = HitTest.pick(e.getX(), e.getY(), planes, CELL / 2.0);
            if (hit == null) return;
            FlightGame.Plane chosen = (FlightGame.Plane) hit.id;
            if (!game.canMove(chosen)) {
                log(t("flight.cannotMoveWhy"));
                return;
            }
            if (authority != null) {
                // 联机：只表达「走这架」，由房主裁决后广播结果
                authority.perform("move|" + chosen.index());
                refresh();
                return;
            }
            boolean ok = game.move(chosen);
            log(ok ? game.lastAction() : t("flight.cannotMove"));
            refresh();
        }
    }

    private static Color colorOf(FlightColor c) {
        return switch (c) {
            case RED -> new Color(215, 55, 55);
            case YELLOW -> new Color(225, 185, 40);
            case BLUE -> new Color(55, 105, 200);
            case GREEN -> new Color(50, 165, 90);
        };
    }

    private static Color tint(Color c) {
        return new Color(Math.min(255, c.getRed() + 80),
                Math.min(255, c.getGreen() + 80), Math.min(255, c.getBlue() + 80));
    }
}
