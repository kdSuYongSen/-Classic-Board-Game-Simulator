package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.mahjong.MahjongAi;
import com.example.gosim.mahjong.MahjongAutoPlayer;
import com.example.gosim.mahjong.MahjongGame;
import com.example.gosim.mahjong.Meld;
import com.example.gosim.mahjong.Tile;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

import static com.example.gosim.i18n.I18n.t;

/**
 * 麻将对局面板：单人（东风位）对三个 AI。
 * <p>桌面自绘：中央是四家的牌河与剩余牌数，下方是自己的手牌；别家只显示名字、
 * 手牌张数与副露文本。操作方式是点手牌选中、再点「打出」（双击可直接打出）；
 * 别人打牌后，能胡/碰/杠/吃的按钮会出现在手牌下方。</p>
 */
public final class MahjongPanel extends JPanel {

    private static final Color FELT_CENTER = new Color(40, 108, 78);
    private static final Color FELT_EDGE = new Color(12, 48, 36);
    private static final Color RAIL_DARK = new Color(52, 33, 19);
    private static final Color RAIL_LIGHT = new Color(104, 72, 42);
    private static final Color CREAM = new Color(246, 233, 208);
    private static final Color CREAM_DIM = new Color(205, 189, 160);
    private static final Color GOLD = new Color(198, 156, 88);

    private static final int CLAIM_WINDOW_MS = MahjongAutoPlayer.CLAIM_WINDOW_MS;

    private final Runnable onChange;
    private MahjongGame game;
    /** 本地执子座位：单机固定东位，联机时是本机在桌内的座位。 */
    private int localSeat = MahjongGame.HUMAN;
    /** 观战身份：不显示操作按钮，可以换桌/换视角。 */
    private boolean spectating;
    /** 联机时房主已经开了几张桌（观战用的桌号下拉）。 */
    private int tableCount = 1;
    private final JPanel spectatorBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    private final JComboBox<String> watchTableBox = new JComboBox<>();
    private final JComboBox<String> watchSeatBox = new JComboBox<>();
    private boolean suppressViewEvents;
    private com.example.gosim.mahjong.MahjongAuthority authority;
    /** 自动座位（AI）的节奏控制器；客人视角没有。 */
    private MahjongAutoPlayer driver;
    private final long seed;
    /** 本机看到抢牌窗口的时刻，用于测量反应时间与显示倒计时。 */
    private long claimShownAt;
    private boolean windowSeen;
    /** 可注入时钟：测试用它一次性推进抢牌窗口与 AI 节奏。 */
    private java.util.function.LongSupplier clock = System::currentTimeMillis;
    private final JLabel statusLabel = new JLabel();
    private final JLabel tipLabel = new JLabel();
    private final JPanel actionArea = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
    private final TableSurface surface;
    private final Timer aiTimer;

    /** 选中的手牌索引，-1 表示未选中。 */
    private int selected = -1;

    public MahjongPanel(Runnable onChange) {
        this(onChange, new java.util.Random().nextLong());
    }

    /** 固定种子的构造器，便于测试与复现。 */
    public MahjongPanel(Runnable onChange, long seed) {
        this.onChange = onChange;
        this.seed = seed;
        this.game = new MahjongGame(seed);
        this.driver = new MahjongAutoPlayer(game, new boolean[]{false, true, true, true}, seed);
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(FELT_EDGE);
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        // 首选尺寸别开太大：主窗口右侧还有信息栏，牌桌按实际宽度自适应，
        // 尺寸超过中央区就会横向滚动、把最右边两张手牌推到视口外
        setPreferredSize(new Dimension(780, 620));

        JLabel title = new JLabel(t("game.MAHJONG.label"));
        title.setFont(Skin.font(Font.BOLD, 18));
        title.setForeground(CREAM);
        statusLabel.setFont(Skin.font(Font.PLAIN, 12));
        statusLabel.setForeground(CREAM_DIM);
        JPanel titleRow = new JPanel(new BorderLayout(8, 0));
        titleRow.setOpaque(false);
        titleRow.add(title, BorderLayout.WEST);

        JPanel header = new JPanel(new BorderLayout(0, 2));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));
        header.add(titleRow, BorderLayout.NORTH);
        header.add(statusLabel, BorderLayout.CENTER);

        spectatorBar.setOpaque(false);
        watchTableBox.setFont(Skin.font(Font.PLAIN, 11));
        watchSeatBox.setFont(Skin.font(Font.PLAIN, 11));
        watchTableBox.addActionListener(e -> onWatchChanged());
        watchSeatBox.addActionListener(e -> onWatchChanged());
        JLabel tableCaption = new JLabel(t("mahjong.watch.table"));
        tableCaption.setForeground(CREAM_DIM);
        JLabel viewCaption = new JLabel(t("mahjong.watch.view"));
        viewCaption.setForeground(CREAM_DIM);
        spectatorBar.add(tableCaption);
        spectatorBar.add(watchTableBox);
        spectatorBar.add(viewCaption);
        spectatorBar.add(watchSeatBox);
        spectatorBar.setVisible(false);
        titleRow.add(spectatorBar, BorderLayout.EAST);

        surface = new TableSurface();
        actionArea.setOpaque(false);
        tipLabel.setFont(Skin.font(Font.PLAIN, 11));
        tipLabel.setForeground(CREAM_DIM);
        tipLabel.setHorizontalAlignment(SwingConstants.CENTER);
        tipLabel.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 0));

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(actionArea, BorderLayout.NORTH);
        south.add(tipLabel, BorderLayout.SOUTH);

        add(header, BorderLayout.NORTH);
        add(surface, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        aiTimer = new Timer(45, e -> tick());
        aiTimer.setRepeats(true);
        refresh();
    }

    // ---------------------------------------------------------------- 对外

    /** 供测试读取当前牌局。 */
    MahjongGame game() {
        return game;
    }

    /** 供测试模拟点击。 */
    TableSurface surface() {
        return surface;
    }

    /** 测试用：手动驱动一次 AI 回合（不依赖 Swing Timer）。 */
    void aiTickForTests() {
        tick();
    }

    /** 测试用：替换时钟，便于确定性地推进抢牌窗口。 */
    void setClockForTests(java.util.function.LongSupplier clock) {
        this.clock = clock == null ? System::currentTimeMillis : clock;
    }

    /** 测试用：外部直接改了牌局之后，重建按钮与状态。 */
    void refreshForTests() {
        refresh();
    }

    public boolean isFinished() {
        return game.isFinished();
    }

    /** 当前是不是观战身份：不显示操作按钮（跟某一家视角时仍会显示那家的手牌）。 */
    public boolean isSpectator() {
        return spectating;
    }

    /** 右侧速度榜用：本机视角的座位（观战为 -1）。 */
    int localSeatForUi() {
        return localSeat;
    }

    /** 接入联机权威对局：房主持有真实牌局，客人只提交意图。 */
    public void setAuthority(com.example.gosim.mahjong.MahjongAuthority authority) {
        this.authority = authority;
        aiTimer.stop();
        resetClaimWindow();
        selected = -1;
        if (authority == null) {
            // 断开联机后不再自动跑 AI：这副牌可能只是客人视角的裁剪快照
            this.localSeat = MahjongGame.HUMAN;
            this.spectating = false;
            this.driver = null;
            rebuildSpectatorBar();
            refresh();
            return;
        }
        this.game = authority.game();
        this.localSeat = authority.mySeat();
        this.spectating = authority.isSpectator();
        // 联机时房主也不再由面板驱动：大厅统一推进所有桌，避免两套定时器抢节奏
        this.driver = null;
        rebuildSpectatorBar();
        refresh();
    }

    /** 房主/客人拿到当前桌数后调用：刷新观战下拉。 */
    public void setTableCount(int tableCount) {
        int next = Math.max(1, tableCount);
        if (next == this.tableCount) {
            return;
        }
        this.tableCount = next;
        rebuildSpectatorBar();
    }

    /** 观战：换桌或换视角（-1 = 上帝视角）。 */
    private void onWatchChanged() {
        if (suppressViewEvents || !spectating || authority == null) {
            return;
        }
        int table = Math.max(0, watchTableBox.getSelectedIndex());
        int follow = watchSeatBox.getSelectedIndex() - 1;
        authority.perform("watch|" + table + "|" + follow);
        localSeat = follow;
        selected = -1;
        refresh();
    }

    private void rebuildSpectatorBar() {
        spectatorBar.setVisible(spectating);
        if (!spectating) {
            return;
        }
        suppressViewEvents = true;
        try {
            if (watchTableBox.getItemCount() != tableCount) {
                int keep = watchTableBox.getSelectedIndex();
                watchTableBox.removeAllItems();
                for (int i = 0; i < tableCount; i++) {
                    watchTableBox.addItem(t("mahjong.table", i + 1));
                }
                watchTableBox.setSelectedIndex(Math.max(0, Math.min(keep, tableCount - 1)));
            }
            if (watchSeatBox.getItemCount() != MahjongGame.SEATS + 1) {
                watchSeatBox.removeAllItems();
                watchSeatBox.addItem(t("mahjong.watch.god"));
                for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
                    watchSeatBox.addItem(game.player(seat).name());
                }
            }
        } finally {
            suppressViewEvents = false;
        }
        spectatorBar.revalidate();
        spectatorBar.repaint();
    }

    /** 开新一局（保留比分）。联机时由房主执行并广播。 */
    public void newRound() {
        aiTimer.stop();
        selected = -1;
        resetClaimWindow();
        if (authority != null) {
            authority.perform("newround");
            refresh();
            return;
        }
        game.startRound();
        playSound(SoundEffect.SHUFFLE);
        refresh();
    }

    /** 清空比分重开。 */
    public void resetScores() {
        aiTimer.stop();
        selected = -1;
        resetClaimWindow();
        if (authority != null) {
            authority.perform("reset");
            refresh();
            return;
        }
        game.resetAll();
        playSound(SoundEffect.SHUFFLE);
        refresh();
    }

    @Override
    public void removeNotify() {
        aiTimer.stop();
        super.removeNotify();
    }

    // ---------------------------------------------------------------- 刷新

    private void refresh() {
        trackClaimWindow();
        updateStatus();
        rebuildActions();
        surface.repaint();
        if (onChange != null) {
            onChange.run();
        }
        scheduleTick();
    }

    /** 记录本机第一次看到抢牌窗口的时刻；窗口关掉后清零。 */
    private void trackClaimWindow() {
        boolean open = game.claimWindowOpen();
        if (open && !windowSeen) {
            claimShownAt = clock.getAsLong();
        } else if (!open) {
            claimShownAt = 0;
        }
        windowSeen = open;
    }

    /** 本机这次抢牌用了多少毫秒；没看到窗口就按 0 算。 */
    private int reactionMs() {
        if (claimShownAt == 0) {
            return 0;
        }
        long elapsed = clock.getAsLong() - claimShownAt;
        return (int) Math.max(0, Math.min(MahjongGame.MAX_REACTION_MS, elapsed));
    }

    /** 联机：收到权威快照后刷新。 */
    public void refreshRemote() {
        if (authority != null) {
            this.game = authority.game();
        }
        refresh();
    }

    private void updateStatus() {
        if (game.isFinished()) {
            statusLabel.setText(t("mahjong.statusOver", game.round(), seatName(game.dealer()),
                    scoreLine()));
        } else {
            statusLabel.setText(t("mahjong.status", game.round(), seatName(game.dealer()),
                    game.wallCount(), scoreLine()));
        }
        String ready = "";
        if (!game.isFinished() && !isSpectator() && game.player(localSeat).handSize() % 3 == 1) {
            List<Tile> waits = game.waits(localSeat);
            ready = waits.isEmpty() ? t("mahjong.noReady") : t("mahjong.ready", tileNames(waits));
        }
        String tip = game.lastAction();
        if (game.claimWindowOpen() && claimShownAt > 0) {
            long left = Math.max(0, CLAIM_WINDOW_MS - (clock.getAsLong() - claimShownAt));
            tip = t("mahjong.claimCountdown",
                    String.format(java.util.Locale.ROOT, "%.1f", left / 1000.0)) + "  " + tip;
        }
        tipLabel.setText(tip + (ready.isEmpty() ? "" : "   " + ready));
    }

    private String scoreLine() {
        return t("mahjong.scoreLine",
                game.player(0).score(), game.player(1).score(),
                game.player(2).score(), game.player(3).score());
    }

    private String seatName(int seat) {
        return game.player(seat).name();
    }

    private static String tileNames(List<Tile> tiles) {
        StringBuilder sb = new StringBuilder();
        for (Tile tile : tiles) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(tile.shortName());
        }
        return sb.toString();
    }

    /** 需要推进时启动定时器：抢牌判定中，或轮到 AI。 */
    private void scheduleTick() {
        if (driver == null) {
            // 客人只是看快照：窗口开着时留着定时器刷新倒计时，关掉就停
            if (game.claimWindowOpen()) {
                aiTimer.start();
            } else {
                aiTimer.stop();
            }
            return;
        }
        if (game.isFinished() || (game.canDiscard(localSeat) && !game.claimWindowOpen())) {
            aiTimer.stop();
            return;
        }
        aiTimer.start();
    }

    /** 定时推进：AI 的抢牌反应、判定窗口到点结算，或者 AI 回合出牌。 */
    private void tick() {
        if (driver == null) {
            if (game.claimWindowOpen()) {
                updateStatus();
                surface.repaint();
            } else {
                aiTimer.stop();
            }
            return;
        }
        long now = clock.getAsLong();
        if (driver.tick(now)) {
            selected = -1;
            if (authority != null) {
                authority.publish();
            }
            refresh();
            return;
        }
        if (game.claimWindowOpen()) {
            updateStatus();
            surface.repaint();
            return;
        }
        if (game.isFinished() || game.canDiscard(localSeat)) {
            aiTimer.stop();
        }
    }

    private void resetClaimWindow() {
        claimShownAt = 0;
        windowSeen = false;
    }

    private void playSound(SoundEffect effect) {
        if (isShowing()) {
            SoundController.get().play(effect);
        }
    }

    // ---------------------------------------------------------------- 操作

    private void discardSelected() {
        if (selected < 0) {
            return;
        }
        if (authority != null) {
            authority.perform("discard|" + selected);
            selected = -1;
            refresh();
            return;
        }
        String result = game.discard(localSeat, selected);
        selected = -1;
        playSound(SoundEffect.STONE);
        tipLabel.setText(result);
        refresh();
    }

    private void chooseClaim(MahjongGame.Claim claim) {
        int reaction = reactionMs();
        if (authority != null) {
            int index = game.claimsFor(localSeat).indexOf(claim);
            if (index >= 0) {
                authority.perform("claim|" + index + "|" + reaction);
            }
            selected = -1;
            refresh();
            return;
        }
        String result = game.submitClaim(localSeat, claim, reaction);
        selected = -1;
        if (claim.type() == MahjongGame.ClaimType.HU) {
            playSound(SoundEffect.CAPTURE);
        }
        tipLabel.setText(result);
        refresh();
    }

    private void passClaim() {
        if (authority != null) {
            authority.perform("pass");
            selected = -1;
            refresh();
            return;
        }
        String result = game.passClaim(localSeat);
        selected = -1;
        tipLabel.setText(result);
        refresh();
    }

    private void selfDrawWin() {
        if (authority != null) {
            authority.perform("win");
            refresh();
            return;
        }
        String result = game.selfDrawWin(localSeat);
        playSound(SoundEffect.CAPTURE);
        tipLabel.setText(result);
        refresh();
    }

    private void concealedKong(Tile tile) {
        if (authority != null) {
            authority.perform("kong|" + tile.kind());
            selected = -1;
            refresh();
            return;
        }
        String result = game.concealedKong(localSeat, tile);
        selected = -1;
        tipLabel.setText(result);
        refresh();
    }

    private void addedKong(Tile tile) {
        if (authority != null) {
            authority.perform("addkong|" + tile.kind());
            selected = -1;
            refresh();
            return;
        }
        String result = game.addedKong(localSeat, tile);
        selected = -1;
        tipLabel.setText(result);
        refresh();
    }

    /** 按钮区按当前状态重建：结束时给「下一局/重置比分」，能响应时给胡碰杠吃过。 */
    private void rebuildActions() {
        actionArea.removeAll();
        if (game.isFinished()) {
            if (authority == null || authority.isHost()) {
                actionArea.add(toolButton(t("mahjong.btn.newRound"), this::newRound));
            }
            if (authority == null) {
                actionArea.add(toolButton(t("mahjong.btn.resetScores"), this::resetScores));
            }
        } else if (!isSpectator() && game.claimWindowOpen()
                && !game.hasPassed(localSeat) && !game.hasResponded(localSeat)
                && !game.claimsFor(localSeat).isEmpty()) {
            for (MahjongGame.Claim claim : game.claimsFor(localSeat)) {
                actionArea.add(toolButton(claimLabel(claim), () -> chooseClaim(claim)));
            }
            actionArea.add(toolButton(t("mahjong.btn.pass"), this::passClaim));
        } else if (!isSpectator() && game.claimWindowOpen() && game.hasResponded(localSeat)) {
            JButton waiting = toolButton(t("mahjong.claimWaiting",
                    String.format(java.util.Locale.ROOT, "%.2fs", reactionMs() / 1000.0)), () -> { });
            waiting.setEnabled(false);
            actionArea.add(waiting);
        } else if (!isSpectator() && game.canDiscard(localSeat)) {
            if (game.canSelfDraw(localSeat)) {
                actionArea.add(toolButton(t("mahjong.btn.hu"), this::selfDrawWin));
            }
            for (Tile tile : game.concealedKongOptions(localSeat)) {
                actionArea.add(toolButton(t("mahjong.btn.concealedKong", tile.shortName()),
                        () -> concealedKong(tile)));
            }
            for (Tile tile : game.addedKongOptions(localSeat)) {
                actionArea.add(toolButton(t("mahjong.btn.addedKong", tile.shortName()),
                        () -> addedKong(tile)));
            }
            JButton discard = toolButton(t("mahjong.btn.discard"), this::discardSelected);
            discard.setEnabled(selected >= 0);
            actionArea.add(discard);
        }
        actionArea.revalidate();
        actionArea.repaint();
    }

    private String claimLabel(MahjongGame.Claim claim) {
        return switch (claim.type()) {
            case HU -> t("mahjong.btn.hu");
            case PON -> t("mahjong.btn.pon", claim.tile().shortName());
            case KONG -> t("mahjong.btn.kong", claim.tile().shortName());
            case CHI -> t("mahjong.btn.chi", claim.display());
        };
    }

    private JButton toolButton(String text, Runnable action) {
        JButton button = new ToolButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    // ---------------------------------------------------------------- 牌桌

    /** 毡面牌桌：负责布局、绘制与点击命中。 */
    final class TableSurface extends JPanel {

        private int tileW;
        private int tileH;
        private int handX0;
        private int handY;
        private static final int SMALL_W = 24;
        private static final int SMALL_H = 33;

        TableSurface() {
            setOpaque(true);
            setBackground(FELT_EDGE);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(t("game.MAHJONG.label"));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    handleClick(e);
                }
            });
        }

        private void measure() {
            int w = getWidth();
            int h = getHeight();
            tileW = Math.max(30, Math.min(46, (w - 100) / 14));
            tileH = (int) Math.round(tileW * 1.36);
            int total = tileW * 14 + 3 * 13;
            if (total > w - 40) {
                tileW = Math.max(24, (w - 40 - 39) / 14);
                tileH = (int) Math.round(tileW * 1.36);
            }
            int count = localSeat < 0 ? 1 : Math.max(1, game.player(localSeat).handSize());
            handX0 = (w - (tileW * count + 3 * (count - 1))) / 2;
            handY = h - tileH - 12;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                measure();
                paintFelt(g2);
                paintRivers(g2);
                paintCenter(g2);
                paintHumanMelds(g2);
                paintHumanHand(g2);
                paintBanner(g2);
            } finally {
                g2.dispose();
            }
        }

        private void paintFelt(Graphics2D g2) {
            int w = getWidth();
            int h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, FELT_CENTER, w * 0.5f, h, FELT_EDGE));
            g2.fillRect(0, 0, w, h);
            int rail = Math.max(8, (int) (h * 0.014));
            g2.setPaint(new GradientPaint(0, 0, RAIL_LIGHT, 0, rail, RAIL_DARK));
            g2.fillRect(0, 0, w, rail);
            g2.setPaint(new GradientPaint(0, h - rail, RAIL_DARK, 0, h, RAIL_LIGHT));
            g2.fillRect(0, h - rail, w, rail);
            g2.setColor(new Color(198, 156, 88, 70));
            g2.drawLine(0, rail, w, rail);
            g2.drawLine(0, h - rail, w, h - rail);
        }

        /** 四家牌河：上西、右南、左北、下自己。每家 4 列 3 行，超过 12 张只显示最后一页。 */
        private void paintRivers(Graphics2D g2) {
            int cx = getWidth() / 2;
            int cy = getHeight() / 2 - 10;
            int stepX = SMALL_W + 3;
            int stepY = SMALL_H + 3;
            int upY = cy - 3 * stepY - 50;
            int downY = cy + 60;
            paintRiver(g2, 2, cx - 2 * stepX - SMALL_W / 2, upY);
            paintRiver(g2, 0, cx - 2 * stepX - SMALL_W / 2, downY);
            paintRiver(g2, 3, cx - 198, cy - (int) (1.5 * stepY));
            paintRiver(g2, 1, cx + 90, cy - (int) (1.5 * stepY));
        }

        private void paintRiver(Graphics2D g2, int seat, int x0, int y0) {
            List<Tile> discards = game.player(seat).discards();
            int shown = Math.min(discards.size(), 12);
            int start = discards.size() - shown;
            int cols = 4;
            int rows = Math.max(1, (shown + cols - 1) / cols);
            for (int i = 0; i < shown; i++) {
                int col = i % cols;
                int row = i / cols;
                TileArt.paint(g2, discards.get(start + i), x0 + col * (SMALL_W + 3),
                        y0 + row * (SMALL_H + 3), SMALL_W, SMALL_H, false, false);
            }
            // 座位名牌 + 手牌张数 + 副露（一行文字，避免和牌河抢位置）
            StringBuilder label = new StringBuilder(seatName(seat));
            if (seat == localSeat) {
                label.append(t("mahjong.youMark"));
            }
            label.append(' ').append(t("mahjong.handCount", game.player(seat).handSize()));
            int meldShown = 0;
            for (Meld meld : game.player(seat).melds()) {
                if (meldShown == 3) {
                    label.append(" …");
                    break;
                }
                label.append(" · ").append(meldLabel(meld));
                meldShown++;
            }
            if (discards.size() > shown) {
                label.append(" +").append(discards.size() - shown);
            }
            String text = label.toString();
            g2.setFont(Skin.font(Font.BOLD, 11));
            g2.setColor(seat == game.current() ? new Color(255, 214, 120) : CREAM_DIM);
            FontMetrics fm = g2.getFontMetrics();
            int labelY = seat == 0 ? y0 + rows * (SMALL_H + 3) + 12 : y0 - 10;
            int labelX;
            if (seat == 1) {
                labelX = x0;
            } else if (seat == 3) {
                labelX = x0 + cols * (SMALL_W + 3) - fm.stringWidth(text);
            } else {
                labelX = x0 + (cols * (SMALL_W + 3) - fm.stringWidth(text)) / 2;
            }
            // 牌桌边缘留一点余量，别让长名牌跑出面板
            labelX = Math.max(8, Math.min(getWidth() - fm.stringWidth(text) - 8, labelX));
            g2.drawString(text, labelX, labelY);
        }

        /** 中央信息：牌墙剩余、局数、庄家，以及四家副露文本。 */
        private void paintCenter(Graphics2D g2) {
            int cx = getWidth() / 2;
            int cy = getHeight() / 2 - 10;
            int boxW = 150;
            int boxH = 74;
            g2.setColor(new Color(8, 28, 20, 150));
            g2.fill(new RoundRectangle2D.Float(cx - boxW / 2f, cy - boxH / 2f, boxW, boxH, 16, 16));
            g2.setColor(new Color(198, 156, 88, 120));
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Float(cx - boxW / 2f, cy - boxH / 2f, boxW, boxH, 16, 16));

            g2.setFont(Skin.font(Font.BOLD, 15));
            g2.setColor(CREAM);
            String wall = t("mahjong.wallLeft", game.wallCount());
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(wall, cx - fm.stringWidth(wall) / 2, cy - 6);

            g2.setFont(Skin.font(Font.PLAIN, 11));
            g2.setColor(CREAM_DIM);
            String info = t("mahjong.roundInfo", game.round(), seatName(game.dealer()));
            fm = g2.getFontMetrics();
            g2.drawString(info, cx - fm.stringWidth(info) / 2, cy + 14);
            String turn = game.isFinished()
                    ? t("mahjong.finishedMark")
                    : t("mahjong.turnMark", seatName(game.current()));
            g2.setColor(game.isFinished() ? GOLD : new Color(255, 214, 120));
            g2.drawString(turn, cx - g2.getFontMetrics().stringWidth(turn) / 2, cy + 32);
        }

        private String meldLabel(Meld meld) {
            String type = switch (meld.type()) {
                case CHI -> t("mahjong.btn.chiShort");
                case PON -> t("mahjong.btn.ponShort");
                case KONG_EXPOSED, KONG_CONCEALED, KONG_ADDED -> t("mahjong.btn.kongShort");
            };
            return type + meld.mainTile().shortName();
        }

        /** 人类副露：手牌上方一行。 */
        private void paintHumanMelds(Graphics2D g2) {
            if (localSeat < 0) {
                return;
            }
            List<Meld> melds = game.player(localSeat).melds();
            if (melds.isEmpty()) {
                return;
            }
            int x = handX0;
            int y = handY - SMALL_H - 10;
            for (Meld meld : melds) {
                for (Tile tile : meld.tiles()) {
                    TileArt.paint(g2, tile, x, y, SMALL_W, SMALL_H, false, false);
                    x += SMALL_W + 2;
                }
                x += 8;
            }
        }

        private void paintHumanHand(Graphics2D g2) {
            if (localSeat < 0) {
                return;
            }
            List<Tile> hand = game.player(localSeat).hand();
            for (int i = 0; i < hand.size(); i++) {
                int x = handX0 + i * (tileW + 3);
                TileArt.paint(g2, hand.get(i), x, handY, tileW, tileH, false, i == selected);
            }
        }

        /** 结束横幅：贴在牌桌顶部，避免遮住牌河与手牌。 */
        private void paintBanner(Graphics2D g2) {
            if (!game.isFinished()) {
                return;
            }
            int w = getWidth();
            String text = game.lastAction();
            int size = 15;
            Font font = Skin.font(Font.BOLD, size);
            FontMetrics fm = g2.getFontMetrics(font);
            while (size > 11 && fm.stringWidth(text) + 40 > w - 30) {
                size--;
                font = Skin.font(Font.BOLD, size);
                fm = g2.getFontMetrics(font);
            }
            int bw = Math.min(w - 24, fm.stringWidth(text) + 40);
            int bh = fm.getHeight() + 14;
            int bx = (w - bw) / 2;
            int by = 6;
            g2.setColor(new Color(8, 26, 18, 195));
            g2.fill(new RoundRectangle2D.Float(bx, by, bw, bh, 14, 14));
            g2.setColor(new Color(255, 226, 160));
            g2.setFont(font);
            g2.drawString(text, bx + (bw - fm.stringWidth(text)) / 2,
                    by + bh / 2 + fm.getAscent() / 2 - 2);
        }

        // -------------------------------------------------------- 命中

        int handIndexAt(int px, int py) {
            if (localSeat < 0) {
                return -1;
            }
            measure();
            if (py < handY - 10 || py > handY + tileH) {
                return -1;
            }
            int step = tileW + 3;
            int index = (px - handX0) / step;
            if (index < 0 || index >= game.player(localSeat).handSize()) {
                return -1;
            }
            // 牌与牌之间的 3px 缝隙归左邻，避免点空
            return index;
        }

        /** 手牌某张的中心坐标（测试模拟点击用）。 */
        java.awt.Point handCenter(int index) {
            measure();
            return new java.awt.Point(handX0 + index * (tileW + 3) + tileW / 2,
                    handY + tileH / 2);
        }

        private void handleClick(MouseEvent e) {
            if (game.isFinished()) {
                return;
            }
            int index = handIndexAt(e.getX(), e.getY());
            if (index < 0) {
                return;
            }
            if (e.getClickCount() >= 2) {
                selected = index;
                discardSelected();
                return;
            }
            selected = selected == index ? -1 : index;
            surface.repaint();
            rebuildActions();
        }
    }

    // ---------------------------------------------------------------- 按钮外观

    /** 深色扁平按钮，与接龙/扑克牌桌同一套木金配色。 */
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
