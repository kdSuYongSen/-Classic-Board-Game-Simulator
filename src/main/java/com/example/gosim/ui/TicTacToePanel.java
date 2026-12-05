package com.example.gosim.ui;

import com.example.gosim.ai.Difficulty;
import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.tictactoe.TicTacToeAi;
import com.example.gosim.tictactoe.TicTacToeGame;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import static com.example.gosim.i18n.I18n.t;

/**
 * 井字棋牌桌：3×3 木质棋盘 + 全套辅助操作。
 * <p>辅助功能：鼠标落子、数字键 1-9 落子、方向键移动光标、空格/回车落子、
 * U/Ctrl+Z 悔棋、H 提示、N 新局、Esc 取消光标；AI 自动应手可暂停，
 * 支持双人同屏；通关弹一次结束提示，可再来一局或回主选择页面。</p>
 */
public final class TicTacToePanel extends JPanel {

    private static final Color BOARD_LIGHT = new Color(226, 198, 150);
    private static final Color BOARD_DARK = new Color(196, 160, 108);
    private static final Color GRID = new Color(96, 64, 36);
    private static final Color CREAM = new Color(246, 233, 208);
    private static final Color GOLD = new Color(198, 156, 88);
    private static final Color X_COLOR = new Color(168, 52, 40);
    private static final Color O_COLOR = new Color(42, 82, 130);

    private final Runnable onChange;
    private final Runnable onExitToMenu;
    /** 难度直接读主工具栏的选择器，避免面板里再放一个重复的下拉框。 */
    private final Supplier<Difficulty> difficultySource;
    private TicTacToeGame game = new TicTacToeGame();
    private final Random random = new Random();
    private boolean hotSeat;
    private boolean autoPlay = true;
    /** 联机模式：非空时双方都由人操作，AI 与本地悔棋全部让位。 */
    private RemoteLink remote;
    private boolean winPrompted;
    private int cursor = 4;
    private int hintCell = -1;
    private long hintUntil;

    private int humanWins;
    private int aiWins;
    private int draws;

    private final JLabel statusLabel = new JLabel();
    private final JLabel scoreLabel = new JLabel();
    private final JButton undoButton;
    private final JButton hintButton;
    private final JButton autoButton;
    private final JButton modeButton;
    private final JButton newGameButton;
    private final BoardSurface surface = new BoardSurface();
    private final Timer aiTimer;

    public TicTacToePanel(Runnable onChange, Runnable onExitToMenu) {
        this(onChange, onExitToMenu, () -> Difficulty.NORMAL);
    }

    public TicTacToePanel(Runnable onChange, Runnable onExitToMenu, Supplier<Difficulty> difficultySource) {
        this.onChange = onChange;
        this.onExitToMenu = onExitToMenu;
        this.difficultySource = difficultySource;
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(new Color(58, 40, 24));
        setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        setPreferredSize(new Dimension(640, 620));

        undoButton = toolButton(t("ttt.undo"), this::undo);
        hintButton = toolButton(t("ttt.hint"), this::hint);
        autoButton = toolButton(t("ttt.autoStop"), this::toggleAuto);
        modeButton = toolButton(t("ttt.hotSeat"), this::toggleMode);
        newGameButton = toolButton(t("ttt.new"), this::newGame);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        tools.setOpaque(false);
        tools.add(undoButton);
        tools.add(hintButton);
        tools.add(autoButton);
        tools.add(modeButton);
        tools.add(newGameButton);

        JPanel header = new JPanel(new BorderLayout(8, 2));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(2, 4, 8, 4));
        JLabel title = new JLabel(t("game.TIC_TAC_TOE.label"));
        title.setFont(Skin.font(Font.BOLD, 18));
        title.setForeground(CREAM);
        statusLabel.setFont(Skin.font(Font.PLAIN, 12));
        statusLabel.setForeground(CREAM);
        scoreLabel.setFont(Skin.font(Font.PLAIN, 12));
        scoreLabel.setForeground(GOLD);
        JPanel texts = new JPanel(new GridLayout(3, 1, 0, 2));
        texts.setOpaque(false);
        texts.add(title);
        texts.add(statusLabel);
        texts.add(scoreLabel);
        header.add(texts, BorderLayout.WEST);
        header.add(tools, BorderLayout.EAST);

        JLabel tip = new JLabel(t("ttt.keys"), JLabel.CENTER);
        tip.setFont(Skin.font(Font.PLAIN, 11));
        tip.setForeground(new Color(226, 202, 164));
        tip.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));

        add(header, BorderLayout.NORTH);
        add(surface, BorderLayout.CENTER);
        add(tip, BorderLayout.SOUTH);

        aiTimer = new Timer(360, e -> aiStep());
        bindKeys();
        refresh();
    }

    /**
     * 接入联机：双方都是人，轮到谁由房间座位决定。
     * <p>AI 自动应手、本地悔棋、模式切换全部关掉——它们都会让两端局面分叉。
     * 新局只允许房主发起，由房主广播重置。</p>
     */
    public void setRemoteLink(RemoteLink link) {
        this.remote = link;
        this.hotSeat = true;        // 复用「双人」路径：不会自动落子
        this.autoPlay = false;
        stopAi();
        boolean online = link != null;
        // 联机里这三个按钮点了也没用，直接收起，别占着地方让人反复点
        undoButton.setVisible(!online);
        autoButton.setVisible(!online);
        modeButton.setVisible(!online);
        modeButton.setEnabled(!online);
        autoButton.setEnabled(!online && !hotSeat);
        undoButton.setEnabled(!online);
        newGameButton.setEnabled(!online || link.isHost());
        newGameButton.setToolTipText(online && !link.isHost() ? t("room.resetByHost") : null);
        refresh();
    }

    /** 是否处于联机对局。 */
    public boolean isRemote() {
        return remote != null;
    }

    /** 联机：应用对方的一手（不回声、不弹窗）。 */
    public boolean applyRemoteMove(int cell) {
        if (cell < 0 || cell >= TicTacToeGame.CELLS || !game.play(cell)) {
            return false;
        }
        hintCell = -1;
        playSound(SoundEffect.STONE);
        refresh();
        checkWin();
        return true;
    }

    /** 联机：房主广播重置后，本地清盘。 */
    public void applyRemoteReset() {
        stopAi();
        game.reset();
        winPrompted = false;
        hintCell = -1;
        cursor = 4;
        refresh();
    }

    /** 被换下场时停掉 AI 定时器：否则回到大厅后还会替对手落子并发出声响。 */
    @Override
    public void removeNotify() {
        aiTimer.stop();
        super.removeNotify();
    }

    /** 测试用：通关提示是否已触发过。 */
    boolean winPrompted() {
        return winPrompted;
    }

    /** 测试/预渲染用：固定难度与种子无关，这里只暴露只读局面。 */
    TicTacToeGame game() {
        return game;
    }

    BoardSurface surface() {
        return surface;
    }

    // ---------------------------------------------------------------- 操作

    /** 开新局（不清零比分）。联机里只有房主能发起，并广播给对面。 */
    public void newGame() {
        if (remote != null) {
            if (!remote.isHost()) {
                statusLabel.setText(t("room.resetByHost"));
                return;
            }
            applyRemoteReset();
            remote.sendReset("ttt");
            return;
        }
        stopAi();
        game.reset();
        winPrompted = false;
        hintCell = -1;
        cursor = 4;
        refresh();
    }

    /** 悔一手；人机模式下一口气退回玩家回合。 */
    public boolean undo() {
        if (remote != null) {
            statusLabel.setText(t("room.noUndo"));
            return false;   // 单边悔棋会让两端分叉
        }
        stopAi();
        winPrompted = false;
        boolean ok = game.undo();
        if (ok && !hotSeat && game.currentPlayer() == TicTacToeGame.Mark.O && game.canUndo()) {
            game.undo();
        }
        hintCell = -1;
        refresh();
        return ok;
    }

    /** 提示：用极小化极大算法算出当前最佳落点并高亮。 */
    public void hint() {
        if (game.isFinished()) {
            return;
        }
        hintCell = TicTacToeAi.bestMove(game);
        hintUntil = System.currentTimeMillis() + 2200;
        if (hintCell < 0) {
            statusLabel.setText(t("ttt.stuck"));
        } else {
            statusLabel.setText(t("ttt.hintText", hintCell / 3 + 1, hintCell % 3 + 1));
        }
        surface.repaint();
        Timer clear = new Timer(2200, e -> {
            ((Timer) e.getSource()).stop();
            hintCell = -1;
            surface.repaint();
        });
        clear.setRepeats(false);
        clear.start();
    }

    /** 暂停/继续 AI 自动应手。 */
    public void toggleAuto() {
        autoPlay = !autoPlay;
        autoButton.setText(autoPlay ? t("ttt.autoStop") : t("ttt.auto"));
        if (autoPlay) {
            maybeStartAi();
        } else {
            stopAi();
        }
        refresh();
    }

    /** 人机 / 双人同屏切换。 */
    public void toggleMode() {
        if (remote != null) {
            return;         // 联机里两边本来就都是人
        }
        hotSeat = !hotSeat;
        modeButton.setText(hotSeat ? t("ttt.twoPlayer") : t("ttt.hotSeat"));
        stopAi();
        refresh();
    }

    /** 玩家落子：只接受 X（双人模式下轮到谁就落谁的）。 */
    void place(int index) {
        if (game.isFinished() || index < 0 || index >= TicTacToeGame.CELLS) {
            return;
        }
        if (!hotSeat && game.currentPlayer() != TicTacToeGame.Mark.X) {
            statusLabel.setText(t("ttt.aiThinking"));
            return;
        }
        if (remote != null && !remote.myTurn()) {
            statusLabel.setText(t("room.notYourTurn"));
            return;
        }
        if (!game.play(index)) {
            return;
        }
        playSound(SoundEffect.STONE);
        hintCell = -1;
        cursor = index;
        if (remote != null) {
            remote.sendMove("ttt|" + index);
        }
        refresh();
        checkWin();
        maybeStartAi();
    }

    private void maybeStartAi() {
        if (!hotSeat && autoPlay && !game.isFinished()
                && game.currentPlayer() == TicTacToeGame.Mark.O && !aiTimer.isRunning()) {
            aiTimer.start();
        }
    }

    private void stopAi() {
        aiTimer.stop();
    }

    void aiStep() {
        if (hotSeat || game.isFinished() || game.currentPlayer() != TicTacToeGame.Mark.O) {
            stopAi();
            return;
        }
        Difficulty selected = difficultySource.get();
        int move = TicTacToeAi.choose(game, selected == null ? Difficulty.NORMAL : selected, random);
        if (move < 0 || !game.play(move)) {
            stopAi();
            return;
        }
        playSound(SoundEffect.STONE);
        refresh();
        checkWin();
        if (game.isFinished()) {
            stopAi();
        }
    }

    /** 通关处理：只提示一次，可选再来一局或回主选择页面。 */
    boolean onWinReached() {
        if (!game.isFinished() || winPrompted) {
            return false;
        }
        winPrompted = true;
        stopAi();
        if (game.winner() == TicTacToeGame.Mark.X) {
            humanWins++;
        } else if (game.winner() == TicTacToeGame.Mark.O) {
            aiWins++;
        } else {
            draws++;
        }
        refresh();
        if (!isShowing() || remote != null) {
            return true;    // 离屏测试不弹窗；联机由房间界面展示结果
        }
        SwingUtilities.invokeLater(this::promptWin);
        return true;
    }

    private void promptWin() {
        Object[] options = {t("ttt.winAgain"), t("ttt.winExit")};
        int choice = JOptionPane.showOptionDialog(this, t("ttt.winBody"), t("ttt.winTitle"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, options, options[0]);
        if (choice == 1) {
            if (onExitToMenu != null) {
                onExitToMenu.run();
            }
        } else if (choice == 0) {
            newGame();
        }
    }

    private void checkWin() {
        onWinReached();
    }

    private void refresh() {
        statusLabel.setText(statusText());
        // 双人同屏时写「你 / AI」会误导：两边都是人，按执子记 X / O
        scoreLabel.setText(hotSeat
                ? t("ttt.scoreHotSeat", humanWins, aiWins, draws)
                : t("ttt.score", humanWins, aiWins, draws));
        undoButton.setEnabled(remote == null && game.canUndo());
        hintButton.setEnabled(!game.isFinished());
        autoButton.setEnabled(!hotSeat && !game.isFinished());
        autoButton.setText(hotSeat ? t("ttt.auto") : (autoPlay ? t("ttt.autoStop") : t("ttt.auto")));
        surface.repaint();
        // 通知主窗口刷新右侧信息（联机时信息面板要切成联机说明，原来这里从不通知）
        if (onChange != null) {
            onChange.run();
        }
    }

    private String statusText() {
        if (game.status() == TicTacToeGame.Status.X_WON) {
            return hotSeat ? t("ttt.xWon") : t("ttt.youWon");
        }
        if (game.status() == TicTacToeGame.Status.O_WON) {
            return hotSeat ? t("ttt.oWon") : t("ttt.aiWon");
        }
        if (game.status() == TicTacToeGame.Status.DRAW) {
            return t("ttt.draw");
        }
        if (remote != null) {
            return remote.myTurn() ? t("ttt.remoteYourTurn") : t("ttt.remoteWaiting");
        }
        String name = game.currentPlayer() == TicTacToeGame.Mark.X ? "X" : "O";
        String side = hotSeat ? "" : (game.currentPlayer() == TicTacToeGame.Mark.X
                ? t("ttt.yourTurn") : t("ttt.aiThinking"));
        return t("ttt.turn", name, side);
    }

    private void playSound(SoundEffect effect) {
        if (isShowing()) {
            SoundController.get().play(effect);
        }
    }

    // ---------------------------------------------------------------- 键盘辅助

    private void bindKeys() {
        for (int i = 0; i < TicTacToeGame.CELLS; i++) {
            final int cell = i;
            bind("ttt.key.digit" + (i + 1), KeyStroke.getKeyStroke(KeyEvent.VK_1 + i, 0), () -> place(cell));
        }
        bind("ttt.key.up", KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), () -> moveCursor(-3, 0));
        bind("ttt.key.down", KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), () -> moveCursor(3, 0));
        bind("ttt.key.left", KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), () -> moveCursor(0, -1));
        bind("ttt.key.right", KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), () -> moveCursor(0, 1));
        bind("ttt.key.place", KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), () -> place(cursor));
        bind("ttt.key.enter", KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), () -> place(cursor));
        bind("ttt.key.undo", KeyStroke.getKeyStroke(KeyEvent.VK_U, 0), this::undo);
        bind("ttt.key.undoCtrl", KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), this::undo);
        bind("ttt.key.hint", KeyStroke.getKeyStroke(KeyEvent.VK_H, 0), this::hint);
        bind("ttt.key.new", KeyStroke.getKeyStroke(KeyEvent.VK_N, 0), this::newGame);
        bind("ttt.key.clear", KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), () -> {
            hintCell = -1;
            surface.repaint();
        });
    }

    private void bind(String name, KeyStroke stroke, Runnable action) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(stroke, name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private void moveCursor(int rowDelta, int colDelta) {
        int row = cursor / 3;
        int col = cursor % 3;
        row = Math.max(0, Math.min(2, row + rowDelta));
        col = Math.max(0, Math.min(2, col + colDelta));
        cursor = row * 3 + col;
        surface.repaint();
    }

    // ---------------------------------------------------------------- 按钮 / 绘制

    private JButton toolButton(String text, Runnable action) {
        JButton b = new ToolButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    /** 木质棋盘：网格、X/O、赢线、提示圈与键盘光标。 */
    final class BoardSurface extends JPanel {

        private int cell;
        private int originX;
        private int originY;

        BoardSurface() {
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(t("game.TIC_TAC_TOE.label"));
            getAccessibleContext().setAccessibleDescription(t("ttt.keys"));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    measure();
                    // 按格子中心判定：X/O 的贴图画在格子中央，
                    // 以左上角起算会让点在图形偏上时落空。
                    List<HitTest.Target> cells = new ArrayList<>(9);
                    for (int i = 0; i < 9; i++) {
                        int cx = originX + (i % 3) * cell + cell / 2;
                        int cy = originY + (i / 3) * cell + cell / 2;
                        cells.add(HitTest.circle(cx, cy, cell / 2.0, i));
                    }
                    HitTest.Target hit = HitTest.pick(e.getX(), e.getY(), cells, cell / 2.0);
                    if (hit != null) {
                        place((Integer) hit.id);
                    }
                }
            });
        }

        private void measure() {
            int side = Math.max(120, Math.min(getWidth() - 24, getHeight() - 24));
            cell = side / 3;
            side = cell * 3;
            originX = (getWidth() - side) / 2;
            originY = (getHeight() - side) / 2;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                measure();
                int side = cell * 3;
                g2.setColor(BOARD_LIGHT);
                g2.fill(new RoundRectangle2D.Float(originX - 8, originY - 8, side + 16, side + 16, 14, 14));
                g2.setColor(new Color(255, 255, 255, 40));
                g2.fillRect(originX, originY, side, side);
                g2.setColor(GRID);
                g2.setStroke(new BasicStroke(Math.max(3f, cell * 0.045f), BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                for (int i = 1; i < 3; i++) {
                    g2.drawLine(originX + i * cell, originY + 2, originX + i * cell, originY + side - 2);
                    g2.drawLine(originX + 2, originY + i * cell, originX + side - 2, originY + i * cell);
                }
                g2.setColor(BOARD_DARK);
                g2.setStroke(new BasicStroke(2f));
                g2.draw(new RoundRectangle2D.Float(originX - 8, originY - 8, side + 16, side + 16, 14, 14));

                for (int i = 0; i < TicTacToeGame.CELLS; i++) {
                    TicTacToeGame.Mark mark = game.cell(i);
                    int x = originX + (i % 3) * cell;
                    int y = originY + (i / 3) * cell;
                    if (mark == TicTacToeGame.Mark.X) {
                        drawX(g2, x, y);
                    } else if (mark == TicTacToeGame.Mark.O) {
                        drawO(g2, x, y);
                    }
                }

                // 键盘光标：虚线内框
                g2.setColor(new Color(255, 236, 180, 130));
                g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                        10f, new float[]{4f, 4f}, 0f));
                int cx = originX + (cursor % 3) * cell;
                int cy = originY + (cursor / 3) * cell;
                g2.draw(new RoundRectangle2D.Float(cx + 5, cy + 5, cell - 10, cell - 10, 8, 8));

                // 赢线
                int[] line = game.winningLine();
                if (line.length == 3) {
                    g2.setColor(new Color(255, 210, 120));
                    g2.setStroke(new BasicStroke(Math.max(4f, cell * 0.06f), BasicStroke.CAP_ROUND,
                            BasicStroke.JOIN_ROUND));
                    g2.drawLine(centerX(line[0]), centerY(line[0]), centerX(line[2]), centerY(line[2]));
                }
                // 提示圈
                if (hintCell >= 0 && System.currentTimeMillis() <= hintUntil) {
                    float pulse = 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 170.0);
                    g2.setColor(new Color(255, 214, 120, (int) (220 * pulse)));
                    g2.setStroke(new BasicStroke(2.6f));
                    g2.draw(new Ellipse2D.Float(originX + (hintCell % 3) * cell + 6,
                            originY + (hintCell / 3) * cell + 6, cell - 12, cell - 12));
                }
            } finally {
                g2.dispose();
            }
        }

        private int centerX(int index) {
            return originX + (index % 3) * cell + cell / 2;
        }

        private int centerY(int index) {
            return originY + (index / 3) * cell + cell / 2;
        }

        private void drawX(Graphics2D g2, int x, int y) {
            float pad = cell * 0.24f;
            g2.setColor(X_COLOR);
            g2.setStroke(new BasicStroke(Math.max(4f, cell * 0.1f), BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            g2.drawLine((int) (x + pad), (int) (y + pad), (int) (x + cell - pad), (int) (y + cell - pad));
            g2.drawLine((int) (x + cell - pad), (int) (y + pad), (int) (x + pad), (int) (y + cell - pad));
        }

        private void drawO(Graphics2D g2, int x, int y) {
            float pad = cell * 0.22f;
            g2.setColor(O_COLOR);
            g2.setStroke(new BasicStroke(Math.max(4f, cell * 0.1f)));
            g2.draw(new Ellipse2D.Float(x + pad, y + pad, cell - pad * 2, cell - pad * 2));
        }
    }

    /** 深色扁平按钮，带键盘焦点虚线框（全局辅助一致）。 */
    private static final class ToolButton extends JButton {
        private boolean hover;

        ToolButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setForeground(CREAM);
            setFont(Skin.font(Font.PLAIN, 13));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(6, 12, 6, 12));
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
                boolean press = getModel().isPressed() && getModel().isArmed();
                g2.setPaint(new GradientPaint(0, 0, !isEnabled() ? new Color(52, 58, 52)
                                : press ? new Color(38, 52, 40) : hover ? new Color(72, 96, 70) : new Color(52, 74, 56),
                        0, h, press ? new Color(26, 36, 28) : hover ? new Color(50, 70, 50) : new Color(36, 52, 40)));
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 10, 10));
                g2.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), isEnabled() ? 150 : 60));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, 10, 10));
                g2.setColor(isEnabled() ? (hover ? new Color(255, 246, 220) : CREAM) : new Color(150, 156, 148));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                        (h - fm.getHeight()) / 2 + fm.getAscent());
                if (isFocusOwner()) {
                    g2.setColor(new Color(255, 240, 200, 170));
                    g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                            10f, new float[]{3f, 3f}, 0f));
                    g2.draw(new RoundRectangle2D.Float(3.5f, 3.5f, w - 7, h - 7, 8, 8));
                }
            } finally {
                g2.dispose();
            }
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(getFont());
            return new Dimension(fm.stringWidth(getText()) + 26, 32);
        }
    }
}
