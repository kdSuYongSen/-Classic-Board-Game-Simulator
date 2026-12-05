package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;

import com.example.gosim.chess.PieceColor;
import com.example.gosim.checkers.*;
import com.example.gosim.net.GamePayload;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 单种跳棋玩法面板：中国跳棋（六角星）或国际跳棋（10×10 方格）。 */
public final class CheckersModePanel extends JPanel {

    private final CheckersVariant variant;
    private final Runnable onChange;
    private ChineseCheckersGame chinese;
    private InternationalCheckersGame investor;

    private final JLabel statusLabel = new JLabel();
    private final JTextArea logArea = new JTextArea(4, 22);
    private final JButton aiButton = new JButton(t("checkers.aiAct"));
    private final AutoAiToggle autoAi;
    private final JButton newGameButton = new JButton(t("checkers.newGame"));
    /** 本地执子方：单机固定红方；联机按座位（房主红、客人黑）。 */
    private PieceColor playerColor = PieceColor.RED;
    private RemoteLink remote;
    private HexBoard.Cell selectedHex = null;
    private List<HexBoard.Cell> hexReachable = List.of();
    private int selectedSqR = -1, selectedSqC = -1;
    private List<InternationalCheckersGame.Move> squareMoves = List.of();

    public CheckersModePanel(CheckersVariant variant, Runnable onChange) {
        this.variant = variant;
        this.onChange = onChange;
        setLayout(new BorderLayout(6, 6));
        buildUI();
        autoAi = new AutoAiToggle(aiButton, this::isAiTurn, this::doAiMove);
        newGame();
    }

    private void buildUI() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        top.add(new JLabel(variant.description()));
        top.add(Box.createHorizontalStrut(10));
        newGameButton.addActionListener(e -> newGame());
        top.add(newGameButton);
        top.add(aiButton);
        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout());
        if (variant == CheckersVariant.CHINESE) {
            center.add(new JScrollPane(new CenterPanel(new HexCanvas())), BorderLayout.CENTER);
        } else {
            center.add(new JScrollPane(new CenterPanel(new SquareCanvas())), BorderLayout.CENTER);
        }
        add(center, BorderLayout.CENTER);

        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        add(statusLabel, BorderLayout.SOUTH);
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(190, 100));
        logScroll.setBorder(BorderFactory.createTitledBorder(t("checkers.log")));
        add(logScroll, BorderLayout.EAST);
    }

    /** 当前是否轮到 AI（联机与终局都不该自动走）。 */
    private boolean isAiTurn() {
        if (remote != null || isFinished()) return false;
        return variant == CheckersVariant.CHINESE
                ? !chinese.isPlayerTurn(playerColor)
                : !investor.isPlayerTurn(playerColor);
    }

    /** AI 走一步；持续模式由 {@link AutoAiToggle} 在每次 refresh 后续上。 */
    private void doAiMove() {
        if (!isAiTurn()) return;
        if (variant == CheckersVariant.CHINESE) {
            log(chinese.aiAct() ? chinese.lastAction() : t("checkers.noMove"));
        } else {
            log(investor.aiAct() ? investor.lastAction() : t("checkers.noMove"));
        }
        refresh();
    }

    /** 离开本玩法时停掉自动走子计时。 */
    public void stopAutoAi() { autoAi.setOn(false); }

    /**
     * 接入联机：本地执子按座位决定，AI 按钮与本地悔棋式操作全部让位。
     * <p>新局只允许房主发起并广播，否则两边会各自清盘。</p>
     */
    public void setRemoteLink(RemoteLink link) {
        this.remote = link;
        this.playerColor = link != null && !link.isHost() ? PieceColor.BLACK : PieceColor.RED;
        autoAi.setOn(false);
        aiButton.setEnabled(false);
        aiButton.setToolTipText(t("room.noAi"));
        newGameButton.setEnabled(link != null && link.isHost());
        newGameButton.setToolTipText(link != null && !link.isHost() ? t("room.resetByHost") : null);
        refresh();
    }

    /** 联机：应用对方的一手；坏消息直接丢弃。 */
    public boolean applyRemoteMove(String payload) {
        boolean ok;
        if (variant == CheckersVariant.CHINESE) {
            ok = GamePayload.applyCheckers(payload, chinese, null);
        } else {
            ok = GamePayload.applyCheckers(payload, null, investor);
        }
        if (!ok) {
            return false;
        }
        selectedHex = null;
        hexReachable = List.of();
        selectedSqR = selectedSqC = -1;
        squareMoves = List.of();
        log(GamePayload.isReset(payload) ? t("checkers.start", variant.label())
                : (variant == CheckersVariant.CHINESE ? chinese.lastAction() : investor.lastAction()));
        SoundController.get().play(SoundEffect.STONE);
        refresh();
        return true;
    }

    /** 联机：房主广播重置后本地清盘（不能走 newGame 的房主校验）。 */
    public void applyRemoteReset() {
        resetBoard();
    }

    /** 开新局。 */
    public void newGame() {
        if (remote != null) {
            if (!remote.isHost()) {
                log(t("room.resetByHost"));
                return;
            }
            resetBoard();
            remote.sendReset(variant == CheckersVariant.CHINESE ? "cc" : "ic");
            return;
        }
        resetBoard();
    }

    private void resetBoard() {
        if (variant == CheckersVariant.CHINESE) {
            chinese = new ChineseCheckersGame();
        } else {
            investor = new InternationalCheckersGame();
        }
        selectedHex = null;
        hexReachable = List.of();
        selectedSqR = selectedSqC = -1;
        squareMoves = List.of();
        logArea.setText("");
        log(t("checkers.start", variant.label()));
        refresh();
    }

    /**
     * 中国跳棋走一步（点击与自动化共用）：成功就广播、记日志、刷新。
     *
     * @return 是否真的走成了
     */
    boolean playChineseMove(HexBoard.Cell from, HexBoard.Cell to) {
        if (chinese == null || from == null || to == null) {
            return false;
        }
        if (remote != null && !remote.myTurn()) {
            log(t("room.notYourTurn"));
            return false;
        }
        if (!chinese.move(from, to)) {
            log(t("checkers.illegal"));
            return false;
        }
        SoundController.get().play(SoundEffect.STONE);
        if (remote != null) {
            remote.sendMove(GamePayload.encodeChineseCheckers(from, to));
        }
        log(chinese.lastAction());
        selectedHex = null;
        hexReachable = List.of();
        refresh();
        return true;
    }

    /** 国际跳棋走一步（点击与自动化共用）。 */
    boolean playSquareMove(InternationalCheckersGame.Move move) {
        if (investor == null || move == null) {
            return false;
        }
        if (remote != null && !remote.myTurn()) {
            log(t("room.notYourTurn"));
            return false;
        }
        if (!investor.play(move)) {
            log(t("checkers.illegal"));
            return false;
        }
        SoundController.get().play(move.captured().isEmpty() ? SoundEffect.STONE : SoundEffect.CAPTURE);
        if (remote != null) {
            remote.sendMove(GamePayload.encodeInternationalCheckers(move));
        }
        log(investor.lastAction());
        selectedSqR = selectedSqC = -1;
        squareMoves = List.of();
        refresh();
        return true;
    }

    /** 某格上的子（联机回放校验用）。 */
    PieceColor pieceOn(HexBoard.Cell cell) {
        return chinese == null ? null : chinese.pieceAt(cell);
    }

    private void log(String msg) {
        if (msg == null || msg.isBlank()) return;
        logArea.append(msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    /** 当前轮到哪一方（联机里用于判断座位）。 */
    public PieceColor currentColor() {
        return variant == CheckersVariant.CHINESE ? chinese.current() : investor.current();
    }

    /** 本地执子方（单机固定红方；联机客人执黑）。 */
    public PieceColor localColor() {
        return playerColor;
    }

    /** 本页对应的跳棋玩法。 */
    public CheckersVariant variant() { return variant; }

    /** 当前对局是否结束。 */
    public boolean isFinished() {
        return variant == CheckersVariant.CHINESE
                ? (chinese != null && chinese.isFinished())
                : (investor != null && investor.isFinished());
    }

    private void refresh() {
        boolean playerTurn = variant == CheckersVariant.CHINESE
                ? chinese.isPlayerTurn(playerColor)
                : investor.isPlayerTurn(playerColor);
        boolean finished = isFinished();
        String s;
        if (variant == CheckersVariant.CHINESE) {
            String turn = finished
                    ? t("checkers.finished", chinese.winner() == null ? t("common.none") : chinese.winner().label())
                    : t("checkers.turn", chinese.current().label());
            String action = chinese.round() == 0 ? t("checkers.startStatus") : chinese.lastAction();
            s = t("checkers.statusChinese", chinese.round(), turn,
                    chinese.progress(PieceColor.RED), chinese.progress(PieceColor.BLACK), action);
        } else {
            String turn = finished
                    ? t("checkers.finished", investor.winner() == null ? t("common.none") : investor.winner().label())
                    : t("checkers.turn", investor.current().label());
            String action = investor.round() == 0 ? t("checkers.startStatus") : investor.lastAction();
            s = t("checkers.statusInternational", investor.round(), turn,
                    investor.count(PieceColor.RED), investor.count(PieceColor.BLACK), action);
        }
        statusLabel.setText(s);
        autoAi.refresh(remote == null && !finished && !playerTurn);
        repaint();
        if (onChange != null) onChange.run();
    }

    // ---------------------------------------------------------- 中国跳棋棋盘

    private final class HexCanvas extends JPanel {
        private static final int S = 30;      // 六角格步距
        private static final int PAD = 24;
        private double minX, minY, scaleX = 1, scaleY = 1;
        private int offsetX, offsetY;

        HexCanvas() {
            setBackground(new Color(248, 240, 220));
            computeBounds();
            setPreferredSize(new Dimension(600, 560));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { onHexClick(e); }
            });
        }

        private void computeBounds() {
            double loX = Double.MAX_VALUE, hiX = -Double.MAX_VALUE;
            double loY = Double.MAX_VALUE, hiY = -Double.MAX_VALUE;
            for (HexBoard.Cell c : HexBoard.cells()) {
                double x = c.q() + c.r() / 2.0;
                double y = c.r() * Math.sqrt(3) / 2;
                loX = Math.min(loX, x); hiX = Math.max(hiX, x);
                loY = Math.min(loY, y); hiY = Math.max(hiY, y);
            }
            minX = loX; minY = loY;
            int w = getWidth() > 0 ? getWidth() : 600, h = getHeight() > 0 ? getHeight() : 560;
            // 等比缩放：横纵用同一个比例，六角星才不会被拉扁、棋子间距才均匀
            double spanX = Math.max(1e-6, hiX - loX);
            double spanY = Math.max(1e-6, hiY - loY);
            double scale = Math.min((w - PAD * 2) / spanX, (h - PAD * 2) / spanY);
            scaleX = scale;
            scaleY = scale;
            offsetX = (int) Math.round((w - spanX * scale) / 2);
            offsetY = (int) Math.round((h - spanY * scale) / 2);
        }

        /** 相邻六角格中心的间距：用来定判定半径，保证相邻判定区不重叠。 */
        private double hexSpacing() {
            double min = Double.MAX_VALUE;
            for (HexBoard.Cell a : HexBoard.cells()) {
                Point2D pa = toScreen(a);
                for (HexBoard.Cell b : HexBoard.cells()) {
                    if (a == b) {
                        continue;
                    }
                    Point2D pb = toScreen(b);
                    double d = Math.hypot(pa.x - pb.x, pa.y - pb.y);
                    if (d > 1e-6 && d < min) {
                        min = d;
                    }
                }
            }
            return min == Double.MAX_VALUE ? 20 : min;
        }

        private Point2D toScreen(HexBoard.Cell c) {
            double x = (c.q() + c.r() / 2.0 - minX) * scaleX + offsetX;
            double y = (c.r() * Math.sqrt(3) / 2 - minY) * scaleY + offsetY;
            return new Point2D(x, y);
        }

        private record Point2D(double x, double y) { }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                int w = getWidth(), h = getHeight();
                computeBounds();
                // 暖色棋布：中心微亮、四周略暗
                g2.setPaint(new GradientPaint(0, 0, new Color(250, 244, 229), 0, h, new Color(232, 220, 197)));
                g2.fillRect(0, 0, w, h);
                g2.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(w * 0.5f, h * 0.46f),
                        Math.max(w, h) * 0.62f, new float[]{0f, 1f},
                        new Color[]{new Color(255, 255, 255, 70), new Color(255, 255, 255, 0)}));
                g2.fillRect(0, 0, w, h);

                // 六个家的底色：半透明色块，重叠处颜色一致不加深
                Color[] homeColors = {
                    new Color(230, 160, 120), new Color(150, 200, 130), new Color(150, 180, 230),
                    new Color(240, 180, 110), new Color(200, 160, 220), new Color(120, 200, 200)
                };
                for (int i = 0; i < 6; i++) {
                    Color tint = Skin.mix(new Color(240, 232, 214), homeColors[i], 0.30);
                    java.awt.geom.Path2D hull = homeHull(HexBoard.home(i));
                    g2.setColor(tint);
                    g2.fill(hull);
                    // 粗描边把凸包向外扩成圆角三角形，避免一颗颗圆的“花瓣边”
                    g2.setStroke(new BasicStroke(30f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(hull);
                }

                // 凹孔：上缘阴影 + 内圈亮底，形成“棋盘孔位”
                for (HexBoard.Cell c : HexBoard.cells()) {
                    Point2D p = toScreen(c);
                    int x = (int) Math.round(p.x);
                    int y = (int) Math.round(p.y);
                    g2.setColor(new Color(110, 92, 66, 60));
                    g2.fillOval(x - 8, y - 8, 16, 16);
                    g2.setColor(new Color(252, 247, 233));
                    g2.fillOval(x - 7, y - 6, 14, 14);
                    g2.setColor(new Color(150, 130, 100, 80));
                    g2.setStroke(new BasicStroke(0.8f));
                    g2.drawOval(x - 8, y - 8, 16, 16);
                }

                // 可达高亮：绿色光晕
                for (HexBoard.Cell c : hexReachable) {
                    Point2D p = toScreen(c);
                    int x = (int) Math.round(p.x);
                    int y = (int) Math.round(p.y);
                    g2.setColor(new Color(86, 196, 104, 80));
                    g2.fillOval(x - 14, y - 14, 28, 28);
                    g2.setColor(new Color(46, 160, 70, 200));
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawOval(x - 13, y - 13, 26, 26);
                }
                if (selectedHex != null) {
                    Point2D p = toScreen(selectedHex);
                    int x = (int) Math.round(p.x);
                    int y = (int) Math.round(p.y);
                    g2.setColor(new Color(255, 206, 60, 90));
                    g2.fillOval(x - 15, y - 15, 30, 30);
                    g2.setColor(new Color(235, 160, 30));
                    g2.setStroke(new BasicStroke(2.4f));
                    g2.drawOval(x - 14, y - 14, 28, 28);
                }

                // 棋子：球面渐变 + 高光 + 阴影
                for (Map.Entry<HexBoard.Cell, PieceColor> e : chinese.pieces().entrySet()) {
                    Point2D p = toScreen(e.getKey());
                    int x = (int) Math.round(p.x);
                    int y = (int) Math.round(p.y);
                    int d = 25;
                    Skin.shadowOval(g2, x - d / 2 + 1, y - d / 2 + 2, d, d, 2, 65);
                    Color base = e.getValue() == PieceColor.RED ? new Color(204, 56, 50) : new Color(44, 56, 88);
                    g2.setPaint(Skin.sphere(x, y, d / 2f,
                            Skin.mix(base, Color.WHITE, 0.38), base, Skin.mix(base, Color.BLACK, 0.42)));
                    g2.fillOval(x - d / 2, y - d / 2, d, d);
                    g2.setColor(new Color(255, 255, 255, 120));
                    g2.setStroke(new BasicStroke(1f));
                    g2.drawOval(x - d / 2, y - d / 2, d, d);
                    Skin.gloss(g2, x, y, d / 2f, 65);
                }
            } finally { g2.dispose(); }
        }

        /** 某个阵营 10 个格子的凸包（Andrew monotone chain），用来画整块阵营底色。 */
        private java.awt.geom.Path2D homeHull(java.util.Collection<HexBoard.Cell> cells) {
            java.util.List<Point2D> pts = new java.util.ArrayList<>();
            for (HexBoard.Cell c : cells) {
                pts.add(toScreen(c));
            }
            pts.sort((a, b) -> a.x != b.x ? Double.compare(a.x, b.x) : Double.compare(a.y, b.y));
            java.util.List<Point2D> hull = new java.util.ArrayList<>();
            for (Point2D p : pts) {
                while (hull.size() >= 2 && cross(hull.get(hull.size() - 2), hull.get(hull.size() - 1), p) <= 0) {
                    hull.remove(hull.size() - 1);
                }
                hull.add(p);
            }
            int lower = hull.size();
            for (int i = pts.size() - 2; i >= 0; i--) {
                Point2D p = pts.get(i);
                while (hull.size() > lower && cross(hull.get(hull.size() - 2), hull.get(hull.size() - 1), p) <= 0) {
                    hull.remove(hull.size() - 1);
                }
                hull.add(p);
            }
            java.awt.geom.Path2D path = new java.awt.geom.Path2D.Double();
            path.moveTo(hull.get(0).x, hull.get(0).y);
            for (int i = 1; i < hull.size(); i++) {
                path.lineTo(hull.get(i).x, hull.get(i).y);
            }
            path.closePath();
            return path;
        }

        private double cross(Point2D o, Point2D a, Point2D b) {
            return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x);
        }

        private void onHexClick(MouseEvent e) {
            if (chinese.isFinished()) return;
            if (remote != null && !remote.myTurn()) { log(t("room.notYourTurn")); return; }
            if (!chinese.isPlayerTurn(playerColor)) { log(t("checkers.waitAi")); return; }
            // 判定区按格距的一半给：既能点到格子附近，
            // 又保证相邻格子的判定区不重叠（点在两格中间时归属唯一）。
            List<HitTest.Target> targets = new java.util.ArrayList<>(HexBoard.cells().size());
            double spacing = hexSpacing();
            for (HexBoard.Cell c : HexBoard.cells()) {
                Point2D p = toScreen(c);
                targets.add(HitTest.circle(p.x, p.y, spacing / 2.0, c));
            }
            HitTest.Target hit = HitTest.pick(e.getX(), e.getY(), targets, spacing / 2.0);
            if (hit == null) return;
            HexBoard.Cell clicked = (HexBoard.Cell) hit.id;
            if (chinese.pieceAt(clicked) == playerColor) {
                selectedHex = clicked;
                hexReachable = chinese.reachable(clicked);
                repaint();
                return;
            }
            if (selectedHex != null && hexReachable.contains(clicked)) {
                playChineseMove(selectedHex, clicked);
            }
        }
    }

    // ---------------------------------------------------------- 国际跳棋棋盘

    private final class SquareCanvas extends JPanel {
        private static final int CELL = 46;
        private static final int MARGIN = 18;

        SquareCanvas() {
            setBackground(new Color(240, 230, 210));
            setPreferredSize(new Dimension(MARGIN * 2 + CELL * 10, MARGIN * 2 + CELL * 10));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { onSquareClick(e); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                int boardSide = CELL * 10;
                // 棋盘木框 + 投影
                Skin.shadowRect(g2, MARGIN - 4, MARGIN - 4, boardSide + 8, boardSide + 8, 4, 55);
                g2.setColor(new Color(104, 76, 50));
                g2.fillRoundRect(MARGIN - 6, MARGIN - 6, boardSide + 12, boardSide + 12, 10, 10);

                for (int r = 0; r < 10; r++) {
                    for (int c = 0; c < 10; c++) {
                        int x = MARGIN + c * CELL, y = MARGIN + r * CELL;
                        boolean dark = InternationalCheckersGame.playable(r, c);
                        Color top = dark ? new Color(144, 108, 78) : new Color(246, 230, 205);
                        Color bottom = dark ? new Color(108, 78, 54) : new Color(226, 206, 176);
                        g2.setPaint(new GradientPaint(x, y, top, x, y + CELL, bottom));
                        g2.fillRect(x, y, CELL, CELL);
                        g2.setColor(new Color(80, 60, 40, 70));
                        g2.setStroke(new BasicStroke(0.8f));
                        g2.drawRect(x, y, CELL, CELL);
                    }
                }
                // 合法走法终点高亮
                for (InternationalCheckersGame.Move m : squareMoves) {
                    int x = MARGIN + m.tc() * CELL + CELL / 2;
                    int y = MARGIN + m.tr() * CELL + CELL / 2;
                    g2.setColor(new Color(86, 196, 104, 75));
                    g2.fillOval(x - 18, y - 18, 36, 36);
                    g2.setColor(new Color(46, 160, 70, 190));
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawOval(x - 17, y - 17, 34, 34);
                }
                if (selectedSqR >= 0) {
                    int x = MARGIN + selectedSqC * CELL;
                    int y = MARGIN + selectedSqR * CELL;
                    g2.setColor(new Color(255, 206, 60, 95));
                    g2.fillRoundRect(x + 2, y + 2, CELL - 4, CELL - 4, 8, 8);
                    g2.setColor(new Color(226, 150, 24));
                    g2.setStroke(new BasicStroke(2.4f));
                    g2.drawRoundRect(x + 3, y + 3, CELL - 6, CELL - 6, 8, 8);
                }
                for (int r = 0; r < 10; r++) {
                    for (int c = 0; c < 10; c++) {
                        InternationalCheckersGame.Piece p = investor.at(r, c);
                        if (p == null) continue;
                        int x = MARGIN + c * CELL + CELL / 2;
                        int y = MARGIN + r * CELL + CELL / 2;
                        int d = 38;
                        Skin.shadowOval(g2, x - d / 2 + 1, y - d / 2 + 2, d, d, 2, 65);
                        Color base = p.color() == PieceColor.RED ? new Color(205, 58, 52) : new Color(42, 52, 80);
                        g2.setPaint(Skin.sphere(x, y, d / 2f,
                                Skin.mix(base, Color.WHITE, 0.36), base, Skin.mix(base, Color.BLACK, 0.44)));
                        g2.fillOval(x - d / 2, y - d / 2, d, d);
                        g2.setColor(new Color(255, 255, 255, 110));
                        g2.setStroke(new BasicStroke(1.2f));
                        g2.drawOval(x - d / 2 + 1, y - d / 2 + 1, d - 2, d - 2);
                        Skin.gloss(g2, x, y, d / 2f, 70);
                        if (p.king()) {
                            g2.setColor(new Color(240, 196, 70));
                            g2.setStroke(new BasicStroke(2.2f));
                            g2.drawOval(x - 13, y - 13, 26, 26);
                            g2.setFont(Skin.font(Font.BOLD, 17));
                            FontMetrics fm = g2.getFontMetrics();
                            String k = t("checkers.king");
                            int tx = x - fm.stringWidth(k) / 2;
                            int ty = y + (fm.getAscent() - fm.getDescent()) / 2;
                            g2.setColor(new Color(0, 0, 0, 90));
                            g2.drawString(k, tx + 1, ty + 1);
                            g2.setColor(new Color(255, 226, 120));
                            g2.drawString(k, tx, ty);
                        }
                    }
                }
            } finally { g2.dispose(); }
        }

        private void onSquareClick(MouseEvent e) {
            if (investor.isFinished()) return;
            if (remote != null && !remote.myTurn()) { log(t("room.notYourTurn")); return; }
            if (!investor.isPlayerTurn(playerColor)) { log(t("checkers.waitAi")); return; }
            // 按格子中心判定，判定区覆盖整格（棋子就画在格中央）。
            // 用中心而不是左上角起算，边缘点击才不会落到隔壁格。
            List<HitTest.Target> squares = new java.util.ArrayList<>(100);
            for (int r = 0; r < 10; r++) {
                for (int c = 0; c < 10; c++) {
                    squares.add(HitTest.circle(MARGIN + c * CELL + CELL / 2.0,
                            MARGIN + r * CELL + CELL / 2.0, CELL / 2.0, r * 10 + c));
                }
            }
            HitTest.Target hit = HitTest.pick(e.getX(), e.getY(), squares, CELL / 2.0);
            if (hit == null) return;
            int idx = (Integer) hit.id;
            int c = idx % 10, r = idx / 10;
            InternationalCheckersGame.Piece p = investor.at(r, c);
            if (p != null && p.color() == playerColor) {
                selectedSqR = r; selectedSqC = c;
                squareMoves = investor.legalMoves().stream()
                        .filter(m -> m.fr() == r && m.fc() == c).toList();
                repaint();
                return;
            }
            if (selectedSqR >= 0) {
                InternationalCheckersGame.Move chosen = squareMoves.stream()
                        .filter(m -> m.tr() == r && m.tc() == c).findFirst().orElse(null);
                if (chosen != null) {
                    playSquareMove(chosen);
                }
            }
        }
    }
}
