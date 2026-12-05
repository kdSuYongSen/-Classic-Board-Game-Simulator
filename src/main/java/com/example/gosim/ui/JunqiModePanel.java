package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;

import com.example.gosim.chess.PieceColor;
import com.example.gosim.junqi.*;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * 单个军棋玩法面板：一种玩法一个实例，各自持有独立的对局状态。
 * 由 {@link JunqiPanel} 以标签页形式组合三种玩法。
 */
public final class JunqiModePanel extends JPanel {

    private final JunqiGame.Mode mode;
    private final Runnable onChange;
    private JunqiGame game;
    private final JLabel statusLabel = new JLabel();
    private final JTextArea logArea = new JTextArea(5, 24);
    private final JButton newButton = new JButton(t("junqi.newGame"));
    private final JButton aiButton = new JButton(t("junqi.aiAct"));
    private final AutoAiToggle autoAi;
    private int selectedRow = -1, selectedCol = -1;
    private List<int[]> currentReachable = List.of();
    /** 本地执子：单机红方，联机时客人执黑。 */
    private PieceColor playerColor = PieceColor.RED;
    /** 联机权威链路；非空时本地只发意图。 */
    private com.example.gosim.junqi.JunqiAuthority authority;

    public JunqiModePanel(JunqiGame.Mode mode, Runnable onChange) {
        this.mode = mode;
        this.onChange = onChange;
        setLayout(new BorderLayout(6, 6));
        buildUI();
        autoAi = new AutoAiToggle(aiButton, this::isAiTurn, this::doAiMove);
        startGame();
    }

    private void buildUI() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        String tip = t("junqi.tip." + mode.name());
        top.add(new JLabel(tip));
        top.add(Box.createHorizontalStrut(12));
        top.add(newButton);
        top.add(aiButton);
        add(top, BorderLayout.NORTH);

        add(new JScrollPane(new CenterPanel(new BoardCanvas())), BorderLayout.CENTER);

        // 状态 + 记录：状态在底部，记录放右侧，避免竖向堆叠把棋盘挤出屏幕
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        add(statusLabel, BorderLayout.SOUTH);
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(210, 120));
        logScroll.setBorder(BorderFactory.createTitledBorder(t("junqi.log")));
        add(logScroll, BorderLayout.EAST);

        newButton.addActionListener(e -> startGame());
    }

    /** 当前是否轮到 AI（联机/终局不走）。 */
    private boolean isAiTurn() {
        return authority == null && game != null
                && game.phase() == JunqiGame.Phase.PLAYING
                && game.current() == playerColor.opposite();
    }

    /** AI 走一步；持续模式由 {@link AutoAiToggle} 在每次 refresh 后续上。 */
    private void doAiMove() {
        if (!isAiTurn()) return;
        log(game.aiAct().message());
        repaint();
        refreshStatus();
    }

    /** 离开本玩法时停掉自动走子计时。 */
    public void stopAutoAi() { autoAi.setOn(false); }

    /** 开新局（仅重置本标签页的对局）。 */
    public void startGame() {
        game = new JunqiGame(mode);
        selectedRow = selectedCol = -1;
        currentReachable = List.of();
        logArea.setText("");
        log(t("junqi.start", modeLabel()));
        refreshStatus();
        repaint();
    }

    private String modeLabel() {
        return t("junqi.mode." + mode.name());
    }

    private void log(String msg) {
        if (msg == null || msg.isBlank()) return;
        logArea.append(msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void refreshStatus() {
        // 轮到人时也可能「无子可动」：先让对局把这盘判掉，别停在一个谁都动不了的棋盘上。
        // 联机时结果由房主裁决，客人这边只照快照渲染，不自行判负。
        if (authority == null) {
            game.settleIfStuck();
        }
        String turn = game.phase() == JunqiGame.Phase.FINISHED
                ? t("junqi.finished", game.winner() == null ? t("common.none") : game.winner().label())
                : t("junqi.turn", game.current().label());
        String action = game.round() == 0 ? t("junqi.startStatus", modeLabel()) : game.lastAction();
        statusLabel.setText(t("junqi.status", game.round(), turn, action));
        autoAi.refresh(isAiTurn());
        if (onChange != null) onChange.run();
    }

    /** 本页对局是否已结束。 */
    public boolean isFinished() {
        return game != null && game.phase() == JunqiGame.Phase.FINISHED;
    }

    /** 供外部（MainFrame）查询当前对局状态。 */
    /**
     * 接入联机权威对局：面板改用权威对象里的棋盘渲染（客人那边是被快照还原出来的视图）。
     */
    public void setAuthority(com.example.gosim.junqi.JunqiAuthority authority) {
        this.authority = authority;
        if (authority == null) {
            return;
        }
        this.game = authority.game();
        this.playerColor = authority.localColor();
        autoAi.setOn(false);
        aiButton.setVisible(false);   // 联机里对面是真人，没有 AI 方
        refreshStatus();
        repaint();
    }

    /** 收到权威快照后刷新。 */
    public void refreshRemote() {
        refreshStatus();
        repaint();
    }

    public JunqiGame game() { return game; }
    public JunqiGame.Mode mode() { return mode; }

    /** 棋盘绘制与交互。 */
    private final class BoardCanvas extends JPanel {
        private static final int CELL = 40;
        private static final int MARGIN = 16;

        BoardCanvas() {
            setBackground(new Color(238, 231, 214));
            setPreferredSize(new Dimension(MARGIN * 2 + CELL * 5, MARGIN * 2 + CELL * 12));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    onBoardClick(e);
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                JunqiBoard board = game.board();
                int boardW = CELL * JunqiBoard.COLS;
                int boardH = CELL * JunqiBoard.ROWS;

                // 木框 + 投影：棋盘从背景中浮起
                Skin.shadowRect(g2, MARGIN - 4, MARGIN - 4, boardW + 8, boardH + 8, 4, 55);
                g2.setColor(new Color(112, 84, 56));
                g2.fillRoundRect(MARGIN - 7, MARGIN - 7, boardW + 14, boardH + 14, 10, 10);
                g2.setColor(new Color(250, 243, 227));
                g2.fillRect(MARGIN - 2, MARGIN - 2, boardW + 4, boardH + 4);

                for (int r = 0; r < JunqiBoard.ROWS; r++) {
                    for (int c = 0; c < JunqiBoard.COLS; c++) {
                        int x = MARGIN + c * CELL, y = MARGIN + r * CELL;
                        JunqiBoard.CellType t = board.cellType(r, c);
                        // 每格轻微上亮下暗，避免整片死板的纯色
                        Color top;
                        Color bottom;
                        switch (t) {
                            case RAILWAY -> {
                                top = new Color(228, 239, 250);
                                bottom = new Color(196, 214, 234);
                            }
                            case CAMP_HEADQUARTER -> {
                                top = new Color(255, 243, 205);
                                bottom = new Color(238, 211, 158);
                            }
                            case CAMP -> {
                                top = new Color(240, 216, 186);
                                bottom = new Color(214, 180, 148);
                            }
                            default -> {
                                top = new Color(252, 246, 231);
                                bottom = new Color(236, 225, 202);
                            }
                        }
                        g2.setPaint(new GradientPaint(x, y, top, x, y + CELL, bottom));
                        g2.fillRect(x, y, CELL, CELL);
                        g2.setColor(new Color(120, 100, 70, 100));
                        g2.setStroke(new BasicStroke(0.8f));
                        g2.drawRect(x, y, CELL, CELL);

                        if (t == JunqiBoard.CellType.RAILWAY) {
                            drawRail(g2, board, r, c, x, y);
                        } else if (t == JunqiBoard.CellType.CAMP) {
                            g2.setColor(new Color(168, 118, 78, 110));
                            g2.setStroke(new BasicStroke(1.4f));
                            int d = CELL / 3;
                            g2.drawOval(x + CELL / 2 - d, y + CELL / 2 - d, d * 2, d * 2);
                        }

                        final int rr = r, cc = c;
                        if (currentReachable.stream().anyMatch(p -> p[0] == rr && p[1] == cc)) {
                            g2.setColor(new Color(96, 196, 110, 120));
                            g2.fillRoundRect(x + 3, y + 3, CELL - 6, CELL - 6, 8, 8);
                        }
                        if (r == selectedRow && c == selectedCol) {
                            g2.setColor(new Color(255, 208, 70, 150));
                            g2.fillRoundRect(x + 2, y + 2, CELL - 4, CELL - 4, 8, 8);
                        }

                        JunqiPiece p = board.get(r, c);
                        if (p != null) {
                            drawPiece(g2, p, x, y, game.hiddenFor(r, c, playerColor));
                        }
                    }
                }

                // 前线：略深的分界线，强化“河”一样的对峙感
                g2.setColor(new Color(120, 80, 50, 150));
                g2.setStroke(new BasicStroke(1.6f));
                g2.drawLine(MARGIN, MARGIN + CELL * 6, MARGIN + boardW, MARGIN + CELL * 6);
            } finally {
                g2.dispose();
            }
        }

        /** 铁路：朝相邻铁路格画双线轨道，中心加节点，比单横线更像铁路。 */
        private void drawRail(Graphics2D g2, JunqiBoard board, int r, int c, int x, int y) {
            int mid = CELL / 2;
            int gap = 3;
            g2.setColor(new Color(96, 128, 164, 180));
            g2.setStroke(new BasicStroke(1.1f));
            if (c > 0 && board.cellType(r, c - 1) == JunqiBoard.CellType.RAILWAY) {
                g2.drawLine(x, y + mid - gap, x + mid, y + mid - gap);
                g2.drawLine(x, y + mid + gap, x + mid, y + mid + gap);
            }
            if (c < JunqiBoard.COLS - 1 && board.cellType(r, c + 1) == JunqiBoard.CellType.RAILWAY) {
                g2.drawLine(x + mid, y + mid - gap, x + CELL, y + mid - gap);
                g2.drawLine(x + mid, y + mid + gap, x + CELL, y + mid + gap);
            }
            if (r > 0 && board.cellType(r - 1, c) == JunqiBoard.CellType.RAILWAY) {
                g2.drawLine(x + mid - gap, y, x + mid - gap, y + mid);
                g2.drawLine(x + mid + gap, y, x + mid + gap, y + mid);
            }
            if (r < JunqiBoard.ROWS - 1 && board.cellType(r + 1, c) == JunqiBoard.CellType.RAILWAY) {
                g2.drawLine(x + mid - gap, y + mid, x + mid - gap, y + CELL);
                g2.drawLine(x + mid + gap, y + mid, x + mid + gap, y + CELL);
            }
            g2.setColor(new Color(96, 128, 164, 220));
            g2.fillRect(x + mid - 2, y + mid - 2, 4, 4);
        }

        /** 棋子：立体圆子 + 投影 + 高光；暗子用深色盘面加问号。 */
        private void drawPiece(Graphics2D g2, JunqiPiece p, int x, int y, boolean hidden) {
            int d = CELL - 7;
            int left = x + (CELL - d) / 2;
            int top = y + (CELL - d) / 2;
            float cx = x + CELL / 2f;
            float cy = y + CELL / 2f;
            Skin.shadowOval(g2, left + 1, top + 2, d, d, 2, 60);
            if (hidden) {
                g2.setPaint(Skin.sphere(cx, cy, d / 2f,
                        new Color(148, 154, 176), new Color(94, 100, 124), new Color(42, 46, 66)));
                g2.fillOval(left, top, d, d);
                g2.setColor(new Color(255, 255, 255, 40));
                g2.setStroke(new BasicStroke(1f));
                g2.drawOval(left + 3, top + 3, d - 6, d - 6);
                Skin.gloss(g2, cx, cy, d / 2f, 45);
                drawCentered(g2, "?", cx, cy, Color.WHITE, Skin.font(Font.BOLD, 17));
                return;
            }
            Color base = p.color() == PieceColor.RED ? new Color(198, 52, 48) : new Color(46, 60, 94);
            g2.setPaint(Skin.sphere(cx, cy, d / 2f,
                    Skin.mix(base, Color.WHITE, 0.38), base, Skin.mix(base, Color.BLACK, 0.42)));
            g2.fillOval(left, top, d, d);
            g2.setColor(Skin.alpha(Color.BLACK, 90));
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawOval(left, top, d, d);
            Skin.gloss(g2, cx, cy, d / 2f, 60);
            drawCentered(g2, p.kind().shortName(), cx, cy, Color.WHITE, Skin.font(Font.BOLD, 15));
        }

        private void drawCentered(Graphics2D g2, String text, float cx, float cy, Color color, Font font) {
            g2.setFont(font);
            FontMetrics fm = g2.getFontMetrics();
            int tx = Math.round(cx - fm.stringWidth(text) / 2f);
            int ty = Math.round(cy + (fm.getAscent() - fm.getDescent()) / 2f);
            g2.setColor(new Color(0, 0, 0, 90));
            g2.drawString(text, tx + 1, ty + 1);
            g2.setColor(color);
            g2.drawString(text, tx, ty);
        }

        private void onBoardClick(MouseEvent e) {
            // 判定按棋子贴图：棋子直径是 CELL-7，画在格子中央。
            // 以格子左上角起算整格会让点在图形偏上时落空，
            // 也不该让空白格边缘也算命中。
            List<HitTest.Target> cells = new ArrayList<>(
                    JunqiBoard.ROWS * JunqiBoard.COLS);
            // 判定区取半格：相邻格子的判定区在中线相接，
            // 既不重叠、也不留「点了没反应」的死区。
            double spriteRadius = CELL / 2.0;
            for (int r = 0; r < JunqiBoard.ROWS; r++) {
                for (int c = 0; c < JunqiBoard.COLS; c++) {
                    cells.add(HitTest.circle(MARGIN + c * CELL + CELL / 2.0,
                            MARGIN + r * CELL + CELL / 2.0, spriteRadius, r * JunqiBoard.COLS + c));
                }
            }
            HitTest.Target hit = HitTest.pick(e.getX(), e.getY(), cells, spriteRadius);
            if (hit == null) return;
            int index = (Integer) hit.id;
            int c = index % JunqiBoard.COLS;
            int r = index / JunqiBoard.COLS;
            if (game.phase() != JunqiGame.Phase.PLAYING) return;
            if (game.current() != playerColor) { log(t("junqi.waitAi")); return; }

            JunqiPiece clicked = game.board().get(r, c);
            if (game.mode() == JunqiGame.Mode.FANQI && clicked != null && !clicked.revealed()) {
                if (authority != null) {
                    // 联机：翻棋由房主裁决，客人只表达「我要翻这格」
                    authority.perform("flip|" + r + "|" + c);
                    refreshStatus();
                    repaint();
                    return;
                }
                JunqiGame.MoveResult res = game.flip(r, c);
                if (res.ok()) {
                    SoundController.get().play(SoundEffect.STONE);
                }
                log(res.message());
                refreshStatus();
                repaint();
                return;
            }
            if (clicked != null && clicked.color() == playerColor) {
                selectedRow = r;
                selectedCol = c;
                currentReachable = JunqiRules.reachable(game.board(), r, c);
                repaint();
                return;
            }
            if (selectedRow >= 0) {
                if (authority != null) {
                    authority.perform("move|" + selectedRow + "|" + selectedCol + "|" + r + "|" + c);
                    selectedRow = selectedCol = -1;
                    currentReachable = List.of();
                    refreshStatus();
                    repaint();
                    return;
                }
                JunqiGame.MoveResult res = game.move(selectedRow, selectedCol, r, c);
                if (res.ok()) {
                    SoundController.get().play(res.attack() != null
                            ? SoundEffect.CAPTURE : SoundEffect.STONE);
                }
                log(res.message());
                selectedRow = selectedCol = -1;
                currentReachable = List.of();
                refreshStatus();
                repaint();
            }
        }
    }
}
