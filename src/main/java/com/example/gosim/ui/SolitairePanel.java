package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.solitaire.SolitaireAi;
import com.example.gosim.solitaire.SolitaireGame;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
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
import java.awt.Insets;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Set;

import static com.example.gosim.i18n.I18n.t;

/**
 * 接龙（Klondike）牌桌。
 * <p>绿色毡面 + 木边，和扑克牌桌同一套配色。上方一排是发牌堆、弃牌堆和四个基础堆，
 * 下方七列牌列；暗牌叠得紧、明牌错得开，和真牌桌上的观感一致。</p>
 * <p>操作：左键点牌选中、再点目标列落下；双击或右键直接把牌送进基础堆；
 * 点发牌堆发牌，发完再点一次整叠翻回。键盘也能玩：<b>D</b> 发牌、<b>1-7</b> 选列、
 * <b>空格/回车</b> 送牌归位、<b>Esc</b> 取消选择、<b>U</b> 撤销、<b>H</b> 提示、<b>N</b> 新牌局。</p>
 */
public final class SolitairePanel extends JPanel {

    private static final Color FELT_CENTER = new Color(48, 112, 82);
    private static final Color FELT_EDGE = new Color(14, 52, 38);
    private static final Color RAIL_DARK = new Color(52, 33, 19);
    private static final Color RAIL_LIGHT = new Color(104, 72, 42);
    private static final Color CREAM = new Color(246, 233, 208);
    private static final Color CREAM_DIM = new Color(205, 189, 160);
    private static final Color GOLD = new Color(198, 156, 88);

    private final Runnable onChange;
    /** 通关提示里选「回到主选择页面」时调用；由主窗口注入，测试可为 null。 */
    private final Runnable onExitToMenu;
    private SolitaireGame game;
    private long seed;
    private final int drawCount;
    /** 联机权威链路；非空时本地只发意图，牌局由房主裁决后广播。 */
    private com.example.gosim.solitaire.SolitaireAuthority authority;

    private final JLabel statusLabel = new JLabel();
    private final JLabel tipLabel = new JLabel();
    private final JButton undoButton;
    private final JButton hintButton;
    private final JButton autoButton;
    private final JButton newDealButton;
    private final JButton restartButton;
    private final TableSurface surface;

    private SolitaireAi.AutoPlayer autoPlayer;
    private final Timer autoTimer;
    private final Timer clockTimer;
    private long startedAt = System.currentTimeMillis();
    private long stoppedElapsed = -1;

    /** 选中的牌段：牌堆 + 堆序号 + 该牌在堆里的位置。 */
    private record Sel(SolitaireGame.Pile pile, int index, int position) {
    }

    private final Set<Long> played = new java.util.HashSet<>();
    private boolean winPrompted;   // 通关弹窗只弹一次，刷新不会反复打扰
    private Sel selection;
    private SolitaireGame.Move hintMove;
    private long hintUntil;

    public SolitairePanel(Runnable onChange) {
        this(onChange, null, new java.util.Random().nextLong(), 1);
    }

    /** 主窗口用：通关后可以一键回到主选择页面。 */
    public SolitairePanel(Runnable onChange, Runnable onExitToMenu) {
        this(onChange, onExitToMenu, new java.util.Random().nextLong(), 1);
    }

    /** 固定种子的构造器，便于测试与复现。 */
    public SolitairePanel(Runnable onChange, long seed, int drawCount) {
        this(onChange, null, seed, drawCount);
    }

    public SolitairePanel(Runnable onChange, Runnable onExitToMenu, long seed, int drawCount) {
        this.onChange = onChange;
        this.onExitToMenu = onExitToMenu;
        this.seed = seed;
        this.drawCount = drawCount;
        this.game = new SolitaireGame(seed, drawCount);
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(FELT_EDGE);
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        setPreferredSize(new Dimension(920, 660));

        undoButton = toolButton(t("solitaire.undo"), this::undo);
        hintButton = toolButton(t("solitaire.hint"), this::hint);
        autoButton = toolButton(t("solitaire.auto"), this::toggleAuto);
        newDealButton = toolButton(t("solitaire.newDeal"), this::newDeal);
        restartButton = toolButton(t("solitaire.restart"), this::restart);

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        tools.setOpaque(false);
        tools.add(undoButton);
        tools.add(hintButton);
        tools.add(autoButton);
        tools.add(restartButton);
        tools.add(newDealButton);

        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(2, 6, 6, 6));
        JLabel title = new JLabel(t("game.SOLITAIRE.label"));
        title.setFont(Skin.font(Font.BOLD, 18));
        title.setForeground(CREAM);
        statusLabel.setFont(Skin.font(Font.PLAIN, 12));
        statusLabel.setForeground(CREAM_DIM);
        JPanel titles = new JPanel(new BorderLayout(0, 2));
        titles.setOpaque(false);
        titles.add(title, BorderLayout.NORTH);
        titles.add(statusLabel, BorderLayout.CENTER);
        header.add(titles, BorderLayout.WEST);
        header.add(tools, BorderLayout.EAST);

        surface = new TableSurface();
        tipLabel.setFont(Skin.font(Font.PLAIN, 11));
        tipLabel.setForeground(CREAM_DIM);
        tipLabel.setHorizontalAlignment(SwingConstants.CENTER);
        tipLabel.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));

        add(header, BorderLayout.NORTH);
        add(surface, BorderLayout.CENTER);
        add(tipLabel, BorderLayout.SOUTH);

        autoTimer = new Timer(320, e -> autoStep());
        autoTimer.setRepeats(true);
        clockTimer = new Timer(1000, e -> updateStatus());
        clockTimer.start();

        bindKeys();
        tipLabel.setText(t("solitaire.keys"));
        refresh();
    }

    /**
     * 接入联机权威对局：双方共用一副牌轮流走棋。
     * <p>本地不再直接改牌局——每一步都上行给房主裁决，收到广播的快照才刷新画面。
     * 提示与自动走子也关掉：它们要读整副牌才能算，而在联机里牌序是隐藏信息。</p>
     */
    public void setAuthority(com.example.gosim.solitaire.SolitaireAuthority authority) {
        this.authority = authority;
        if (authority == null) {
            // 解绑：把收起的功能放回来，界面回到单机形态
            hintButton.setVisible(true);
            autoButton.setVisible(true);
            undoButton.setVisible(true);
            restartButton.setVisible(true);
            newDealButton.setEnabled(true);
            refresh();
            return;
        }
        this.game = authority.game();
        this.seed = 0;
        // 提示/自动/撤销都要读牌局内部状态，联机下会算出错的结果，一律收起
        hintButton.setVisible(false);
        autoButton.setVisible(false);
        undoButton.setVisible(false);
        restartButton.setVisible(false);
        newDealButton.setEnabled(authority.mySeat() == com.example.gosim.solitaire.SolitaireAuthority.HOST_SEAT);
        refresh();
    }

    /** 联机：收到权威快照后刷新。 */
    public void refreshRemote() {
        if (authority != null) {
            this.game = authority.game();
        }
        refresh();
    }

    /** 面板被换下场时停掉两个定时器，避免切走之后还在后台跑。 */
    @Override
    public void removeNotify() {
        autoTimer.stop();
        clockTimer.stop();
        super.removeNotify();
    }

    /** 重新上场时恢复计时（撤销/重开等操作不会重建面板）。 */
    @Override
    public void addNotify() {
        super.addNotify();
        if (!game.isWon() && !clockTimer.isRunning()) {
            clockTimer.start();
        }
    }

    // ---------------------------------------------------------------- 对外

    /** 重新开一局（换随机种子）——界面上的「新牌局」。 */
    public void newDeal() {
        if (authority != null) {
            // 联机：换牌由房主裁决（双方必须拿到同一副牌），本地只发意图
            if (authority.mySeat() != com.example.gosim.solitaire.SolitaireAuthority.HOST_SEAT) {
                statusLabel.setText(t("solitaire.onlineHostOnly"));
                return;
            }
            authority.perform("newdeal");
            refresh();
            return;
        }
        stopAuto();
        seed = new java.util.Random().nextLong();
        game = new SolitaireGame(seed, drawCount);
        afterNewDeal();
    }

    /** 用同一副牌重开——界面上的「重开本局」。 */
    public void restart() {
        if (authority != null) {
            // 联机：换牌必须由房主裁决，本地重开只会让两端牌局分叉
            return;
        }
        stopAuto();
        game = new SolitaireGame(seed, drawCount);
        afterNewDeal();
    }

    private void afterNewDeal() {
        selection = null;
        hintMove = null;
        autoPlayer = null;
        winPrompted = false;
        played.clear();
        rememberState();
        startedAt = System.currentTimeMillis();
        stoppedElapsed = -1;
        playSound(SoundEffect.SHUFFLE);
        refresh();
    }

    /** 撤销一手；返回是否真的撤销了。 */
    public boolean undo() {
        if (authority != null) {
            // 联机：牌局共用一条撤销栈，悔棋会撤到对方那一步，直接禁用
            statusLabel.setText(t("solitaire.onlineNoUndo"));
            return false;
        }
        stopAuto();
        selection = null;
        hintMove = null;
        boolean ok = game.undo();
        if (ok) {
            winPrompted = false;   // 从通关局面悔棋再打通，应该再提示一次
            rememberState();
            playSound(SoundEffect.CLICK);
        }
        refresh();
        return ok;
    }

    /** 给一步提示：高亮来源，并在状态栏说明。 */
    public void hint() {
        if (game.isWon()) {
            return;
        }
        SolitaireGame.Move move = SolitaireAi.suggest(game, played);
        if (move == null) {
            hintMove = null;
            statusLabel.setText(t("solitaire.stuck"));
            surface.repaint();
            return;
        }
        hintMove = move;
        hintUntil = System.currentTimeMillis() + 2200;
        statusLabel.setText(describe(move));
        surface.repaint();
        Timer clear = new Timer(2200, e -> {
            ((Timer) e.getSource()).stop();
            hintMove = null;
            surface.repaint();
        });
        clear.setRepeats(false);
        clear.start();
    }

    /** 记下走过的局面：提示与自动走子都靠它避免「把牌倒回去」。 */
    private void rememberState() {
        played.add(game.stateKey());
    }

    /** AI 自动走：开/关。 */
    public void toggleAuto() {
        if (autoTimer.isRunning()) {
            stopAuto();
            return;
        }
        if (game.isWon()) {
            return;
        }
        autoPlayer = new SolitaireAi.AutoPlayer(game, played);
        autoButton.setText(t("solitaire.autoStop"));
        autoTimer.start();
        autoStep();
    }

    private void stopAuto() {
        autoTimer.stop();
        autoPlayer = null;
        autoButton.setText(t("solitaire.auto"));
    }

    private void autoStep() {
        if (autoPlayer == null) {
            autoTimer.stop();
            return;
        }
        SolitaireGame.Move move = autoPlayer.next();
        if (move == null) {
            stopAuto();
            statusLabel.setText(t("solitaire.autoStuck", game.foundationCards()));
            refresh();
            return;
        }
        if (move.to() == SolitaireGame.Pile.FOUNDATION) {
            playSound(SoundEffect.CAPTURE);
        } else if (SolitaireAi.isIdleMove(move)) {
            playSound(SoundEffect.DEAL);
        }
        rememberState();
        refresh();
    }

    /** 是否已经通关。 */
    public boolean isWon() {
        return game.isWon();
    }

    /** 供测试与主窗口读取当前牌局。 */
    SolitaireGame game() {
        return game;
    }

    /** 供测试模拟点击。 */
    TableSurface surface() {
        return surface;
    }

    // ---------------------------------------------------------------- 操作

    private void draw() {
        if (authority != null) {
            // 联机：翻牌由房主执行（牌堆顺序是隐藏信息，不能本地翻）
            if (!authority.myTurn()) {
                statusLabel.setText(t("room.notYourTurn"));
                return;
            }
            authority.perform("move|DRAW|STOCK|0|WASTE|0|1");
            selection = null;
            refresh();
            return;
        }
        stopAuto();   // 玩家一动手，AI 就让位
        if (!game.canApply(SolitaireGame.Move.draw())) {
            if (game.canApply(SolitaireGame.Move.recycle())) {
                game.apply(SolitaireGame.Move.recycle());
                playSound(SoundEffect.DEAL);
                selection = null;
                rememberState();
                refresh();
            }
            return;
        }
        game.apply(SolitaireGame.Move.draw());
        playSound(SoundEffect.DEAL);
        selection = null;
        rememberState();
        refresh();
    }

    private void applyMove(SolitaireGame.Move move) {
        if (authority != null) {
            // 联机：只表达「我要这么走」，由房主校验后广播结果
            if (!authority.myTurn()) {
                statusLabel.setText(t("room.notYourTurn"));
                return;
            }
            authority.perform("move|" + move.action() + "|" + move.from() + "|" + move.fromIndex()
                    + "|" + move.to() + "|" + move.toIndex() + "|" + move.count());
            selection = null;
            refresh();
            return;
        }
        if (!game.apply(move)) {
            return;
        }
        playSound(move.to() == SolitaireGame.Pile.FOUNDATION ? SoundEffect.CAPTURE : SoundEffect.STONE);
        selection = null;
        hintMove = null;
        rememberState();
        refresh();
    }

    private void refresh() {
        updateStatus();
        checkWin();
        undoButton.setEnabled(authority == null && game.canUndo());
        hintButton.setEnabled(authority == null && !game.isWon());
        autoButton.setEnabled(authority == null && !game.isWon());
        surface.repaint();
        if (onChange != null) {
            onChange.run();
        }
    }

    /**
     * 通关处理：停表、弹一次结束提示，让玩家选「继续」或「回到主选择页面」。
     *
     * @return 本次是否真的触发了提示（已经提示过、或还没通关都返回 false）
     */
    boolean onWinReached() {
        if (game == null || !game.isWon() || winPrompted) {
            return false;
        }
        winPrompted = true;
        stopAuto();
        updateStatus();   // 停表 + 播放通关音，之后 clock() 才是最终用时
        surface.repaint();
        if (!isShowing()) {
            return true;    // 离屏（测试/预渲染）时只记状态，不弹窗
        }
        SwingUtilities.invokeLater(this::promptWin);
        return true;
    }

    /** 结束提示：两个按钮，继续留在牌桌，或直接回主选择页面。 */
    private void promptWin() {
        Object[] options = {t("solitaire.winContinue"), t("solitaire.winExit")};
        int choice = JOptionPane.showOptionDialog(this,
                t("solitaire.winBody", game.moveCount(), clock()),
                t("solitaire.winTitle"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, options, options[0]);
        if (choice == 1 && onExitToMenu != null) {
            onExitToMenu.run();
            return;
        }
        if (choice == 0) {
            statusLabel.setText(t("solitaire.winStay"));
        }
    }

    private void checkWin() {
        if (authority != null) {
            // 联机：通关结果由房主裁决，客户端不弹窗（否则两端会同时抢着弹）
            return;
        }
        onWinReached();
    }

    private void updateStatus() {
        if (game == null) {
            return;
        }
        if (game.isWon() && stoppedElapsed < 0) {
            stoppedElapsed = elapsedSeconds();
            clockTimer.stop();
            playSound(SoundEffect.CAPTURE);
        }
        if (authority != null) {
            // 联机：把「轮到谁」说清楚，否则玩家不知道点了为什么没反应
            String turn = authority.winner() >= 0
                    ? t("solitaire.onlineFinished", authority.winner() == authority.mySeat())
                    : (authority.myTurn() ? t("solitaire.onlineYourTurn") : t("solitaire.onlineWaiting"));
            statusLabel.setText(t("solitaire.status",
                    game.foundationCards(), game.moveCount(), game.score(), clock()) + " · " + turn);
            return;
        }
        statusLabel.setText(t("solitaire.status",
                game.foundationCards(), game.moveCount(), game.score(), clock()));
    }

    private long elapsedSeconds() {
        return (System.currentTimeMillis() - startedAt) / 1000;
    }

    private String clock() {
        long seconds = stoppedElapsed >= 0 ? stoppedElapsed : elapsedSeconds();
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    /** 状态栏里描述一步动作，便于「提示」时看懂。 */
    private String describe(SolitaireGame.Move move) {
        if (move.action() == SolitaireGame.Action.DRAW) {
            return t("solitaire.hintDraw");
        }
        if (move.action() == SolitaireGame.Action.RECYCLE) {
            return t("solitaire.hintRecycle");
        }
        if (move.to() == SolitaireGame.Pile.FOUNDATION) {
            return t("solitaire.hintFoundation", cardName(move));
        }
        return t("solitaire.hintMove", cardName(move), move.toIndex() + 1);
    }

    private String cardName(SolitaireGame.Move move) {
        int position = switch (move.from()) {
            case TABLEAU -> game.pileSize(SolitaireGame.Pile.TABLEAU, move.fromIndex()) - move.count();
            default -> game.pileSize(move.from(), move.fromIndex()) - 1;
        };
        var card = game.cardAt(move.from(), move.fromIndex(), position);
        // 用「梅花 A」这种说法：花色符号在很多界面字体里缺字形，读屏也念不出来
        return card == null ? "" : card.suit().displayName() + " " + card.rank().label();
    }

    private void playSound(SoundEffect effect) {
        if (isShowing()) {
            SoundController.get().play(effect);
        }
    }

    // ---------------------------------------------------------------- 键盘

    private void bindKeys() {
        bind("solitaire.draw", KeyStroke.getKeyStroke(KeyEvent.VK_D, 0), this::draw);
        bind("solitaire.undo", KeyStroke.getKeyStroke(KeyEvent.VK_U, 0), this::undo);
        // 也和全局习惯对齐：Ctrl+Z 随时能悔一步（专用游戏里菜单项是灰的，这里补上快捷键）
        bind("solitaire.undo.ctrl", KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), this::undo);
        bind("solitaire.hint", KeyStroke.getKeyStroke(KeyEvent.VK_H, 0), this::hint);
        bind("solitaire.new", KeyStroke.getKeyStroke(KeyEvent.VK_N, 0), this::newDeal);
        bind("solitaire.clear", KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), () -> {
            selection = null;
            surface.repaint();
        });
        bind("solitaire.place", KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), this::sendSelectionHome);
        bind("solitaire.placeEnter", KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), this::sendSelectionHome);
        for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
            final int pile = i;
            bind("solitaire.col" + i, KeyStroke.getKeyStroke(KeyEvent.VK_1 + i, 0), () -> {
                int size = game.pileSize(SolitaireGame.Pile.TABLEAU, pile);
                if (size == 0) {
                    return;
                }
                int position = size - 1;
                selection = game.isRunStart(pile, position)
                        ? new Sel(SolitaireGame.Pile.TABLEAU, pile, position) : null;
                surface.repaint();
            });
        }
    }

    private void bind(String name, KeyStroke stroke, Runnable action) {
        // WHEN_IN_FOCUSED_WINDOW：无论焦点在按钮还是牌桌上，单手键盘操作都能用
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(stroke, name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    /** 把选中的牌送到最合适的位置：先试基础堆，再试牌列。 */
    private void sendSelectionHome() {
        stopAuto();
        Sel sel = selection;
        if (sel == null) {
            hint();
            return;
        }
        int count = sel.pile() == SolitaireGame.Pile.TABLEAU
                ? game.pileSize(SolitaireGame.Pile.TABLEAU, sel.index()) - sel.position() : 1;
        if (count == 1) {
            SolitaireGame.Move home = game.autoFoundation(sel.pile(), sel.index(), sel.position());
            if (home != null) {
                applyMove(home);
                return;
            }
        }
        for (int target = 0; target < SolitaireGame.TABLEAU_PILES; target++) {
            if (sel.pile() == SolitaireGame.Pile.TABLEAU && sel.index() == target) {
                continue;
            }
            SolitaireGame.Move move = SolitaireGame.Move.move(sel.pile(), sel.index(),
                    SolitaireGame.Pile.TABLEAU, target, count);
            if (game.canApply(move)) {
                applyMove(move);
                return;
            }
        }
        statusLabel.setText(t("solitaire.noTarget"));
    }

    private JButton toolButton(String text, Runnable action) {
        JButton button = new ToolButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    // ---------------------------------------------------------------- 牌桌

    /** 毡面牌桌：负责布局、绘制与鼠标交互。 */
    final class TableSurface extends JPanel {

        private int cardW;
        private int cardH;
        private int gap;
        private int pad;
        private int topY;
        private int tableauY;
        private final int[] slotX = new int[7];

        TableSurface() {
            // 读屏软件用它来播报当前区域
            getAccessibleContext().setAccessibleName(t("game.SOLITAIRE.label"));
            getAccessibleContext().setAccessibleDescription(t("board.title.solitaire", t("game.SOLITAIRE.label")));
            setOpaque(true);
            setBackground(FELT_EDGE);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    handleClick(e);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                }
            });
        }

        // -------------------------------------------------------- 布局

        private void measure() {
            int w = getWidth();
            int h = getHeight();
            pad = 14;
            gap = Math.max(6, w / 120);
            cardW = (int) ((w - pad * 2 - gap * 6) / 7.0);
            cardW = Math.max(44, Math.min(110, cardW));
            cardH = (int) Math.round(cardW * 1.42);
            int totalW = cardW * 7 + gap * 6;
            int x0 = Math.max(pad, (w - totalW) / 2);
            for (int i = 0; i < 7; i++) {
                slotX[i] = x0 + i * (cardW + gap);
            }
            topY = pad + 4;
            tableauY = topY + cardH + Math.max(16, gap * 2);
        }

        private int topRowX(int slot) {
            return slotX[slot];
        }

        private int foundationSlot(int index) {
            return 3 + index;
        }

        /** 某列第 position 张牌的顶边。 */
        private int cardY(int pile, int position) {
            int y = tableauY;
            int available = Math.max(cardH + 24, getHeight() - tableauY - 12);
            int faceUpStep = Math.max(15, (int) (cardH * 0.30));
            int faceDownStep = Math.max(9, (int) (cardH * 0.16));
            int size = game.pileSize(SolitaireGame.Pile.TABLEAU, pile);
            // 先按标准步长算总高，超出可用高度就按比例压缩
            int need = 0;
            for (int i = 0; i < size; i++) {
                boolean up = i == size - 1 || game.slotAt(SolitaireGame.Pile.TABLEAU, pile, i).faceUp();
                need += (i == size - 1) ? 0 : (up ? faceUpStep : faceDownStep);
            }
            double scale = need + cardH > available ? (double) (available - cardH) / Math.max(1, need) : 1;
            for (int i = 0; i < position && i < size; i++) {
                boolean up = game.slotAt(SolitaireGame.Pile.TABLEAU, pile, i).faceUp();
                y += (int) Math.round((up ? faceUpStep : faceDownStep) * scale);
            }
            return y;
        }

        // -------------------------------------------------------- 绘制

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                measure();
                paintFelt(g2);
                paintSlots(g2);
                paintStockAndWaste(g2);
                paintFoundations(g2);
                paintTableau(g2);
                paintBanners(g2);
            } finally {
                g2.dispose();
            }
        }

        private void paintFelt(Graphics2D g2) {
            int w = getWidth();
            int h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, FELT_CENTER, w * 0.5f, h, FELT_EDGE));
            g2.fillRect(0, 0, w, h);
            // 木边
            int rail = Math.max(8, (int) (h * 0.016));
            g2.setPaint(new GradientPaint(0, 0, RAIL_LIGHT, 0, rail, RAIL_DARK));
            g2.fillRect(0, 0, w, rail);
            g2.setPaint(new GradientPaint(0, h - rail, RAIL_DARK, 0, h, RAIL_LIGHT));
            g2.fillRect(0, h - rail, w, rail);
            g2.setColor(new Color(198, 156, 88, 70));
            g2.drawLine(0, rail, w, rail);
            g2.drawLine(0, h - rail, w, h - rail);
        }

        /** 空槽位：虚线圆角框 + 淡淡的标记。 */
        private void paintSlots(Graphics2D g2) {
            // 发牌堆 / 弃牌堆 / 四个基础堆
            for (int slot = 0; slot < 7; slot++) {
                if (slot == 2) {
                    continue;   // 发牌堆与弃牌堆、基础堆之间空一格
                }
                int x = topRowX(slot);
                paintEmptySlot(g2, x, topY, slot == 0 ? t("solitaire.stock") : "");
            }
            // 牌列空位
            for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
                if (game.pileSize(SolitaireGame.Pile.TABLEAU, i) == 0) {
                    paintEmptySlot(g2, slotX[i], tableauY, "");
                }
            }
        }

        private void paintEmptySlot(Graphics2D g2, int x, int y, String label) {
            g2.setColor(new Color(0, 0, 0, 46));
            g2.fill(new RoundRectangle2D.Float(x, y, cardW, cardH, cardW * 0.12f, cardW * 0.12f));
            g2.setColor(new Color(255, 255, 255, 46));
            g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                    10f, new float[]{5f, 5f}, 0f));
            g2.draw(new RoundRectangle2D.Float(x + 1, y + 1, cardW - 2, cardH - 2,
                    cardW * 0.12f, cardW * 0.12f));
            if (!label.isEmpty()) {
                g2.setColor(new Color(255, 255, 255, 60));
                g2.setFont(Skin.font(Font.PLAIN, Math.max(9, (int) (cardW * 0.15))));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(label, x + (cardW - fm.stringWidth(label)) / 2,
                        y + cardH / 2 + fm.getAscent() / 3);
            }
        }

        /** 在指定横坐标画一张牌（CardArt 以左上角为原点）。 */
        private void paintCard(Graphics2D g2, com.example.gosim.poker.Card card, boolean hidden,
                               int x, int y, boolean highlighted) {
            Graphics2D g = (Graphics2D) g2.create();
            try {
                g.translate(x, 0);
                CardArt.paint(g, card, hidden, cardW, cardH, y, highlighted);
            } finally {
                g.dispose();
            }
        }

        private void paintStockAndWaste(Graphics2D g2) {
            List<SolitaireGame.Slot> stock = game.stock();
            if (!stock.isEmpty()) {
                // 发牌堆画三层，厚度感更接近真牌
                for (int i = Math.min(2, stock.size() - 1); i >= 0; i--) {
                    paintCard(g2, stock.get(stock.size() - 1 - i).card(), true,
                            topRowX(0), topY + i * 2, false);
                }
                if (stock.size() > 1) {
                    badge(g2, topRowX(0) + cardW - 16, topY + cardH - 14, String.valueOf(stock.size()));
                }
            }
            List<SolitaireGame.Slot> waste = game.waste();
            if (!waste.isEmpty()) {
                boolean selected = isSelected(SolitaireGame.Pile.WASTE, 0, waste.size() - 1);
                // 底下两张只露一点边，像随手码上去的一叠
                int show = Math.min(3, waste.size());
                for (int i = 0; i < show - 1; i++) {
                    g2.setColor(new Color(0, 0, 0, 40));
                    g2.fill(new RoundRectangle2D.Float(
                            topRowX(1) - (show - 1 - i) * 3f, topY + (show - 1 - i) * 1.5f,
                            cardW, cardH, cardW * 0.12f, cardW * 0.12f));
                }
                paintCard(g2, waste.get(waste.size() - 1).card(), false, topRowX(1),
                        topY - (selected ? 6 : 0), selected);
            }
        }

        private void paintFoundations(Graphics2D g2) {
            for (int i = 0; i < SolitaireGame.FOUNDATION_PILES; i++) {
                int x = topRowX(foundationSlot(i));
                List<SolitaireGame.Slot> pile = game.foundation(i);
                if (pile.isEmpty()) {
                    // 空基础堆用淡淡的花色符号当占位
                    g2.setColor(new Color(255, 255, 255, 55));
                    g2.setFont(new Font(Font.SERIF, Font.PLAIN, (int) (cardW * 0.55)));
                    String symbol = SolitaireGame.foundationSuit(i).symbol();
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(symbol, x + (cardW - fm.stringWidth(symbol)) / 2,
                            topY + cardH / 2 + fm.getAscent() / 3);
                } else {
                    boolean selected = isSelected(SolitaireGame.Pile.FOUNDATION, i, pile.size() - 1);
                    paintCard(g2, pile.get(pile.size() - 1).card(), false, x,
                            topY - (selected ? 6 : 0), selected);
                }
            }
        }

        private void paintTableau(Graphics2D g2) {
            for (int pile = 0; pile < SolitaireGame.TABLEAU_PILES; pile++) {
                int size = game.pileSize(SolitaireGame.Pile.TABLEAU, pile);
                int x = slotX[pile];
                for (int i = 0; i < size; i++) {
                    SolitaireGame.Slot slot = game.slotAt(SolitaireGame.Pile.TABLEAU, pile, i);
                    int y = cardY(pile, i);
                    boolean selected = isSelected(SolitaireGame.Pile.TABLEAU, pile, i);
                    paintCard(g2, slot.card(), !slot.faceUp(), x,
                            y - (selected ? 6 : 0), selected);
                }
                if (size == 0) {
                    paintEmptySlot(g2, x, tableauY, "");
                }
            }
            paintHint(g2);
        }

        /** 提示：在来源牌和落点各画一圈跳动金环。 */
        private void paintHint(Graphics2D g2) {
            if (hintMove == null || System.currentTimeMillis() > hintUntil) {
                return;
            }
            float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 180.0);
            g2.setColor(new Color(255, 214, 120, (int) (210 * pulse)));
            g2.setStroke(new BasicStroke(2.4f));
            drawMoveAnchor(g2, hintMove.from(), hintMove.fromIndex(), true);
            if (hintMove.action() == SolitaireGame.Action.MOVE) {
                drawMoveAnchor(g2, hintMove.to(), hintMove.toIndex(), false);
            }
        }

        private void drawMoveAnchor(Graphics2D g2, SolitaireGame.Pile pile, int index, boolean source) {
            int x;
            int y;
            switch (pile) {
                case STOCK -> {
                    x = topRowX(0);
                    y = topY;
                }
                case WASTE -> {
                    x = topRowX(1);
                    y = topY;
                }
                case FOUNDATION -> {
                    x = topRowX(foundationSlot(index));
                    y = topY;
                }
                default -> {
                    int size = game.pileSize(SolitaireGame.Pile.TABLEAU, index);
                    x = slotX[index];
                    y = size == 0 ? tableauY : cardY(index, size - 1);
                }
            }
            if (!source) {
                y = pile == SolitaireGame.Pile.TABLEAU
                        ? Math.max(tableauY, y) : topY;
            }
            g2.draw(new RoundRectangle2D.Float(x - 3, y - 3, cardW + 6, cardH + 6,
                    cardW * 0.16f, cardW * 0.16f));
        }

        /** 通关横幅 / 停住提示。 */
        private void paintBanners(Graphics2D g2) {
            if (!game.isWon()) {
                return;
            }
            int w = getWidth();
            int h = getHeight();
            g2.setColor(new Color(8, 26, 18, 150));
            g2.fillRect(0, h / 2 - 46, w, 92);
            g2.setColor(new Color(255, 226, 160));
            g2.setFont(Skin.font(Font.BOLD, Math.max(18, w / 34)));
            String text = t("solitaire.won", game.moveCount(), clock());
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, (w - fm.stringWidth(text)) / 2, h / 2 + fm.getAscent() / 3);
        }

        /** 牌堆角上的数字小徽标。 */
        private void badge(Graphics2D g2, int x, int y, String text) {
            g2.setColor(new Color(12, 30, 22, 210));
            g2.fill(new Ellipse2D.Float(x, y, 20, 20));
            g2.setColor(new Color(226, 198, 142));
            g2.setFont(Skin.font(Font.BOLD, 10));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, x + (20 - fm.stringWidth(text)) / 2f, y + 14);
        }

        // -------------------------------------------------------- 定位（测试与无障碍辅助用）

        /** 某个牌堆固定位置的牌心坐标：发牌堆/弃牌堆/基础堆在顶排，牌列按列尾算。 */
        Point slotCenter(SolitaireGame.Pile pile, int index) {
            measure();
            int x;
            int y;
            switch (pile) {
                case STOCK -> {
                    x = topRowX(0);
                    y = topY;
                }
                case WASTE -> {
                    x = topRowX(1);
                    y = topY;
                }
                case FOUNDATION -> {
                    x = topRowX(foundationSlot(index));
                    y = topY;
                }
                default -> {
                    int size = game.pileSize(SolitaireGame.Pile.TABLEAU, index);
                    x = slotX[index];
                    y = size == 0 ? tableauY : cardY(index, size - 1);
                }
            }
            return new Point(x + cardW / 2, y + cardH / 2);
        }

        // -------------------------------------------------------- 命中测试

        private boolean isSelected(SolitaireGame.Pile pile, int index, int position) {
            return selection != null && selection.pile() == pile
                    && selection.index() == index && selection.position() == position;
        }

        private int topRowSlot(SolitaireGame.Pile pile, int index) {
            return switch (pile) {
                case STOCK -> 0;
                case WASTE -> 1;
                case FOUNDATION -> foundationSlot(index);
                default -> -1;
            };
        }

        /** 找出鼠标点到的牌；没点中返回 null。 */
        private Sel hit(int px, int py) {
            measure();
            // 牌列：从上往下找（后画的在上层）。
            // 每张牌的判定区只占它「露出来的那一条」——上层牌盖住下层牌的部分
            // 归上层所有，否则下层牌被盖住的地方点不到，手感很别扭。
            for (int pile = 0; pile < SolitaireGame.TABLEAU_PILES; pile++) {
                int size = game.pileSize(SolitaireGame.Pile.TABLEAU, pile);
                for (int i = size - 1; i >= 0; i--) {
                    int y = cardY(pile, i);
                    // 本张牌露出的下边界：下一张牌（更靠下）的顶边；最后一张露到牌底
                    int bottom = (i + 1 < size) ? cardY(pile, i + 1) : y + cardH;
                    if (px >= slotX[pile] && px < slotX[pile] + cardW
                            && py >= y && py < bottom) {
                        return new Sel(SolitaireGame.Pile.TABLEAU, pile, i);
                    }
                }
            }
            // 弃牌堆只看最上面那张
            List<SolitaireGame.Slot> waste = game.waste();
            if (!waste.isEmpty() && inside(px, py, topRowX(1), topY)) {
                return new Sel(SolitaireGame.Pile.WASTE, 0, waste.size() - 1);
            }
            // 基础堆
            for (int i = 0; i < SolitaireGame.FOUNDATION_PILES; i++) {
                if (game.pileSize(SolitaireGame.Pile.FOUNDATION, i) > 0
                        && inside(px, py, topRowX(foundationSlot(i)), topY)) {
                    return new Sel(SolitaireGame.Pile.FOUNDATION, i,
                            game.pileSize(SolitaireGame.Pile.FOUNDATION, i) - 1);
                }
            }
            if (inside(px, py, topRowX(0), topY)) {
                return new Sel(SolitaireGame.Pile.STOCK, 0, 0);
            }
            return null;
        }

        /** 点在哪个空牌列上；不在空列上返回 -1。 */
        private int emptyColumnAt(int px, int py) {
            for (int pile = 0; pile < SolitaireGame.TABLEAU_PILES; pile++) {
                if (game.pileSize(SolitaireGame.Pile.TABLEAU, pile) == 0
                        && inside(px, py, slotX[pile], tableauY)) {
                    return pile;
                }
            }
            return -1;
        }

        private boolean inside(int px, int py, int x, int y) {
            return px >= x && px < x + cardW && py >= y && py < y + cardH;
        }

        // -------------------------------------------------------- 交互

        private void handleClick(MouseEvent e) {
            if (game.isWon()) {
                return;
            }
            stopAuto();
            Sel hit = hit(e.getX(), e.getY());
            if (hit == null) {
                // 点到空列：把选中的牌放进去（只有 K 放得下）
                int emptyColumn = emptyColumnAt(e.getX(), e.getY());
                if (emptyColumn >= 0 && selection != null
                        && tryMoveTo(new Sel(SolitaireGame.Pile.TABLEAU, emptyColumn, 0))) {
                    return;
                }
                selection = null;
                repaint();
                return;
            }
            if (hit.pile() == SolitaireGame.Pile.STOCK) {
                draw();
                return;
            }
            boolean doubleClick = e.getClickCount() >= 2 || e.getButton() == MouseEvent.BUTTON3;
            if (doubleClick && (hit.pile() == SolitaireGame.Pile.TABLEAU
                    || hit.pile() == SolitaireGame.Pile.WASTE)) {
                SolitaireGame.Move home = game.autoFoundation(hit.pile(), hit.index(), hit.position());
                if (home != null) {
                    applyMove(home);
                    return;
                }
            }
            if (selection != null && !sameCard(selection, hit) && tryMoveTo(hit)) {
                return;
            }
            // 选中 / 取消选中
            if (sameCard(selection, hit)) {
                selection = null;
            } else if (canPick(hit)) {
                selection = hit;
                playSound(SoundEffect.CLICK);
            } else {
                selection = null;
            }
            repaint();
        }

        private boolean sameCard(Sel a, Sel b) {
            return a != null && b != null && a.pile() == b.pile()
                    && a.index() == b.index() && a.position() == b.position();
        }

        private boolean canPick(Sel sel) {
            return switch (sel.pile()) {
                case WASTE -> true;
                case FOUNDATION -> true;
                case TABLEAU -> game.isRunStart(sel.index(), sel.position());
                default -> false;
            };
        }

        /** 把选中的牌搬到目标牌堆；不合法返回 false。 */
        private boolean tryMoveTo(Sel target) {
            Sel from = selection;
            int count = from.pile() == SolitaireGame.Pile.TABLEAU
                    ? game.pileSize(SolitaireGame.Pile.TABLEAU, from.index()) - from.position() : 1;
            SolitaireGame.Move move = null;
            switch (target.pile()) {
                case FOUNDATION -> move = SolitaireGame.Move.move(from.pile(), from.index(),
                        SolitaireGame.Pile.FOUNDATION, target.index(), count);
                case TABLEAU -> move = SolitaireGame.Move.move(from.pile(), from.index(),
                        SolitaireGame.Pile.TABLEAU, target.index(), count);
                default -> {
                    return false;
                }
            }
            if (game.canApply(move)) {
                applyMove(move);
                return true;
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- 按钮外观

    /** 深色扁平按钮：与扑克牌桌同一套木金配色，额外画一圈键盘焦点框。 */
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
            setMargin(new Insets(6, 13, 6, 13));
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
                boolean press = getModel().isPressed() && getModel().isArmed();
                int w = getWidth();
                int h = getHeight();
                Color top = !isEnabled() ? new Color(52, 58, 52)
                        : press ? new Color(38, 52, 40) : hover ? new Color(72, 96, 70) : new Color(52, 74, 56);
                Color bottom = !isEnabled() ? new Color(38, 44, 38)
                        : press ? new Color(26, 36, 28) : hover ? new Color(50, 70, 50) : new Color(36, 52, 40);
                g2.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 10, 10));
                g2.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), isEnabled() ? 150 : 60));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, 10, 10));
                g2.setColor(isEnabled() ? (hover ? new Color(255, 246, 220) : CREAM) : new Color(150, 156, 148));
                FontMetrics fm = g2.getFontMetrics();
                g2.setFont(getFont());
                g2.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                        (h - fm.getHeight()) / 2 + fm.getAscent());
                // 键盘焦点：虚线内框，纯鼠标用户看不到也不碍事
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
            return new Dimension(fm.stringWidth(getText()) + 30, 32);
        }
    }
}
