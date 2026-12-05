package com.example.gosim.ui;

import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.poker.*;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * 扑克通用面板：绿色毡面牌桌 + 重叠手牌 + 座位行 + 右侧牌局记录。
 * <p>牌桌背景（毡面、木边、麻点、中央花色暗纹）全部由 Java2D 现画，随窗口缩放不失真，
 * 也不需要额外贴图资源。牌面为自绘：角标点数花色、中央点数排列、JQK 花牌与牌背纹样。</p>
 */
public final class PokerPanel extends JPanel {

    // 牌桌配色
    private static final Color FELT_CENTER = new Color(48, 112, 82);
    private static final Color FELT_EDGE = new Color(14, 52, 38);
    private static final Color RAIL_DARK = new Color(52, 33, 19);
    private static final Color RAIL_LIGHT = new Color(104, 72, 42);
    private static final Color CREAM = new Color(246, 233, 208);
    private static final Color CREAM_DIM = new Color(205, 189, 160);
    private static final Color GOLD = new Color(198, 156, 88);

    // 牌尺寸
    private static final int CARD_W = 74;
    private static final int CARD_H = 104;
    private static final int CARD_LIFT = 12;      // 选中时抬起的空间
    private static final int SEAT_CARD_W = 58;
    private static final int SEAT_CARD_H = 82;

    private final PokerVariant variant;
    /** 本地座位：单机是 0 号，联机时客人是 1 号。 */
    private int mySeat = 0;
    /** 联机权威链路；非空时本地只发意图，结果由房主裁决后广播。 */
    /** 联机权威链路；单人模式为 null。 */
    private com.example.gosim.net.Authority authority;
    private final Runnable onChange;
    private BlackjackGame blackjack;
    /** 联机双人对决用的 21 点引擎；非空时走双人界面。 */
    private BlackjackDuelGame duel;
    private ZhaJinHuaGame zjh;
    private DouDizhuGame ddz;
    private TexasHoldemGame holdem;

    private final JPanel seatsStack = new JPanel();     // 对手 / 庄家
    private final JPanel centerStack = new JPanel();    // 公共牌、底牌、最后一手
    private final CardFan handFan = new CardFan(CARD_W, CARD_H, true);
    private JPanel handWrap;
    private final JPanel actionArea = new JPanel();
    /** AI 行动按钮常驻实例：牌桌每次 refresh 都会重建动作区，但这个按钮的状态要留住。 */
    private final JButton autoAiButton = button(t("poker.aiAct"), () -> { });
    private final AutoAiToggle autoAi;
    private final JLabel titleLabel = new JLabel();
    private final JLabel statusLabel = new JLabel();
    private final JLabel handLabel = new JLabel();
    private final JTextArea logArea = new JTextArea(6, 40);

    /** 当前玩法（联机时用它决定权威对局的类型）。 */
    public PokerVariant variant() {
        return variant;
    }

    /**
     * 接入联机权威对局：面板改用权威对象里的对局实例，并把动作交给房主裁决。
     * <p>客人是 1 号座位：自己的手牌在下方，别人的底牌由房主裁剪后广播，根本不过网。</p>
     */
    public void setAuthority(PokerAuthority authority) {
        this.authority = authority;
        if (authority == null) {
            return;
        }
        this.mySeat = authority.mySeat();
        this.blackjack = authority.blackjack();
        this.zjh = authority.zjh();
        this.ddz = authority.ddz();
        this.holdem = authority.holdem();
        refresh();
    }

    /** 收到权威快照后刷新。 */
    public void refreshRemote() {
        refresh();
    }

    /** 某个座位的底牌（联机验证用；客人只能看到自己的）。 */
    public java.util.List<com.example.gosim.poker.Card> zjhSeat(int seat) {
        return zjh == null ? java.util.List.of() : zjh.seat(seat).cards();
    }

    /** 当前底池（联机验证用）。 */
    public int zjhPot() {
        return zjh == null ? 0 : zjh.pot();
    }

    /**
     * 接入联机双人对决（21 点专用）。
     * <p>双人模式下不用单人的那套引擎：双方各拿一手牌、共享牌靴、摊牌比大小。</p>
     */
    public void setDuelAuthority(com.example.gosim.poker.PokerDuelAuthority authority) {
        this.authority = authority;
        this.duel = authority.duel();
        this.mySeat = authority.mySeat();
        refresh();
    }

    /** 联机：把动作上行给房主裁决；返回 true 表示已上行，本地不要再执行。 */
    private boolean remoteAct(String action) {
        if (authority == null) {
            return false;
        }
        authority.perform(action);
        refresh();
        return true;
    }

    public PokerPanel(PokerVariant variant, Runnable onChange) {
        this.variant = variant;
        this.onChange = onChange;
        buildUI();
        autoAi = new AutoAiToggle(autoAiButton, this::isAiTurn, this::runScheduledAi);
        newRound();
    }

    // ---------------------------------------------------------------- 界面骨架

    private void buildUI() {
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(FELT_EDGE);
        setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        setPreferredSize(new Dimension(880, 640));

        add(buildHeader(), BorderLayout.NORTH);

        // 中间：座位（上） / 公共牌（中） / 手牌（下）
        JPanel tableBody = new JPanel(new BorderLayout(0, 6));
        tableBody.setOpaque(false);

        seatsStack.setLayout(new BoxLayout(seatsStack, BoxLayout.Y_AXIS));
        seatsStack.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        seatsStack.setOpaque(false);
        // 座位块整体居中，块内各行左对齐，名牌才会排成一条竖线
        JPanel seatsWrap = new JPanel(new GridBagLayout());
        seatsWrap.setOpaque(false);
        seatsWrap.add(seatsStack);
        tableBody.add(seatsWrap, BorderLayout.NORTH);

        centerStack.setLayout(new BoxLayout(centerStack, BoxLayout.Y_AXIS));
        centerStack.setOpaque(false);
        JPanel centerWrap = new JPanel(new GridBagLayout());
        centerWrap.setOpaque(false);
        centerWrap.add(centerStack);
        tableBody.add(centerWrap, BorderLayout.CENTER);

        handWrap = new JPanel(new BorderLayout(0, 2));
        handWrap.setOpaque(false);
        handWrap.setBorder(BorderFactory.createEmptyBorder(2, 0, 16, 0));
        handLabel.setFont(Skin.font(Font.PLAIN, 12));
        handLabel.setForeground(CREAM_DIM);
        handLabel.setHorizontalAlignment(SwingConstants.CENTER);
        handWrap.add(handLabel, BorderLayout.NORTH);
        handWrap.add(handFan, BorderLayout.CENTER);
        tableBody.add(handWrap, BorderLayout.SOUTH);
        // 21点的牌直接摆在桌面中央（分牌时也能同时看到多手），底部手牌区只给其它玩法用
        handWrap.setVisible(variant != PokerVariant.BLACKJACK);

        add(tableBody, BorderLayout.CENTER);
        add(buildLog(), BorderLayout.EAST);
        add(buildActionBar(), BorderLayout.SOUTH);
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout(8, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, new Color(8, 26, 18, 170),
                        0, getHeight(), new Color(8, 26, 18, 0)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(6, 10, 8, 10));

        titleLabel.setText(variant.label());
        titleLabel.setFont(Skin.font(Font.BOLD, 19));
        titleLabel.setForeground(CREAM);

        statusLabel.setFont(Skin.font(Font.PLAIN, 12));
        statusLabel.setForeground(CREAM_DIM);

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);
        left.add(titleLabel);
        left.add(Box.createVerticalStrut(2));
        left.add(statusLabel);
        header.add(left, BorderLayout.WEST);
        return header;
    }

    private JComponent buildLog() {
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setOpaque(false);
        logArea.setForeground(CREAM_DIM);
        logArea.setCaretColor(CREAM_DIM);
        logArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        JScrollPane scroll = new JScrollPane(logArea);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(212, 120));

        JLabel caption = new JLabel(t("poker.log"));
        caption.setFont(Skin.font(Font.BOLD, 12));
        caption.setForeground(GOLD);
        caption.setBorder(BorderFactory.createEmptyBorder(8, 10, 2, 10));

        JPanel panel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                Skin.quality(g2);
                g2.setColor(new Color(10, 28, 20, 165));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 10, 10));
                g2.setColor(new Color(198, 156, 88, 90));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, 10, 10));
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 2));
        panel.add(caption, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildActionBar() {
        actionArea.setLayout(new FlowLayout(FlowLayout.CENTER, 8, 8));
        actionArea.setOpaque(false);

        JPanel bar = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, new Color(8, 26, 18, 0),
                        0, getHeight(), new Color(8, 26, 18, 185)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(198, 156, 88, 70));
                g2.drawLine(0, 0, getWidth(), 0);
                g2.dispose();
            }
        };
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        bar.add(actionArea, BorderLayout.CENTER);
        return bar;
    }

    /** 牌桌底：木边 + 毡面 + 麻点 + 中央花色暗纹 + 暗角。 */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            Skin.quality(g2);
            int w = getWidth();
            int h = getHeight();

            // 木边
            g2.setPaint(new GradientPaint(0, 0, RAIL_LIGHT, 0, h, RAIL_DARK));
            g2.fillRect(0, 0, w, h);

            // 毡面（留出木边厚度）
            int rail = Math.max(10, Math.min(18, Math.min(w, h) / 42));
            int fx = rail, fy = rail, fw = w - rail * 2, fh = h - rail * 2;
            g2.setPaint(new RadialGradientPaint(
                    new java.awt.geom.Point2D.Float(fx + fw * 0.42f, fy + fh * 0.38f),
                    Math.max(fw, fh) * 0.72f,
                    new float[]{0f, 0.62f, 1f},
                    new Color[]{FELT_CENTER, new Color(32, 84, 60), FELT_EDGE}));
            g2.fill(new RoundRectangle2D.Float(fx, fy, fw, fh, rail * 1.6f, rail * 1.6f));

            // 毡面麻点：固定种子，重绘时不会闪烁
            java.util.Random rnd = new java.util.Random(20240501L);
            int dots = Math.max(600, (fw * fh) / 900);
            for (int i = 0; i < dots; i++) {
                int x = fx + rnd.nextInt(Math.max(1, fw));
                int y = fy + rnd.nextInt(Math.max(1, fh));
                g2.setColor(rnd.nextBoolean() ? new Color(255, 255, 255, 9) : new Color(0, 0, 0, 12));
                g2.fillOval(x, y, 1, 1);
            }

            // 中央花色暗纹
            paintSuitWatermark(g2, fx + fw / 2f, fy + fh * 0.44f, Math.min(fw, fh) * 0.30f);

            // 木边内侧阴影，让毡面像嵌进桌子里
            g2.setStroke(new BasicStroke(rail * 1.2f));
            g2.setColor(new Color(0, 0, 0, 70));
            g2.draw(new RoundRectangle2D.Float(fx, fy, fw, fh, rail * 1.6f, rail * 1.6f));
            g2.setStroke(new BasicStroke(1.5f));
            g2.setColor(new Color(255, 226, 170, 26));
            g2.draw(new RoundRectangle2D.Float(fx + 2, fy + 2, fw - 4, fh - 4, rail * 1.5f, rail * 1.5f));

            // 四周压暗
            g2.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(w / 2f, h / 2f),
                    Math.max(w, h) * 0.78f, new float[]{0.5f, 1f},
                    new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 90)}));
            g2.fillRect(0, 0, w, h);
        } finally {
            g2.dispose();
        }
    }

    private void paintSuitWatermark(Graphics2D g2, float cx, float cy, float size) {
        String[] suits = {"♠", "♥", "♣", "♦"};
        g2.setFont(new Font(Font.SERIF, Font.PLAIN, Math.max(18, (int) (size * 0.66f))));
        FontMetrics fm = g2.getFontMetrics();
        for (int i = 0; i < suits.length; i++) {
            double ang = -Math.PI / 2 + i * Math.PI / 2;
            int x = (int) (cx + Math.cos(ang) * size) - fm.stringWidth(suits[i]) / 2;
            int y = (int) (cy + Math.sin(ang) * size) + fm.getAscent() / 2;
            g2.setColor(new Color(255, 255, 255, i % 2 == 0 ? 12 : 9));
            g2.drawString(suits[i], x, y);
        }
        // 一圈极淡的线，像牌桌中央的压印
        g2.setColor(new Color(255, 236, 190, 14));
        g2.setStroke(new BasicStroke(1.2f));
        float r = size * 1.42f;
        g2.draw(new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    // ---------------------------------------------------------------- 局内状态

    /** 当前玩法本局是否已结束。 */
    public boolean isFinished() {
        return switch (variant) {
            case BLACKJACK -> duel != null ? duel.isFinished()
                    : blackjack != null && blackjack.isFinished();
            case ZHAJINHUA -> zjh != null && zjh.phase() == ZhaJinHuaGame.Phase.FINISHED;
            case DOUDIZHU -> ddz != null && ddz.phase() == DouDizhuGame.Phase.FINISHED;
            case TEXAS_HOLDEM -> holdem != null && holdem.street() == TexasHoldemGame.Street.SHOWDOWN;
        };
    }

    /**
     * 玩家是否已输光筹码（低于继续下注的最低门槛）且本局已结束。
     * 只有此时主窗口才自动返回选择页；普通一局结束不弹回，玩家可继续开新局。
     */
    public boolean isBroke() {
        if (!isFinished()) return false;
        return switch (variant) {
            case BLACKJACK -> duel != null
                    ? duel.seat(mySeat).chips() < BlackjackDuelGame.MIN_BET
                    : blackjack != null && blackjack.bankroll() < BlackjackGame.MIN_BET;
            case ZHAJINHUA -> zjh != null && zjh.seat(0).chips() < ZhaJinHuaGame.ANTE;
            case DOUDIZHU -> ddz != null && ddz.seat(0).chips() <= 0;
            case TEXAS_HOLDEM -> holdem != null && holdem.seat(0).chips() < TexasHoldemGame.SMALL_BLIND;
        };
    }

    /** 开始新一局。 */
    public void newRound() {
        if (authority != null) {
            // 联机：新一局由房主裁决，双方一起重开
            authority.perform("newround");
            refresh();
            return;
        }
        if (duel != null) {
            // 联机：新一局由房主裁决，双方一起重开
            authority.perform("newround");
            refresh();
            return;
        }
        switch (variant) {
            case BLACKJACK -> blackjack = new BlackjackGame();
            case ZHAJINHUA -> zjh = new ZhaJinHuaGame();
            case DOUDIZHU -> ddz = new DouDizhuGame();
            case TEXAS_HOLDEM -> holdem = new TexasHoldemGame(3);
        }
        logArea.setText("");
        log(t("poker.newRoundLog", variant.label()));
        refresh();
        shuffleSound();
    }

    /** 进入玩法时的开场音：先洗牌，再发牌。 */
    public void playIntro() {
        shuffleSound();
    }

    /** 洗牌音：随后 0.4 秒补一声发牌，听感上像先搓牌再摊开。 */
    private void shuffleSound() {
        if (!isShowing()) {
            return;
        }
        SoundController.get().play(SoundEffect.SHUFFLE);
        Timer deal = new Timer(400, e -> {
            ((Timer) e.getSource()).stop();
            SoundController.get().play(SoundEffect.DEAL);
        });
        deal.setRepeats(false);
        deal.start();
    }

    /** 发牌音：面板真正显示时才响，避免构造阶段就出声。 */
    private void dealSound() {
        if (isShowing()) {
            SoundController.get().play(SoundEffect.DEAL);
        }
    }

    private void log(String msg) {
        logArea.append(msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    /** 刷新所有显示。 */
    public void refresh() {
        seatsStack.removeAll();
        centerStack.removeAll();
        handFan.removeAll();
        actionArea.removeAll();
        switch (variant) {
            case BLACKJACK -> {
                if (duel != null) {
                    refreshBlackjackDuel();
                } else {
                    refreshBlackjack();
                }
            }
            case ZHAJINHUA -> refreshZhaJinHua();
            case DOUDIZHU -> refreshDouDizhu();
            case TEXAS_HOLDEM -> refreshTexasHoldem();
        }
        seatsStack.revalidate();
        centerStack.revalidate();
        handFan.revalidate();
        actionArea.revalidate();
        autoAi.refresh(isAiTurn());
        repaint();
        onChange.run();
    }

    // ---------------------------------------------------------------- 21点

    /**
     * 双人 21 点的界面：两边各一栏，摊牌前对方的牌显示为背面。
     * <p>行动按钮只在轮到自己时可用；所有动作都上行给房主裁决。</p>
     */
    private void refreshBlackjackDuel() {
        BlackjackDuelGame g = duel;
        BlackjackDuelGame.Seat me = g.seat(mySeat);
        BlackjackDuelGame.Seat other = g.seat(1 - mySeat);

        statusLabel.setText(g.describe() + " | " + g.lastAction());

        // 自己这栏：牌全亮
        seatsStack.add(seatRow(t("poker.duelYou", me.chips(), me.bet()),
                me.cards(), false, SEAT_CARD_W, SEAT_CARD_H));
        // 对方那栏：摊牌前显示背面
        boolean revealed = other.revealed();
        seatsStack.add(seatRow(t("poker.duelOpponent", other.chips(), other.bet()),
                other.cards(), !revealed, SEAT_CARD_W, SEAT_CARD_H));

        handLabel.setText(t("poker.hand"));
        handFan.setCards(me.cards(), false, null);

        if (g.phase() == BlackjackDuelGame.Phase.BETTING) {
            if (me.chips() < BlackjackDuelGame.MIN_BET) {
                actionArea.add(hint(t("poker.lowChips", me.chips())));
            } else if (!g.hasBet(mySeat)) {
                JSpinner betSpinner = new JSpinner(new SpinnerNumberModel(
                        BlackjackDuelGame.MIN_BET, BlackjackDuelGame.MIN_BET,
                        Math.min(BlackjackDuelGame.MAX_BET, me.chips()),
                        BlackjackDuelGame.MIN_BET));
                betSpinner.setPreferredSize(new Dimension(72, 30));
                actionArea.add(hint(t("poker.betLabel")));
                actionArea.add(betSpinner);
                actionArea.add(button(t("poker.betAmount", BlackjackDuelGame.MIN_BET),
                        () -> { log(g.placeBet(mySeat, BlackjackDuelGame.MIN_BET));
                            dealSound(); refresh(); }));
                actionArea.add(button(t("poker.betAmount", Math.min(50, me.chips())),
                        () -> { log(g.placeBet(mySeat, Math.min(50, me.chips())));
                            dealSound(); refresh(); }));
                actionArea.add(button(t("poker.betAmount", Math.min(100, me.chips())),
                        () -> { log(g.placeBet(mySeat, Math.min(100, me.chips())));
                            dealSound(); refresh(); }));
                actionArea.add(button(t("poker.betCustom"), () ->
                        { log(g.placeBet(mySeat, (Integer) betSpinner.getValue()));
                            dealSound(); refresh(); }));
            } else {
                actionArea.add(hint(t("poker.duelWaitingOpponent")));
            }
        } else if (g.isPlayerTurn(mySeat)) {
            actionArea.add(button(t("poker.hit"), () -> { log(g.hit(mySeat)); dealSound(); refresh(); }));
            actionArea.add(button(t("poker.stand"), () -> { log(g.stand(mySeat)); refresh(); }));
            JButton dbl = button(t("poker.double"), () -> { log(g.doubleDown(mySeat)); dealSound(); refresh(); });
            dbl.setEnabled(me.cards().size() == 2 && me.chips() >= me.bet());
            actionArea.add(dbl);
        } else if (g.isFinished()) {
            actionArea.add(button(t("poker.newRound"), () -> {
                if (remoteAct("newround")) return;
                log(g.startRound()); shuffleSound(); refresh();
            }));
        } else {
            actionArea.add(hint(t("poker.duelWaitingOpponent")));
        }
    }

    private void refreshBlackjack() {
        BlackjackGame g = blackjack;
        statusLabel.setText(g.describe() + " | " + g.resultText()
                + (g.lastNetChange() == 0 ? "" : t("poker.net",
                (g.lastNetChange() > 0 ? "+" : "") + g.lastNetChange())));
        seatsStack.add(seatRow(t("poker.dealer"), g.dealerVisible(),
                !g.isFinished() && g.phase() != BlackjackGame.Phase.DEALER_TURN, SEAT_CARD_W, SEAT_CARD_H));
        for (int i = 0; i < g.hands().size(); i++) {
            BlackjackGame.Hand h = g.hands().get(i);
            boolean active = i == g.activeHandIndex() && g.isPlayerTurn();
            String label = t("poker.handRow", i + 1, h.bet(),
                    h.doubled() ? t("poker.doubled") : "",
                    h.surrendered() ? t("poker.surrendered") : "",
                    active ? t("poker.activeHand") : "");
            centerStack.add(seatRow(label, h.cards(), false, SEAT_CARD_W, SEAT_CARD_H, true));
            centerStack.add(Box.createVerticalStrut(4));
        }
        BlackjackGame.Hand active = g.activeHand();
        handLabel.setText(t("poker.hand"));
        handFan.setCards(active == null ? List.of() : active.cards(), false, null);

        if (g.phase() == BlackjackGame.Phase.BETTING) {
            if (g.bankroll() < BlackjackGame.MIN_BET) {
                actionArea.add(hint(t("poker.lowChips", g.bankroll())));
                if (authority == null) {
                    actionArea.add(button(t("poker.resetChips"), () -> { g.resetAll(); log(t("poker.chipsResetTo", g.bankroll())); refresh(); }));
                }
            } else {
                JSpinner betSpinner = new JSpinner(new SpinnerNumberModel(
                        BlackjackGame.MIN_BET, BlackjackGame.MIN_BET,
                        Math.min(BlackjackGame.MAX_BET, g.bankroll()), BlackjackGame.MIN_BET));
                betSpinner.setPreferredSize(new Dimension(72, 30));
                actionArea.add(hint(t("poker.betLabel")));
                actionArea.add(betSpinner);
                actionArea.add(button(t("poker.betAmount", BlackjackGame.MIN_BET),
                        () -> { log(g.placeBet(Math.min(BlackjackGame.MIN_BET, g.bankroll()))); dealSound(); refresh(); }));
                actionArea.add(button(t("poker.betAmount", Math.min(50, g.bankroll())),
                        () -> { log(g.placeBet(Math.min(50, g.bankroll()))); dealSound(); refresh(); }));
                actionArea.add(button(t("poker.betAmount", Math.min(100, g.bankroll())),
                        () -> { log(g.placeBet(Math.min(100, g.bankroll()))); dealSound(); refresh(); }));
                actionArea.add(button(t("poker.betCustom"), () ->
                        { log(g.placeBet((Integer) betSpinner.getValue())); dealSound(); refresh(); }));
                if (authority == null) {
                    actionArea.add(button(t("poker.resetChips"), () -> { g.resetAll(); log(t("poker.chipsResetTo", g.bankroll())); refresh(); }));
                }
            }
        } else if (g.insuranceOffered()) {
            actionArea.add(hint(t("poker.insuranceAsk", g.currentBet() / 2)));
            actionArea.add(button(t("poker.insuranceYes"), () -> { log(g.takeInsurance()); refresh(); }));
            actionArea.add(button(t("poker.insuranceNo"), () -> { log(g.declineInsurance()); refresh(); }));
        } else if (g.isPlayerTurn()) {
            actionArea.add(button(t("poker.hit"), () -> { log(g.hit()); dealSound(); refresh(); }));
            actionArea.add(button(t("poker.stand"), () -> { log(g.stand()); refresh(); }));
            JButton dbl = button(t("poker.double"), () -> { log(g.doubleDown()); dealSound(); refresh(); });
            dbl.setEnabled(g.canDouble());
            actionArea.add(dbl);
            JButton spl = button(t("poker.split"), () -> { log(g.split()); dealSound(); refresh(); });
            spl.setEnabled(g.canSplit());
            actionArea.add(spl);
            JButton sur = button(t("poker.surrender"), () -> { log(g.surrender()); refresh(); });
            sur.setEnabled(g.canSurrender());
            actionArea.add(sur);
        } else {
            actionArea.add(button(t("poker.newRound"), () -> {
                if (remoteAct("newround")) return;
                log(g.newRound()); shuffleSound(); refresh();
            }));
            if (authority == null) {
                    actionArea.add(button(t("poker.resetChips"), () -> { g.resetAll(); log(t("poker.chipsReset")); refresh(); }));
                }
        }
    }

    // ---------------------------------------------------------------- 炸金花

    private void refreshZhaJinHua() {
        ZhaJinHuaGame g = zjh;
        statusLabel.setText(t("poker.zjhStatus", g.pot(), g.currentBet(),
                g.seat(mySeat).looked() ? t("poker.lookedBet") : t("poker.blindBet"),
                g.betFor(mySeat), g.lastAction()));
        for (int i = 0; i < g.seats().size(); i++) {
            ZhaJinHuaGame.Seat s = g.seat(i);
            boolean hidden = i != mySeat && g.phase() != ZhaJinHuaGame.Phase.FINISHED;
            String title = s.name() + (s.folded() ? t("poker.foldedMark") : "")
                    + (s.looked() ? (hidden ? t("poker.markedVisible")
                    : t("poker.seenHand", ThreeCardEvaluator.evaluate(s.cards()).describe()))
                    : t("poker.markedBlind"))
                    + t("poker.chipsSuffix", s.chips());
            seatsStack.add(i == mySeat ? chipRow(title)
                    : seatRow(title, s.cards(), hidden, SEAT_CARD_W, SEAT_CARD_H));
        }
        handLabel.setText(t("poker.yourHand"));
        handFan.setCards(g.seat(mySeat).cards(), false, null);
        if (g.phase() == ZhaJinHuaGame.Phase.BETTING && g.isPlayerTurn(mySeat)) {
            if (!g.seat(mySeat).looked()) {
                actionArea.add(button(t("poker.look"), () -> {
                    if (remoteAct("look")) return;
                    log(g.look(mySeat)); refresh();
                }));
            }
            actionArea.add(button(t("poker.call", g.betFor(mySeat)), () -> {
                if (remoteAct("call")) return;
                log(g.call(mySeat)); afterAi();
            }));
            int nextBet = Math.min(ZhaJinHuaGame.MAX_BET, g.currentBet() + 10);
            if (nextBet > g.currentBet()) {
                actionArea.add(button(t("poker.raiseTo", nextBet), () -> {
                    if (remoteAct("raise|" + nextBet)) return;
                    log(g.raise(mySeat, nextBet)); afterAi();
                }));
            }
            for (int t = 0; t < 3; t++) {
                if (t != mySeat && !g.seat(t).folded()) {
                    final int target = t;
                    actionArea.add(button(t("poker.compareAI", t), () -> {
                        if (remoteAct("compare|" + target)) return;
                        log(g.compare(mySeat, target)); afterAi();
                    }));
                }
            }
            actionArea.add(button(t("poker.fold"), () -> {
                if (remoteAct("fold")) return;
                log(g.fold(mySeat)); afterAi();
            }));
            actionArea.add(button(t("poker.show"), () -> {
                if (remoteAct("show")) return;
                log(g.showdown()); refresh();
            }));
        } else if (g.phase() == ZhaJinHuaGame.Phase.FINISHED) {
            actionArea.add(button(t("poker.newRound"), () -> {
                if (remoteAct("newround")) return;
                g.newRound(); shuffleSound(); refresh();
            }));
            if (authority == null) {
                    actionArea.add(button(t("poker.resetChips"), () -> { g.resetAll(); log(t("poker.chipsReset")); refresh(); }));
                }
        } else if (authority == null) {
            actionArea.add(autoAiButton);
        }
    }

    // ---------------------------------------------------------------- 斗地主

    private void refreshDouDizhu() {
        DouDizhuGame g = ddz;
        statusLabel.setText(t("poker.ddzStatus", g.baseScore(), g.multiplier(),
                g.seat(mySeat).chips(), g.lastAction()));
        centerStack.add(seatRow(t("poker.bottomCards"), g.bottomCards(),
                g.phase() == DouDizhuGame.Phase.BIDDING, SEAT_CARD_W, SEAT_CARD_H, true));
        for (int i = 0; i < g.seats().size(); i++) {
            DouDizhuGame.Seat s = g.seat(i);
            String title = s.name() + (s.landlord() ? t("poker.landlord") : t("poker.farmer"))
                    + t("poker.leftCards", s.hand().size()) + (s.hand().isEmpty() ? t("poker.handEmpty") : "")
                    + t("poker.chipsSuffix", s.chips());
            // 自己的 17-20 张手牌只在下方手牌区展示，牌桌只显示各家张数
            seatsStack.add(chipRow(title + (i == mySeat ? t("poker.handBelow") : "")));
        }
        if (g.lastCombo() != null) {
            centerStack.add(Box.createVerticalStrut(6));
            centerStack.add(centerLabel(t("poker.lastCombo", g.lastCombo())));
        }
        handLabel.setText(t("poker.hand"));
        handFan.setCards(g.seat(mySeat).hand(), false, this::refresh);
        if (g.phase() == DouDizhuGame.Phase.BIDDING) {
            if (g.bidTurn() == mySeat) {
                for (int s = 0; s <= 3; s++) {
                    final int score = s;
                    int min = g.highestBid() + 1;
                    JButton b = button(s == 0 ? t("poker.passBid") : t("poker.bid", s),
                            () -> {
                                if (remoteAct("bid|" + score)) return;
                                log(g.bid(mySeat, score)); afterDdzBid();
                            });
                    b.setEnabled(s == 0 || score >= min);
                    actionArea.add(b);
                }
            } else if (authority == null) {
                actionArea.add(button(t("poker.aiBid"), this::afterDdzBid));
            }
        } else if (g.phase() == DouDizhuGame.Phase.PLAYING && g.isPlayerTurn(mySeat)) {
            actionArea.add(button(t("poker.playCards"), this::playSelectedDdz));
            actionArea.add(button(t("poker.pass"), () -> {
                if (remoteAct("pass")) return;
                log(g.pass(mySeat)); afterDdzAi();
            }));
        } else if (g.phase() == DouDizhuGame.Phase.FINISHED) {
            actionArea.add(button(t("poker.newRound"), () -> {
                if (remoteAct("newround")) return;
                g.newRound(); shuffleSound(); refresh();
            }));
            if (authority == null) {
                    actionArea.add(button(t("poker.resetChips"), () -> { g.resetAll(); log(t("poker.chipsReset")); refresh(); }));
                }
        }
    }

    /** 斗地主叫分：AI 依次叫分直到轮到玩家或定地主。 */
    private void afterDdzBid() {
        if (authority != null) {
            refresh();
            return;
        }
        int guard = 0;
        while (ddz.phase() == DouDizhuGame.Phase.BIDDING && ddz.bidTurn() != 0 && guard++ < 6) {
            int t = ddz.bidTurn();
            log(ddz.bid(t, ddz.aiBid(t)));
        }
        refresh();
    }

    private void playSelectedDdz() {
        List<JComponent> selected = selectedCards();
        if (selected.isEmpty()) {
            log(t("poker.pickCards"));
            return;
        }
        // 选中组件对应的手牌索引（按显示顺序）
        java.util.List<Integer> indices = new java.util.ArrayList<>();
        java.awt.Component[] comps = handFan.getComponents();
        for (JComponent c : selected) {
            for (int i = 0; i < comps.length; i++) {
                if (comps[i] == c) { indices.add(i); break; }
            }
        }
        if (authority != null) {
            StringBuilder sb = new StringBuilder();
            for (Integer i : indices) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(i);
            }
            remoteAct("play|" + sb);
            return;
        }
        String r = ddz.play(mySeat, indices);
        log(r);
        refresh();
    }

    // ---------------------------------------------------------------- 德州扑克

    private void refreshTexasHoldem() {
        TexasHoldemGame g = holdem;
        boolean need = g.currentBet() > g.committed(mySeat);
        statusLabel.setText(t("poker.holdemStatus", g.pot(), g.street().label(), g.currentBet(),
                g.committed(mySeat), g.seat(mySeat).chips(), g.lastAction()));
        centerStack.add(seatRow(t("poker.community"), g.community(), false, SEAT_CARD_W, SEAT_CARD_H, true));
        for (int i = 0; i < g.seats().size(); i++) {
            TexasHoldemGame.Seat s = g.seat(i);
            String title = s.name() + (s.folded() ? t("poker.foldedMark") : "")
                    + (s.allIn() ? t("poker.allInMark") : "")
                    + t("poker.chipsSuffix", s.chips()) + t("poker.invested", g.committed(i))
                    + (i == g.dealer() ? " [Dealer]" : "");
            boolean hidden = i != mySeat && g.street() != TexasHoldemGame.Street.SHOWDOWN;
            seatsStack.add(i == mySeat ? chipRow(title)
                    : seatRow(title, s.hole(), hidden, SEAT_CARD_W, SEAT_CARD_H));
        }
        handLabel.setText(t("poker.yourHand"));
        handFan.setCards(g.seat(mySeat).hole(), false, null);
        if (g.street() == TexasHoldemGame.Street.SHOWDOWN) {
            actionArea.add(button(t("poker.newRound"), () -> {
                if (remoteAct("newround")) return;
                g.newRound(); shuffleSound(); refresh();
            }));
            if (authority == null) {
                    actionArea.add(button(t("poker.resetChips"), () -> { g.resetAll(); log(t("poker.chipsReset")); refresh(); }));
                }
        } else if (g.isPlayerTurn(mySeat)) {
            actionArea.add(button(t("poker.fold"), () -> {
                if (remoteAct("act|FOLD|0")) return;
                log(g.act(mySeat, TexasHoldemGame.Action.FOLD, 0)); refresh();
            }));
            actionArea.add(button(need ? t("poker.call", g.currentBet() - g.committed(mySeat)) : t("poker.check"),
                    () -> {
                        if (remoteAct("act|" + (need ? "CALL" : "CHECK") + "|0")) return;
                        log(g.act(mySeat, need ? TexasHoldemGame.Action.CALL : TexasHoldemGame.Action.CHECK, 0));
                        refresh();
                    }));
            actionArea.add(button(t("poker.raiseTo", g.currentBet() + 20),
                    () -> {
                        if (remoteAct("act|RAISE|" + (g.currentBet() + 20))) return;
                        log(g.act(mySeat, TexasHoldemGame.Action.RAISE, g.currentBet() + 20)); refresh();
                    }));
            actionArea.add(button(t("poker.allIn"), () -> {
                if (remoteAct("act|ALL_IN|0")) return;
                log(g.act(mySeat, TexasHoldemGame.Action.ALL_IN, 0)); refresh();
            }));
            if (g.bettingComplete()) {
                actionArea.add(button(t("poker.nextStreet"), () -> { log(g.nextStreet()); dealSound(); refresh(); }));
            }
        } else if (authority == null) {
            actionArea.add(autoAiButton);
            if (g.bettingComplete()) {
                actionArea.add(button(t("poker.nextStreet"), () -> { log(g.nextStreet()); dealSound(); refresh(); }));
            }
        }
    }

    // ---------------------------------------------------------------- 辅助

    /** 当前是否轮到 AI（只有炸金花/德州支持自动行动按钮）。 */
    private boolean isAiTurn() {
        if (authority != null) return false;
        return switch (variant) {
            case ZHAJINHUA -> zjh != null && zjh.phase() == ZhaJinHuaGame.Phase.BETTING
                    && !zjh.isPlayerTurn();
            case TEXAS_HOLDEM -> holdem != null && !holdem.isPlayerTurn()
                    && !holdem.bettingComplete()
                    && holdem.street() != TexasHoldemGame.Street.SHOWDOWN;
            default -> false;
        };
    }

    /** 持续模式的一次触发：一次跑完 AI 回合，回到玩家后就停等下一次。 */
    private void runScheduledAi() {
        if (!isAiTurn()) return;
        if (variant == PokerVariant.ZHAJINHUA) {
            afterAi();
        } else {
            afterHoldemAi();
        }
    }

    /** 离开本玩法时停掉自动走子计时。 */
    public void stopAutoAi() { autoAi.setOn(false); }

    /** AI 依次行动直到回到玩家或牌局结束。 */
    private void afterAi() {
        if (authority != null) {
            refresh();   // 联机：AI 由房主统一驱动
            return;
        }
        int guard = 0;
        while (zjh.phase() == ZhaJinHuaGame.Phase.BETTING && !zjh.isPlayerTurn() && guard++ < 20) {
            int t = zjh.turn();
            if (t == 0) break;
            String r = zjh.aiAct(t);
            if (!r.isEmpty()) log(r);
        }
        refresh();
    }

    private void afterDdzAi() {
        if (authority != null) {
            refresh();
            return;
        }
        int guard = 0;
        while (ddz.phase() == DouDizhuGame.Phase.PLAYING && ddz.turn() != 0 && guard++ < 20) {
            log(ddz.aiAct(ddz.turn()));
        }
        refresh();
    }

    private void afterHoldemAi() {
        if (authority != null) {
            refresh();
            return;
        }
        int guard = 0;
        while (!holdem.isPlayerTurn() && !holdem.bettingComplete()
                && holdem.street() != TexasHoldemGame.Street.SHOWDOWN && guard++ < 12) {
            log(holdem.aiAct(holdem.turn()));
        }
        refresh();
    }

    private List<JComponent> selectedCards() {
        List<JComponent> out = new java.util.ArrayList<>();
        for (java.awt.Component c : handFan.getComponents()) {
            if (c instanceof JComponent jc && Color.YELLOW.equals(jc.getBackground())) out.add(jc);
        }
        return out;
    }

    /** 一行：座位名牌 + 牌（或只有名牌）；centered=true 时整行居中。 */
    private JPanel seatRow(String title, List<Card> cards, boolean hidden, int cardW, int cardH) {
        return seatRow(title, cards, hidden, cardW, cardH, false);
    }

    private JPanel seatRow(String title, List<Card> cards, boolean hidden, int cardW, int cardH, boolean centered) {
        JPanel row = new JPanel(new FlowLayout(centered ? FlowLayout.CENTER : FlowLayout.LEFT, 8, 2));
        row.setOpaque(false);
        row.setAlignmentX(centered ? CENTER_ALIGNMENT : LEFT_ALIGNMENT);
        row.add(chip(title));
        if (cards.isEmpty()) {
            JLabel dash = new JLabel("—");
            dash.setForeground(new Color(255, 255, 255, 70));
            row.add(dash);
        } else {
            CardFan fan = new CardFan(cardW, cardH, false);
            fan.setCards(cards, hidden, null);
            row.add(fan);
        }
        return row;
    }

    /** 只有名牌的一行（斗地主显示各家张数）。 */
    private JPanel chipRow(String title) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.add(chip(title));
        return row;
    }

    /** 座位名牌：半透明深底 + 金线。 */
    private JLabel chip(String text) {
        return new JLabel(text) {
            {
                setFont(Skin.font(Font.PLAIN, 12));
                setForeground(CREAM);
                setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
                setOpaque(false);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                Skin.quality(g2);
                g2.setColor(new Color(10, 30, 21, 150));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 9, 9));
                g2.setColor(new Color(198, 156, 88, 80));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, 9, 9));
                g2.dispose();
                super.paintComponent(g);
            }
        };
    }

    private JLabel centerLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Skin.font(Font.PLAIN, 13));
        label.setForeground(new Color(255, 224, 150));
        label.setAlignmentX(CENTER_ALIGNMENT);
        return label;
    }

    private JLabel hint(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Skin.font(Font.PLAIN, 13));
        label.setForeground(CREAM);
        return label;
    }

    private JButton button(String text, Runnable action) {
        JButton b = new PokerButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    // ---------------------------------------------------------------- 自绘组件

    /** 深色扁平按钮：与大厅匾额同一套木金配色，但更紧凑。 */
    private static final class PokerButton extends JButton {
        private boolean hover;

        PokerButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setForeground(CREAM);
            setFont(Skin.font(Font.PLAIN, 13));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(6, 14, 6, 14));
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    if (isEnabled()) {
                        hover = true;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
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
                // 键盘焦点：虚线内框（纯鼠标操作时看不到，不影响观感）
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
            return new Dimension(fm.stringWidth(getText()) + 32, 32);
        }
    }

    /** 一排牌：牌数多时自动重叠，选中牌会抬起。 */
    private static final class CardFan extends JPanel {
        private final int cardW;
        private final int cardH;
        private final boolean interactive;
        /** 按下时命中的那张牌，释放时用它触发回调。 */
        private CardView pressed;

        CardFan(int cardW, int cardH, boolean interactive) {
            this.cardW = cardW;
            this.cardH = cardH;
            this.interactive = interactive;
            setLayout(null);
            setOpaque(false);
            if (interactive) {
                // 统一命中：牌横向重叠时，点击按「可见带」归到对应的那张牌，
                // 而不是落到组件最上层的那个（那样只有最后一张好点）。
                addMouseListener(new java.awt.event.MouseAdapter() {
                    @Override
                    public void mousePressed(java.awt.event.MouseEvent e) {
                        if (e.getX() < 0 || e.getX() >= getWidth()) {
                            return;
                        }
                        CardView view = pickVisible(e.getX());
                        if (view == null) {
                            return;
                        }
                        pressed = view;
                        Color bg = view.getBackground();
                        view.setBackground(Color.YELLOW.equals(bg) ? Color.WHITE : Color.YELLOW);
                        view.repaint();
                    }

                    @Override
                    public void mouseReleased(java.awt.event.MouseEvent e) {
                        CardView view = pressed;
                        pressed = null;
                        if (view != null && view.onSelect != null) {
                            view.onSelect.run();
                        }
                    }
                });
            }
        }

        void setCards(List<Card> cards, boolean hidden, Runnable onSelect) {
            removeAll();
            for (Card c : cards) {
                CardView view = new CardView(c, hidden, cardW, cardH);
                if (interactive && onSelect != null) {
                    view.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    // 选中与释放交给 CardFan 统一处理：牌重叠时由它决定命中哪张。
                    view.onSelect = onSelect;
                }
                add(view);
            }
            revalidate();
            repaint();
        }

        /**
         * 把一次点击落到「可见的那张牌」上。
         * <p>牌横向重叠时每张只露出窄窄一条，按组件默认命中，
         * 只有最后一张能轻松点到，前面几张都很难选中。</p>
         * <p>这里按各牌的可见带（到下一张牌起点为止）分配：
         * 每条可见带归自己，边界不重叠。</p>
         */
        private CardView pickVisible(int px) {
            int n = getComponentCount();
            if (n == 0) {
                return null;
            }
            int step = visibleStep();
            int x0 = visibleStart();
            for (int i = 0; i < n; i++) {
                Component c = getComponent(i);
                if (!(c instanceof CardView view)) {
                    continue;
                }
                int left = x0 + i * step;
                // 本张牌的可见带：从自己起点到下一张的起点（最后一张到牌尾）
                int right = (i + 1 < n) ? x0 + (i + 1) * step : left + cardW;
                if (px >= left && px < right) {
                    return view;
                }
            }
            return null;
        }

        /** 相邻牌的间距（与 doLayout 一致）。 */
        private int visibleStep() {
            int n = getComponentCount();
            if (n <= 1) {
                return cardW + 4;
            }
            return interactive && getWidth() > 0
                    ? Math.max(22, Math.min(cardW - 10, (getWidth() - cardW - 4) / (n - 1)))
                    : cardW + 4;
        }

        /** 第一张牌的左边距（与 doLayout 一致）。 */
        private int visibleStart() {
            int n = getComponentCount();
            if (n == 0) {
                return 0;
            }
            int total = cardW + visibleStep() * (n - 1);
            return Math.max(0, (getWidth() - total) / 2);
        }

        @Override
        public Dimension getPreferredSize() {
            int n = getComponentCount();
            if (n == 0) return new Dimension(cardW, cardH + CARD_LIFT);
            // 手牌用最小重叠宽度申请空间（真正排布时按实际宽度再算），其余牌列不重叠
            int step = interactive ? 24 : cardW + 4;
            return new Dimension(cardW + step * (n - 1) + 6, cardH + CARD_LIFT);
        }

        @Override
        public void doLayout() {
            int n = getComponentCount();
            if (n == 0) return;
            int step = interactive && getWidth() > 0
                    ? Math.max(22, Math.min(cardW - 10, (getWidth() - cardW - 4) / Math.max(1, n - 1)))
                    : cardW + 4;
            int total = cardW + step * (n - 1);
            int x0 = Math.max(0, (getWidth() - total) / 2);   // 牌少时居中对齐
            for (int i = 0; i < n; i++) {
                Component c = getComponent(i);
                c.setBounds(x0 + i * step, 0, cardW, cardH + CARD_LIFT);
            }
        }
    }

    /** 一张牌：角标 + 中央点数排列 / 花牌 / 王牌；牌背为深蓝菱格。 */
    private static final class CardView extends JComponent {
        private final Card card;
        private final boolean hidden;
        private final int cw;
        private final int ch;
        /** 选中这张牌后的回调（由 CardFan 统一触发）。 */
        Runnable onSelect;

        CardView(Card card, boolean hidden, int cw, int ch) {
            this.card = card;
            this.hidden = hidden;
            this.cw = cw;
            this.ch = ch;
            setOpaque(false);
            setBackground(Color.WHITE);
            String name = hidden ? t("poker.cardBack") : card.display();
            setToolTipText(name);
            getAccessibleContext().setAccessibleName(name);
        }

        /** JComponent 默认不给可访问上下文，这里补一个，读屏软件才能读到牌面。 */
        @Override
        public javax.accessibility.AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new javax.swing.JComponent.AccessibleJComponent() {
                };
            }
            return accessibleContext;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(cw, ch + CARD_LIFT);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                Skin.quality(g2);
                boolean selected = Color.YELLOW.equals(getBackground());
                // 抬起选中牌：牌面往下挪 CARD_LIFT，视觉上像从手牌里抽出来
                CardArt.paint(g2, card, hidden, cw, ch, selected ? 0 : CARD_LIFT, selected);
            } finally {
                g2.dispose();
            }
        }
    }
}
