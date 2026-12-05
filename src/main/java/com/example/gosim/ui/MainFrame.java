package com.example.gosim.ui;

import com.example.gosim.ai.AiEngineManager;
import com.example.gosim.ai.AiMoveRunner;
import com.example.gosim.ai.AiPlayer;
import com.example.gosim.ai.AiTiming;
import com.example.gosim.ai.Difficulty;
import com.example.gosim.ai.KataGoLocator;
import com.example.gosim.audio.MusicController;
import com.example.gosim.audio.MusicStyle;
import com.example.gosim.audio.SoundController;
import com.example.gosim.audio.SoundEffect;
import com.example.gosim.chess.BuiltinChessAi;
import com.example.gosim.chess.ChessAiEngine;
import com.example.gosim.chess.ChessEvaluator;
import com.example.gosim.chess.ChessGame;
import com.example.gosim.chess.ChessMove;
import com.example.gosim.chess.ChessMoveParser;
import com.example.gosim.chess.ChessRecorder;
import com.example.gosim.chess.ChessVariant;
import com.example.gosim.chess.PieceColor;
import com.example.gosim.poker.PokerVariant;
import com.example.gosim.junqi.JunqiVariant;
import com.example.gosim.checkers.CheckersVariant;
import com.example.gosim.flight.FlightGame;
import com.example.gosim.analysis.WinRateAnalyzer;
import com.example.gosim.core.Game;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.model.GameCatalog;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.Move;
import com.example.gosim.model.PlayMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;
import com.example.gosim.net.GameKeys;
import com.example.gosim.net.GamePayload;
import com.example.gosim.tictactoe.TicTacToeGame;
import com.example.gosim.net.MultiplayerSession;
import com.example.gosim.net.RoomException;
import com.example.gosim.record.GameRecorder;
import com.example.gosim.record.RecordEntry;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayer;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.plaf.LayerUI;
import java.awt.AWTEvent;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.Desktop;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;

/** 主窗口：主菜单 + 棋盘 + 五种对弈模式 + AI 引擎/难度 + 胜率分析 + 棋谱记录。 */
public final class MainFrame extends JFrame {

    private static final int AI_DELAY_MS = 650;

    private Game game;
    private GameRecorder recorder;
    private BoardPanel boardPanel;
    private ChessBoardPanel chessBoardPanel;
    private PokerPanel pokerPanel;
    private boolean pokerMode;
    private JunqiPanel junqiPanel;
    private boolean junqiMode;
    private CheckersPanel checkersPanel;
    private boolean checkersMode;
    private FlightPanel flightPanel;
    private boolean flightMode;
    private SolitairePanel solitairePanel;
    private boolean solitaireMode;
    private TicTacToePanel tictactoePanel;
    private boolean tictactoeMode;
    private MahjongPanel mahjongPanel;
    private MahjongSpeedPanel mahjongSpeedPanel;
    private boolean mahjongMode;
    private HelpDialog helpDialog;
    private javax.swing.JPanel boardHost;
    private JScrollPane boardScroll;
    private JButton newGameButton;
    private ChessGame chessGame;
    private ChessRecorder chessRecorder = new ChessRecorder();
    private final BuiltinChessAi builtinAi = new BuiltinChessAi();
    private ChessAiEngine chessAi = builtinAi; // 当前棋类引擎（内置 / Scoria）
    private com.example.gosim.chess.ScoriaChessAi scoriaAi;
    private javax.swing.JPanel chessInputPanel;
    private JTextField redMoveInput;
    private JTextField blackMoveInput;
    private final AiEngineManager engineManager = new AiEngineManager();
    /** 实际用于五子棋/吃子/目数的引擎；测试可换成慢引擎验证超时降档。 */
    private com.example.gosim.ai.AiEngine goEngine = engineManager;
    /** AI 落子执行器：计算在后台线程，超时自动降一档并提示（见 AiMoveRunner）。 */
    private final AiMoveRunner goAi = new AiMoveRunner("go");
    private final AiMoveRunner chessAiWorker = new AiMoveRunner("chess");

    private boolean suppressNewGame;
    private KataGoLocator.Installation katagoInstallation;
    private boolean autoPlayEnabled = true;
    private Difficulty difficulty = Difficulty.NORMAL;
    private final Timer aiTimer;
    private final Timer endReturnTimer;      // 游戏结束后延迟返回主菜单
    private boolean endReturnScheduled;      // 防止重复触发自动返回

    private JComboBox<GameMode> modeCombo;
    private JComboBox<PlayMode> playModeCombo;
    private JPanel playModePanel;
    private JComboBox<Integer> sizeCombo;
    private JComboBox<Difficulty> difficultyCombo;
    private JButton autoPlayButton;
    private JButton undoDeleteButton;
    private JPanel standardToolbar;      // 普通棋盘专用控件（专用游戏模式下隐藏）
    private JMenu modeMenuRef;           // 模式菜单（专用游戏模式下禁用）
    private JMenu gameMenuRef;           // 对局菜单（专用游戏模式下禁用）
    private JLabel infoLabel;
    private JLabel statusLabel;
    private JLabel turnClockLabel;
    private TurnClock turnClock;
    private Timer turnClockTimer;
    private String lastTurnSignature = "";
    private JProgressBar blackBar;
    private JProgressBar whiteBar;
    private JTextArea analysisArea;
    private JTextArea recordArea;

    private CardLayout cardLayout;      // 大厅 / 对局 两个卡片
    private JPanel cardRoot;
    private LobbyPanel lobbyPanel;
    private JPanel gameView;
    private JMenuBar menuBarRef;
    private boolean inLobby = true;

    // ---- 联机 ----
    private com.example.gosim.net.MultiplayerSession room;
    private RoomPanel roomPanel;
    private ChatPanel chatPanel;
    /** 服务端权威对局（扑克/军棋/飞行棋）：房主裁决，客人只发意图。 */
    private com.example.gosim.net.Authority authority;
    private JPanel chatRow;
    private int mySeat;
    private boolean applyingRemote;   // 正在应用对方来的棋，避免回环广播
    private int lastPeerCount = 1;
    /** 本机是观战身份：只能看，不能操作。 */
    private boolean spectating;
    /** 盖住棋盘的只读层：观战时吞掉鼠标/键盘事件，避免误触按钮。 */
    private JLayer<JScrollPane> boardLayer;
    private final LayerUI<JScrollPane> spectatorLayerUi = new LayerUI<>() {
        @Override
        public void installUI(JComponent c) {
            super.installUI(c);
            ((JLayer<?>) c).setLayerEventMask(AWTEvent.MOUSE_EVENT_MASK
                    | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
        }

        @Override
        public void eventDispatched(AWTEvent event, JLayer<? extends JScrollPane> layer) {
            // 麻将有自己的观战模式（要能点换桌/换视角），其余玩法整块只读
            if (spectating && !mahjongMode && event instanceof java.awt.event.InputEvent input) {
                input.consume();
            }
        }
    };
    /** 多桌麻将大厅（房主侧）：每 4 人一桌，观战可换桌换视角。 */
    private com.example.gosim.mahjong.MahjongHall mahjongHall;
    private Timer mahjongHallTimer;

    private JCheckBoxMenuItem musicMenuItem;
    private JCheckBoxMenuItem sfxMenuItem;

    private JMenuItem undoMenuItem;
    private JMenuItem newGameMenuItem;
    private JMenuItem saveMenuItem;
    private JMenuItem undoDeleteMenuItem;
    private JMenuItem passMenuItem;
    private JMenuItem scoreMenuItem;
    private JRadioButtonMenuItem[] ruleMenuItems;
    private JRadioButtonMenuItem[] playMenuItems;

    public MainFrame() {
        super(t("title.main"));
        UiSounds.install();
        // 关窗不直接退出：对局中先回主菜单（和大厅里的「退出」区分开）
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                requestExit();
            }
        });
        game = new Game(15, GameMode.GOMOKU, PlayMode.DOUBLE);
        recorder = new GameRecorder(GameMode.GOMOKU, 15);
        katagoInstallation = engineManager.autoConfigure();
        aiTimer = new Timer(AI_DELAY_MS, e -> performAiMove());
        turnClock = new TurnClock(30);
        turnClockTimer = new Timer(1000, e -> tickTurnClock());
        endReturnTimer = new Timer(1800, e -> {
            ((javax.swing.Timer) e.getSource()).stop();
            endReturnScheduled = false;
            returnToMenu();
        });
        endReturnTimer.setRepeats(false);
        applyDialogText();
        menuBarRef = buildMenuBar();
        gameView = buildGameView();
        lobbyPanel = new LobbyPanel(this::startGame, this::joinGame, this::openSettings, this::openGithub);
        cardLayout = new CardLayout();
        cardRoot = new JPanel(cardLayout);
        cardRoot.add(gameView, "game");
        cardRoot.add(lobbyPanel, "lobby");
        setContentPane(cardRoot);
        bindF1Help();
        pack();
        setLocationRelativeTo(null);
        fitToScreen();
        refresh();
        showLobby();   // 第一屏是主菜单大厅，点「开始游戏」才进入选游戏
    }

    /** 窗口销毁时停掉读秒，避免语言切换重建窗口后旧定时器继续滴答。 */
    @Override
    public void dispose() {
        if (turnClockTimer != null) {
            turnClockTimer.stop();
        }
        if (aiTimer != null) {
            aiTimer.stop();
        }
        goAi.close();
        chessAiWorker.close();
        super.dispose();
    }

    /** 让 JOptionPane 的确定/取消/是/否跟随界面语言（默认取系统语言）。 */
    private static void applyDialogText() {
        UIManager.put("OptionPane.okButtonText", t("common.ok"));
        UIManager.put("OptionPane.cancelButtonText", t("common.cancel"));
        UIManager.put("OptionPane.yesButtonText", t("common.yes"));
        UIManager.put("OptionPane.noButtonText", t("common.no"));
        UIManager.put("OptionPane.closeButtonText", t("common.close"));
    }

    // ---------------------------------------------------------------- 菜单

    private JMenuBar buildMenuBar() {
        JMenuBar menuBar = new JMenuBar();

        JMenu mainMenu = new JMenu(t("menu.main"));
        mainMenu.setMnemonic(KeyEvent.VK_S);
        mainMenu.add(menuItem(t("menu.start"), KeyEvent.VK_G, KeyStroke.getKeyStroke(KeyEvent.VK_G, InputEvent.CTRL_DOWN_MASK), this::startGame));
        mainMenu.add(menuItem(t("menu.join"), KeyEvent.VK_J, null, this::joinGame));
        mainMenu.add(menuItem(t("menu.backToMenu"), KeyEvent.VK_M, KeyStroke.getKeyStroke(KeyEvent.VK_M, InputEvent.CTRL_DOWN_MASK), this::returnToMenu));
        mainMenu.addSeparator();
        mainMenu.add(menuItem(t("menu.settings"), KeyEvent.VK_O, null, this::openSettings));
        musicMenuItem = new JCheckBoxMenuItem(t("menu.music"), MusicController.get().enabled());
        musicMenuItem.addActionListener(e -> toggleMusic());
        mainMenu.add(musicMenuItem);
        sfxMenuItem = new JCheckBoxMenuItem(t("menu.sfx"), SoundController.get().enabled());
        sfxMenuItem.addActionListener(e -> toggleSfx());
        mainMenu.add(sfxMenuItem);
        mainMenu.add(menuItem(t("menu.github"), KeyEvent.VK_H, null, this::openGithub));
        menuBar.add(mainMenu);

        JMenu fileMenu = new JMenu(t("menu.file"));
        fileMenu.setMnemonic(KeyEvent.VK_F);
        newGameMenuItem = menuItem(t("menu.newGame"), KeyEvent.VK_N, KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK), this::newGame);
        fileMenu.add(newGameMenuItem);
        fileMenu.addSeparator();
        saveMenuItem = menuItem(t("menu.save"), KeyEvent.VK_S, KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK), this::saveRecord);
        fileMenu.add(saveMenuItem);
        fileMenu.add(menuItem(t("menu.load"), KeyEvent.VK_O, KeyStroke.getKeyStroke(KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK), this::loadRecord));
        fileMenu.addSeparator();
        fileMenu.add(menuItem(t("menu.exit"), KeyEvent.VK_X, null, this::requestExit));
        menuBar.add(fileMenu);

        JMenu gameMenu = new JMenu(t("menu.game"));
        gameMenuRef = gameMenu;
        gameMenu.setMnemonic(KeyEvent.VK_G);
        undoMenuItem = menuItem(t("menu.undo"), KeyEvent.VK_U, KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), this::undo);
        undoDeleteMenuItem = menuItem(t("menu.undoDelete"), KeyEvent.VK_D, KeyStroke.getKeyStroke(KeyEvent.VK_R, InputEvent.CTRL_DOWN_MASK), this::undoDelete);
        passMenuItem = menuItem(t("menu.pass"), KeyEvent.VK_P, null, this::pass);
        scoreMenuItem = menuItem(t("menu.score"), KeyEvent.VK_C, null, this::finishScoring);
        gameMenu.add(undoMenuItem);
        gameMenu.add(undoDeleteMenuItem);
        gameMenu.addSeparator();
        gameMenu.add(passMenuItem);
        gameMenu.add(scoreMenuItem);
        gameMenu.addSeparator();
        gameMenu.add(menuItem(t("menu.autoPlay"), KeyEvent.VK_A, null, this::toggleAutoPlay));
        menuBar.add(gameMenu);

        JMenu modeMenu = new JMenu(t("menu.mode"));
        modeMenuRef = modeMenu;
        modeMenu.setMnemonic(KeyEvent.VK_M);
        JMenu ruleSub = new JMenu(t("menu.rule"));
        ButtonGroup ruleGroup = new ButtonGroup();
        ruleMenuItems = new JRadioButtonMenuItem[GameMode.values().length];
        for (int i = 0; i < GameMode.values().length; i++) {
            GameMode m = GameMode.values()[i];
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(m.label(), m == game.mode());
            item.addActionListener(e -> {
                if (!suppressNewGame) {
                    modeCombo.setSelectedItem(m);
                }
            });
            ruleGroup.add(item);
            ruleSub.add(item);
            ruleMenuItems[i] = item;
        }
        JMenu playSub = new JMenu(t("menu.playMode"));
        ButtonGroup playGroup = new ButtonGroup();
        playMenuItems = new JRadioButtonMenuItem[PlayMode.values().length];
        for (int i = 0; i < PlayMode.values().length; i++) {
            PlayMode p = PlayMode.values()[i];
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(p.label(), p == game.playMode());
            item.addActionListener(e -> {
                if (!suppressNewGame) {
                    playModeCombo.setSelectedItem(p);
                }
            });
            playGroup.add(item);
            playSub.add(item);
            playMenuItems[i] = item;
        }
        modeMenu.add(ruleSub);
        modeMenu.add(playSub);
        menuBar.add(modeMenu);

        JMenu aiMenu = new JMenu(t("menu.ai"));
        aiMenu.setMnemonic(KeyEvent.VK_A);
        // 棋类引擎选择
        JMenu engineSub = new JMenu(t("menu.engine"));
        ButtonGroup engineGroup = new ButtonGroup();
        JRadioButtonMenuItem builtinItem = new JRadioButtonMenuItem(t("menu.engine.builtin"), true);
        JRadioButtonMenuItem scoriaItem = new JRadioButtonMenuItem(t("menu.engine.scoria"));
        builtinItem.addActionListener(e -> {
            chessAi = builtinAi;
            statusLabel.setText(t("menu.engine.builtinStatus"));
        });
        scoriaItem.addActionListener(e -> {
            if (scoriaAi == null) scoriaAi = new com.example.gosim.chess.ScoriaChessAi();
            if (scoriaAi.available()) {
                chessAi = scoriaAi;
                statusLabel.setText(t("menu.engine.scoriaStatus", scoriaAi.name()));
            } else {
                builtinItem.setSelected(true);
                chessAi = builtinAi;
                statusLabel.setText(t("menu.engine.unavailable"));
            }
        });
        engineGroup.add(builtinItem); engineGroup.add(scoriaItem);
        engineSub.add(builtinItem); engineSub.add(scoriaItem);
        aiMenu.add(engineSub);
        aiMenu.addSeparator();
        for (Difficulty d : Difficulty.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(d.label() + " — " + d.description());
            item.setSelected(d == difficulty);
            item.addActionListener(e -> {
                difficulty = d;
                difficultyCombo.setSelectedItem(d);
                resetAiLevel();
                statusLabel.setText(t("status.difficultySet", d.label(), d.visits()));
                refresh();
            });
            aiMenu.add(item);
        }
        aiMenu.addSeparator();
        aiMenu.add(menuItem(t("menu.ai.configure"), KeyEvent.VK_K, null, this::configureKataGo));
        aiMenu.add(menuItem(t("menu.ai.status"), KeyEvent.VK_E, null, this::showEngineStatus));
        menuBar.add(aiMenu);

        JMenu helpMenu = new JMenu(t("menu.help"));
        helpMenu.setMnemonic(KeyEvent.VK_H);
        helpMenu.add(menuItem(t("menu.help.manual"), KeyEvent.VK_H, null, this::showHelp));
        helpMenu.add(menuItem(t("menu.help.about"), KeyEvent.VK_A, null, this::showAbout));
        menuBar.add(helpMenu);

        return menuBar;
    }

    private JMenuItem menuItem(String text, int mnemonic, KeyStroke accelerator, Runnable action) {
        JMenuItem item = new JMenuItem(text, mnemonic);
        if (accelerator != null) {
            item.setAccelerator(accelerator);
        }
        // 鼠标停在菜单项上就能看到快捷键，不用去背
        Dialogs.tooltipWithShortcut(item, text, accelerator);
        item.addActionListener(e -> action.run());
        return item;
    }

    // ---------------------------------------------------------------- UI

    /** 构建对局界面（工具栏 / 棋盘 / 右栏 / 状态栏），作为卡片之一。 */
    private JPanel buildGameView() {
        JPanel view = new JPanel(new BorderLayout());
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        toolbar.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        modeCombo = new JComboBox<>(GameMode.values());
        modeCombo.setRenderer(labeledRenderer(GameMode::label));
        playModeCombo = new JComboBox<>(PlayMode.values());
        playModeCombo.setRenderer(labeledRenderer(PlayMode::label));
        playModeCombo.setSelectedItem(PlayMode.HUMAN_VS_AI);   // 默认就能和 AI 下，不用先找开关
        sizeCombo = new JComboBox<>(new Integer[]{9, 13, 15, 19});
        sizeCombo.setSelectedItem(15);
        difficultyCombo = new JComboBox<>(Difficulty.values());
        difficultyCombo.setRenderer(labeledRenderer(Difficulty::label));
        difficultyCombo.setSelectedItem(difficulty);

        // 普通棋盘专用控件：切到国际象棋/中国象棋/扑克/军棋时整块隐藏，避免模式选项冲突
        // 对弈方式单独成组：棋类（含象棋）都要能切人机，棋盘尺寸/规则只在普通棋盘显示
        playModePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        playModePanel.add(new JLabel(t("toolbar.play")));
        playModePanel.add(playModeCombo);
        // 「暂停/继续自动走子」跟着对弈方式一起走：象棋里也能控制 AI 是否自动应手
        autoPlayButton = button(t("toolbar.stopAuto"), this::toggleAutoPlay);
        playModePanel.add(autoPlayButton);

        standardToolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        standardToolbar.add(new JLabel(t("toolbar.rule")));
        standardToolbar.add(modeCombo);
        standardToolbar.add(new JLabel(t("toolbar.board")));
        standardToolbar.add(sizeCombo);
        standardToolbar.add(Box.createHorizontalStrut(8));
        standardToolbar.add(undoDeleteButton = button(t("toolbar.undoDelete"), this::undoDelete));
        standardToolbar.add(button(t("toolbar.undo"), this::undo));
        standardToolbar.add(button(t("toolbar.save"), this::saveRecord));
        standardToolbar.add(button(t("toolbar.load"), this::loadRecord));
        toolbar.add(standardToolbar);
        toolbar.add(playModePanel);

        toolbar.add(new JLabel(t("toolbar.difficulty")));
        toolbar.add(difficultyCombo);
        toolbar.add(Box.createHorizontalStrut(8));
        newGameButton = button(t("toolbar.newGame"), this::newGame);
        toolbar.add(newGameButton);
        toolbar.add(button(t("toolbar.menu"), this::returnToMenu));

        view.add(toolbar, BorderLayout.NORTH);

        boardPanel = new BoardPanel(game, this::refresh,
                this::onIllegalMoveHint,
                () -> statusLabel.setText(t("status.nothingThere")));
        chessBoardPanel = new ChessBoardPanel(new ChessGame(ChessVariant.INTERNATIONAL),
                this::refresh, this::onIllegalMoveHint);
        // 联机：不是本方回合时挡住落子；本地成功走子后把这一手发出去
        boardPanel.setMoveGate(this::canLocalMove);
        boardPanel.setLocalMoveHook(this::onLocalBoardMove);
        chessBoardPanel.setMoveGate(this::canLocalMove);
        chessBoardPanel.setLocalMoveHook(this::onLocalChessMove);
        // 居中宿主：棋盘按自身尺寸居中显示，不被拉伸，也不会挤在左上角
        // 普通棋盘自身跟随视口缩放（BoardPanel 实现 Scrollable），专用游戏面板再包居中宿主
        boardHost = boardPanel;
        boardScroll = new JScrollPane(boardPanel);
        boardScroll.setBorder(BorderFactory.createTitledBorder(t("board.title")));
        boardScroll.getVerticalScrollBar().setUnitIncrement(16);
        boardScroll.getHorizontalScrollBar().setUnitIncrement(16);

        JPanel sidePanel = new JPanel();
        sidePanel.setLayout(new BoxLayout(sidePanel, BoxLayout.Y_AXIS));
        sidePanel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 4));
        roomPanel = new RoomPanel(this::copyRoomCode, this::changeRoomPassword, this::leaveRoom);
        roomPanel.setVisible(false);
        // 用整行容器包一层：BoxLayout 里直接放面板会按 alignment 偏移，房间号右侧会被裁掉
        JPanel roomRow = new JPanel(new BorderLayout());
        roomRow.setOpaque(false);
        roomRow.add(roomPanel, BorderLayout.CENTER);
        roomRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 258));
        sidePanel.add(roomRow);
        sidePanel.add(Box.createVerticalStrut(10));

        mahjongSpeedPanel = new MahjongSpeedPanel();
        mahjongSpeedPanel.setVisible(false);
        JPanel speedRow = new JPanel(new BorderLayout());
        speedRow.setOpaque(false);
        speedRow.add(mahjongSpeedPanel, BorderLayout.CENTER);
        speedRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 148));
        sidePanel.add(speedRow);
        sidePanel.add(Box.createVerticalStrut(10));

        // 聊天框：只在联机时出现，和房间牌同一块深色卡片风格
        chatPanel = new ChatPanel(text -> {
            if (room != null) {
                room.sendChat(text);
            }
        });
        chatRow = new JPanel(new BorderLayout());
        chatRow.setOpaque(false);
        chatRow.add(chatPanel, BorderLayout.CENTER);
        chatRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));
        chatRow.setVisible(false);
        sidePanel.add(chatRow);
        sidePanel.add(Box.createVerticalStrut(10));
        sidePanel.add(infoPanel());
        sidePanel.add(Box.createVerticalStrut(10));
        sidePanel.add(analysisPanel());
        sidePanel.add(Box.createVerticalStrut(10));
        sidePanel.add(recordPanel());
        sidePanel.add(Box.createVerticalStrut(10));
        sidePanel.add(buildChessInputPanel());

        // 右栏可滚动：小屏下文字走棋等控件不会掉到窗口外
        JScrollPane sideScroll = new JScrollPane(sidePanel);
        sideScroll.setBorder(BorderFactory.createEmptyBorder());
        sideScroll.getVerticalScrollBar().setUnitIncrement(16);
        sideScroll.setPreferredSize(new Dimension(368, 120));

        boardLayer = new JLayer<>(boardScroll, spectatorLayerUi);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, boardLayer, sideScroll);
        split.setResizeWeight(1.0);
        split.setBorder(BorderFactory.createEmptyBorder());
        view.add(split, BorderLayout.CENTER);

        statusLabel = new JLabel(katagoInstallation.configured()
                ? "KataGo " + katagoInstallation.describe()
                : t("status.noKataGo"));
        statusLabel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        turnClockLabel = new JLabel();
        turnClockLabel.setFont(Skin.font(Font.BOLD, 12));
        turnClockLabel.setForeground(new Color(96, 84, 70));
        turnClockLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 12));
        turnClockLabel.setVisible(false);
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.add(statusLabel, BorderLayout.CENTER);
        statusBar.add(turnClockLabel, BorderLayout.EAST);
        view.add(statusBar, BorderLayout.SOUTH);

        modeCombo.addActionListener(e -> {
            if (!suppressNewGame) {
                newGame();
            }
        });
        playModeCombo.addActionListener(e -> {
            if (!suppressNewGame) {
                onPlayModeChanged();
            }
        });
        sizeCombo.addActionListener(e -> {
            if (!suppressNewGame) {
                newGame();
            }
        });
        difficultyCombo.addActionListener(e -> {
            Difficulty selected = (Difficulty) difficultyCombo.getSelectedItem();
            if (selected != null && selected != difficulty) {
                difficulty = selected;
                resetAiLevel();   // 玩家重新选了难度，忘掉之前因超时降的档
                statusLabel.setText(t("status.difficultySetShort", selected.label()));
            }
        });
        return view;
    }

    // ---------------------------------------------------------------- 大厅 / 对局切换

    /** 切回主菜单大厅：隐藏菜单栏，窗口按背景图比例收敛。 */
    private void showLobby() {
        aiTimer.stop();
        inLobby = true;
        setJMenuBar(null);
        setTitle(t("lobby.title"));
        cardLayout.show(cardRoot, "lobby");
        sizeForLobby();   // 大厅按 16:9 收敛，从对局返回时也恢复成背景图比例
        lobbyPanel.revalidate();
        lobbyPanel.repaint();
        // 键盘用户：进入大厅就把焦点放在第一枚匾额上，Tab 轮转、回车进入
        SwingUtilities.invokeLater(lobbyPanel::focusFirstPlaque);
        stopTurnClock();
        MusicController.get().play(MusicStyle.LOBBY);
    }

    /** 切到对局界面：恢复菜单栏，并把窗口撑到棋盘实际需要的大小。 */
    private void showGameView() {
        if (!inLobby) return;
        inLobby = false;
        setJMenuBar(menuBarRef);
        setTitle(t("title.main"));
        cardLayout.show(cardRoot, "game");
        SwingUtilities.invokeLater(this::fitWindow);
        MusicController.get().play(MusicStyle.GAME);
    }

    /** 大厅窗口尺寸：按 16:9 适配屏幕可用区域。 */
    private void sizeForLobby() {
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int h = Math.min(usable.height - 48, 780);
        int w = (int) Math.round(h * 16.0 / 9.0);
        if (w > usable.width - 48) {
            w = usable.width - 48;
            h = (int) Math.round(w * 9.0 / 16.0);
        }
        setSize(Math.max(880, w), Math.max(520, h));
        setLocationRelativeTo(null);
    }

    private JPanel infoPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(t("panel.info")));
        infoLabel = new JLabel();
        infoLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        infoLabel.setVerticalAlignment(JLabel.TOP);
        panel.add(infoLabel, BorderLayout.CENTER);
        panel.setPreferredSize(new Dimension(340, 130));
        return panel;
    }

    private JPanel analysisPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createTitledBorder(t("panel.analysis")));

        blackBar = new JProgressBar(0, 100);
        whiteBar = new JProgressBar(0, 100);
        blackBar.setStringPainted(true);
        whiteBar.setStringPainted(true);
        blackBar.setForeground(new Color(45, 45, 45));
        whiteBar.setForeground(new Color(90, 130, 190));
        blackBar.setPreferredSize(new Dimension(300, 22));
        whiteBar.setPreferredSize(new Dimension(300, 22));

        JPanel bars = new JPanel();
        bars.setLayout(new BoxLayout(bars, BoxLayout.Y_AXIS));
        bars.add(blackBar);
        bars.add(Box.createVerticalStrut(4));
        bars.add(whiteBar);
        panel.add(bars);

        analysisArea = new JTextArea(5, 30);
        analysisArea.setEditable(false);
        analysisArea.setLineWrap(true);
        analysisArea.setWrapStyleWord(true);
        analysisArea.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        analysisArea.setBackground(new Color(250, 250, 250));
        panel.add(new JScrollPane(analysisArea));
        return panel;
    }

    private JPanel recordPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(t("panel.record")));
        recordArea = new JTextArea(12, 30);
        recordArea.setEditable(false);
        recordArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        recordArea.setBackground(new Color(250, 250, 250));
        panel.add(new JScrollPane(recordArea), BorderLayout.CENTER);
        return panel;
    }

    /** 文字走棋面板：红黑双方各一个输入框，支持"马八进七"等指令。仅棋类对局时显示。 */
    private JPanel buildChessInputPanel() {
        chessInputPanel = new JPanel();
        chessInputPanel.setLayout(new BoxLayout(chessInputPanel, BoxLayout.Y_AXIS));
        chessInputPanel.setBorder(BorderFactory.createTitledBorder(
                "<html>" + t("chessInput.title") + "</html>"));

        redMoveInput = new JTextField(14);
        blackMoveInput = new JTextField(14);
        redMoveInput.setToolTipText(t("chessInput.redTip"));
        blackMoveInput.setToolTipText(t("chessInput.blackTip"));

        JPanel redRow = new JPanel(new BorderLayout(4, 0));
        redRow.add(new JLabel(t("chessInput.red")), BorderLayout.WEST);
        redRow.add(redMoveInput, BorderLayout.CENTER);
        redRow.add(button(t("chessInput.go"), () -> submitTextMove(com.example.gosim.chess.PieceColor.RED)), BorderLayout.EAST);
        JPanel blackRow = new JPanel(new BorderLayout(4, 0));
        blackRow.add(new JLabel(t("chessInput.black")), BorderLayout.WEST);
        blackRow.add(blackMoveInput, BorderLayout.CENTER);
        blackRow.add(button(t("chessInput.go"), () -> submitTextMove(com.example.gosim.chess.PieceColor.BLACK)), BorderLayout.EAST);

        // 回车提交
        redMoveInput.addActionListener(e -> submitTextMove(com.example.gosim.chess.PieceColor.RED));
        blackMoveInput.addActionListener(e -> submitTextMove(com.example.gosim.chess.PieceColor.BLACK));

        chessInputPanel.add(redRow);
        chessInputPanel.add(Box.createVerticalStrut(4));
        chessInputPanel.add(blackRow);
        chessInputPanel.setVisible(false); // 普通棋盘不显示
        return chessInputPanel;
    }

    private JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** 清空胜率条：专用游戏没有黑白胜率，避免残留上一局的黑白进度。 */
    private void clearBars() {
        blackBar.setValue(0);
        whiteBar.setValue(0);
        blackBar.setString("");
        whiteBar.setString("");
    }

    // ---------------------------------------------------------------- 操作

    /** 对弈方式切换：普通棋盘重开；象棋按同棋种重建；联机中不允许改。 */
    private void onPlayModeChanged() {
        if (room != null) {
            statusLabel.setText(t("room.noNewGame"));
            suppressNewGame = true;
            playModeCombo.setSelectedItem(PlayMode.SINGLE);
            suppressNewGame = false;
            return;
        }
        if (chessActive()) {
            startDedicatedChess(chessGame.variant(), chessGame.variant().label());
            statusLabel.setText(t("status.playModeChanged",
                    ((PlayMode) playModeCombo.getSelectedItem()).label()));
            return;
        }
        if (pokerMode || junqiMode || checkersMode || flightMode || mahjongMode) {
            return;
        }
        newGame();
    }

    private void newGame() {
        if (room != null) {
            statusLabel.setText(t("room.noNewGame"));
            return;
        }
        clearDedicatedModes();
        setDedicatedMode(false);
        showNormalBoard();
        GameMode mode = (GameMode) modeCombo.getSelectedItem();
        PlayMode playMode = (PlayMode) playModeCombo.getSelectedItem();
        int size = (Integer) sizeCombo.getSelectedItem();
        aiTimer.stop();
        goAi.cancel();          // 上一局的在途计算作废，别落到新棋盘上
        resetAiLevel();
        game = new Game(size, mode, playMode);
        recorder = new GameRecorder(mode, size);
        boardPanel.setGame(game);
        setTitle(t("title.main"));
        statusLabel.setText(t("status.startedNormal", playMode.label(), mode.label()));
        syncMenuSelection();
        refresh();
        fitWindow();
    }

    /**
     * 清理所有专用游戏（象棋/扑克/军棋/跳棋/飞行棋）的状态。
     * 每次进入新游戏前调用，避免上一款游戏的模式标记残留，导致信息面板/自动返回判断串味。
     */
    private void clearDedicatedModes() {
        aiTimer.stop();
        goAi.cancel();          // 换玩法时作废在途的 AI 计算
        chessAiWorker.cancel();
        endReturnTimer.stop();
        endReturnScheduled = false;
        // 专用玩法面板里的「AI 行动」持续模式也要停，避免离开后旧面板继续走棋
        if (pokerPanel != null) pokerPanel.stopAutoAi();
        if (junqiPanel != null) junqiPanel.stopAutoAi();
        if (checkersPanel != null) checkersPanel.stopAutoAi();
        if (flightPanel != null) flightPanel.stopAutoAi();
        pokerMode = false;
        pokerPanel = null;
        junqiMode = false;
        junqiPanel = null;
        checkersMode = false;
        checkersPanel = null;
        flightMode = false;
        flightPanel = null;
        solitaireMode = false;
        solitairePanel = null;
        tictactoeMode = false;
        tictactoePanel = null;
        mahjongMode = false;
        mahjongPanel = null;
        if (mahjongSpeedPanel != null) {
            mahjongSpeedPanel.setVisible(false);
            mahjongSpeedPanel.update(null, 0);
        }
        chessGame = null;
    }

    /** 棋盘区切回普通棋盘（五子棋/吃子/目数）。 */
    private void showNormalBoard() {
        boardHost = boardPanel;
        boardScroll.setViewportView(boardPanel);
        boardScroll.setBorder(BorderFactory.createTitledBorder(t("board.title")));
        boardScroll.revalidate();
        boardScroll.repaint();
        if (chessInputPanel != null) {
            chessInputPanel.setVisible(false);
        }
    }

    /** 棋盘区切换到指定游戏面板，并同步边框标题（避免扑克/飞行棋仍显示“下棋”说明）。 */
    private void showBoard(java.awt.Component component, String title) {
        showBoard(component, title, false);
    }

    /**
     * @param fill true 时面板铺满棋盘区（扑克/军棋/跳棋/飞行棋这类带侧栏的复合面板），
     *             false 时按棋盘自身尺寸居中（象棋、五子棋等固定尺寸棋盘）
     */
    private void showBoard(java.awt.Component component, String title, boolean fill) {
        boardHost = new CenterPanel(component, fill);
        boardScroll.setViewportView(boardHost);
        boardScroll.setBorder(BorderFactory.createTitledBorder(title));
        boardScroll.revalidate();
        boardScroll.repaint();
        fitWindow();
    }

    /** 打包窗口并把尺寸/位置收敛到可用屏幕内，避免窗口高于任务栏或跑出屏幕。 */
    private void fitWindow() {
        Dimension before = getSize();
        pack();
        // 只放大不缩小：切换游戏时窗口不会忽大忽小地跳动
        setSize(Math.max(before.width, getWidth()), Math.max(before.height, getHeight()));
        fitToScreen();
    }

    private void fitToScreen() {
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int w = Math.min(getWidth(), usable.width);
        int h = Math.min(getHeight(), usable.height);
        if (w != getWidth() || h != getHeight()) {
            setSize(w, h);
        }
        int maxX = usable.x + usable.width - getWidth();
        int maxY = usable.y + usable.height - getHeight();
        setLocation(Math.max(usable.x, Math.min(getX(), maxX)),
                Math.max(usable.y, Math.min(getY(), maxY)));
    }

    /** 开始国际象棋/中国象棋：使用专用规则引擎与棋盘。 */
    private void startDedicatedChess(ChessVariant variant, String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        // 象棋也保留「对弈方式」，否则进了棋盘就再也切不到人机
        if (playModePanel != null) {
            playModePanel.setVisible(true);
        }
        PlayMode playMode = (PlayMode) playModeCombo.getSelectedItem();
        chessGame = new ChessGame(variant, playMode);
        chessRecorder.clear(variant);
        chessBoardPanel.setGame(chessGame);
        chessInputPanel.setVisible(true);
        redMoveInput.setText("");
        blackMoveInput.setText("");
        showBoard(chessBoardPanel, t("board.title.chess", label));
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.startedChess", label, playMode.label()));
        refresh();
    }

    /** 开始扑克玩法：切换到扑克专用面板。 */
    private void startPoker(PokerVariant variant, String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        pokerMode = true;
        pokerPanel = new PokerPanel(variant, this::refresh);
        showBoard(pokerPanel, variant == com.example.gosim.poker.PokerVariant.BLACKJACK
                ? t("board.title.pokerDuel", label) : t("board.title.poker", label), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.started", label,
                variant == com.example.gosim.poker.PokerVariant.BLACKJACK
                        ? t("poker.duelDesc") : variant.description()));
        refresh();
        PokerPanel panel = pokerPanel;
        SwingUtilities.invokeLater(panel::playIntro);
    }

    /** 开始接龙：单人纸牌，有自己的牌桌面板与自动走子。 */
    private void startSolitaire(String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        solitaireMode = true;
        // 通关后弹结束提示，选「回到主选择页面」直接回大厅
        solitairePanel = new SolitairePanel(this::refresh, this::returnToMenu);
        showBoard(solitairePanel, t("board.title.solitaire", label), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.startedSolitaire", label));
        refresh();
    }

    /** 开始井字棋：专用面板（悔棋/提示/自动应手/双人/键盘操作）。 */
    private void startTicTacToe(String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        tictactoeMode = true;
        tictactoePanel = new TicTacToePanel(this::refresh, this::returnToMenu,
                () -> (Difficulty) difficultyCombo.getSelectedItem());
        showBoard(tictactoePanel, t("board.title.tictactoe"), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.startedTicTacToe", label));
        refresh();
    }

    /** 开始军棋玩法：切换到军棋面板。 */
    private void startJunqi(JunqiVariant variant, String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        junqiMode = true;
        junqiPanel = new JunqiPanel(this::refresh, variant);
        showBoard(junqiPanel, t("board.title.junqi"), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.started", label, variant.description()));
        refresh();
    }

    /** 开始跳棋玩法：切换到跳棋面板。 */
    private void startCheckers(CheckersVariant variant, String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        checkersMode = true;
        checkersPanel = new CheckersPanel(this::refresh, variant);
        showBoard(checkersPanel, t("board.title.checkers"), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.started", label, variant.description()));
        refresh();
    }

    /** 开始飞行棋：切换到飞行棋面板（玩家红方，其余三方 AI）。 */
    private void startFlight(String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        flightMode = true;
        flightPanel = new FlightPanel(this::refresh);
        showBoard(flightPanel, t("board.title.flight"), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.startedFlight", label));
        refresh();
    }

    /** 开始麻将：单人（东位）对三个 AI，牌桌与操作都在专用面板里。 */
    private void startMahjong(String label) {
        clearDedicatedModes();
        setDedicatedMode(true);
        mahjongMode = true;
        mahjongPanel = new MahjongPanel(this::refresh);
        showBoard(mahjongPanel, t("board.title.mahjong"), true);
        setTitle(t("title.game", label));
        statusLabel.setText(t("status.startedMahjong", label));
        refresh();
    }

    /** 切回普通棋盘（五子棋/吃子/目数），并清除所有专用游戏状态。 */
    private void leaveDedicatedChess() {
        clearDedicatedModes();
        showNormalBoard();
        setTitle(t("title.main"));
        statusLabel.setText(t("status.backToNormal"));
        refreshCore();   // 立即把右侧信息区/胜率条切回普通棋类，避免仍显示上一个玩法
        fitWindow();
    }

    private void syncMenuSelection() {
        suppressNewGame = true;
        for (int i = 0; i < ruleMenuItems.length; i++) {
            ruleMenuItems[i].setSelected(GameMode.values()[i] == game.mode());
        }
        for (int i = 0; i < playMenuItems.length; i++) {
            playMenuItems[i].setSelected(PlayMode.values()[i] == game.playMode());
        }
        suppressNewGame = false;
    }

    private void toggleAutoPlay() {
        autoPlayEnabled = !autoPlayEnabled;
        autoPlayButton.setText(autoPlayEnabled ? t("toolbar.stopAuto") : t("toolbar.resumeAuto"));
        statusLabel.setText(autoPlayEnabled ? t("status.aiResumed") : t("status.aiPaused"));
        if (!autoPlayEnabled) {
            aiTimer.stop();
        } else {
            refresh();
        }
    }

    private void performAiMove() {
        if (chessGame != null) {
            performChessAiMove();
            return;
        }
        if (!game.isAiTurn() || !autoPlayEnabled) {
            aiTimer.stop();
            return;
        }
        if (goAi.isBusy()) {
            return;   // 上一手还在算，等下个 tick 再看
        }
        Stone side = game.currentPlayer();
        int expectedMoves = game.moves().size();
        Difficulty levelBefore = goAi.effective(difficulty);
        goAi.request(difficulty,
                () -> goEngine.chooseMove(game, side, levelBefore),
                // 保底：内置启发式的最低档，毫秒级，绝不拖住界面
                () -> AiPlayer.bestMove(game, side, Difficulty.EASY),
                delivery -> applyGoAiMove(side, expectedMoves, levelBefore, delivery));
    }

    /** 把后台算出的落子应用到棋局；局面在此期间变了（悔棋/重开）就丢弃。 */
    private void applyGoAiMove(Stone side, int expectedMoves, Difficulty levelBefore,
                               AiMoveRunner.Delivery<Point> delivery) {
        if (delivery.outcome() == AiMoveRunner.Outcome.ERROR) {
            aiTimer.stop();
            String message = delivery.error() == null ? "" : delivery.error().getMessage();
            statusLabel.setText(t("status.aiError", message));
            JOptionPane.showMessageDialog(this, message, t("status.aiErrorTitle"), JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (game.moves().size() != expectedMoves || game.currentPlayer() != side || !game.isAiTurn()
                || game.status() != Game.Status.ONGOING) {
            refresh();   // 局面已变，这一步作废
            return;
        }
        // 只有真的又降了一档才提示；已经在最低档还慢，就只能用保底棋继续，不必每手都喊
        String notice = delivery.outcome() == AiMoveRunner.Outcome.DOWNGRADED
                && delivery.level() != levelBefore ? slowAiNotice(delivery) : null;
        Point point = delivery.value();
        if (point == null) {
            if (game.mode() == GameMode.TERRITORY) {
                Game.PlayResult passResult = game.pass();
                statusLabel.setText(compose(notice,
                        passResult.ok() ? passResult.message() : t("status.aiNoMove")));
            } else {
                statusLabel.setText(compose(notice, t("status.aiNoMoveEnd")));
                aiTimer.stop();
            }
            refresh();
            return;
        }
        Game.PlayResult result = game.play(point.row(), point.col());
        statusLabel.setText(compose(notice, t("status.aiMove",
                "AI[" + engineManager.name() + "/" + delivery.level().label() + "] " + side.displayName(),
                point, result.ok() ? "" : t("status.moveFailed"))));
        refresh();
    }

    /**
     * 降档提示与走子信息合成一行：单独把提示写在状态栏会被随后的走子文案盖掉，
     * 只剩浮层在看不着的时候（读屏、离屏）就丢了这条信息。
     */
    private static String compose(String notice, String message) {
        return notice == null ? message : notice + "  " + message;
    }

    /** AI 回得太慢：降档已生效，浮层提示一句并返回同样的文案给状态栏。 */
    private String slowAiNotice(AiMoveRunner.Delivery<?> delivery) {
        String text = t("ai.slow.notice",
                String.format("%.1f", delivery.elapsedMs() / 1000.0), delivery.level().label());
        Toast.show(this, text);
        return text;
    }

    /** 测试钩子：替换围棋/五子棋引擎（例如注入一个故意很慢的假引擎）。 */
    void setGoEngineForTests(com.example.gosim.ai.AiEngine engine) {
        this.goEngine = engine == null ? engineManager : engine;
    }

    /** 开新局或玩家改难度时，把「超时降档」的状态清掉。 */
    private void resetAiLevel() {
        goAi.resetLevel();
        chessAiWorker.resetLevel();
    }

    /** 提交文字走棋指令：解析→走子→同步棋谱/胜率，并交由 AI 应对。 */
    private void submitTextMove(com.example.gosim.chess.PieceColor side) {
        if (chessGame == null) {
            statusLabel.setText(t("status.notDedicatedChess"));
            return;
        }
        if (chessGame.status() != ChessGame.Status.ONGOING) {
            statusLabel.setText(t("status.gameOverNoMove"));
            return;
        }
        if (chessGame.currentPlayer() != side) {
            statusLabel.setText(t("status.notYourTurn", chessGame.currentPlayer().label()));
            return;
        }
        if (chessGame.isAiTurn()) {
            statusLabel.setText(t("status.aiThinking"));
            return;
        }
        JTextField field = side == com.example.gosim.chess.PieceColor.RED ? redMoveInput : blackMoveInput;
        String text = field.getText();
        ChessMoveParser.ParseResult parsed = ChessMoveParser.parse(chessGame, text);
        if (!parsed.ok()) {
            statusLabel.setText(t("status.textMoveFailed", parsed.message()));
            JOptionPane.showMessageDialog(this, parsed.message(), t("status.unknownCommand"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        ChessGame.PlayResult result = chessGame.play(parsed.move());
        if (!result.ok()) {
            statusLabel.setText(t("status.textMoveFailed", result.message()));
            return;
        }
        SoundController.get().play(result.captured() != null ? SoundEffect.CAPTURE : SoundEffect.STONE);
        chessRecorder.record(chessGame.history().get(chessGame.history().size() - 1));
        field.setText("");
        statusLabel.setText(t("status.chessMove", side.label(), result.message()));
        refresh();
    }

    private void performChessAiMove() {
        if (!chessGame.isAiTurn() || !autoPlayEnabled) {
            aiTimer.stop();
            return;
        }
        if (chessAiWorker.isBusy()) {
            return;
        }
        com.example.gosim.chess.PieceColor side = chessGame.currentPlayer();
        int expectedMoves = chessGame.history().size();
        Difficulty levelBefore = chessAiWorker.effective(difficulty);
        chessAiWorker.request(difficulty,
                () -> {
                    Difficulty level = levelBefore;
                    ChessMove move = chessAi.chooseMove(chessGame, side, level);
                    // 引擎不支持该棋种时回退内置 AI
                    return move != null || chessAi == builtinAi ? move : builtinAi.chooseMove(chessGame, side, level);
                },
                // 保底：内置 AI 最低档 + 短时间上限，毫秒级返回一手合法着法
                () -> builtinAi.chooseMove(chessGame, side, Difficulty.EASY, 200),
                delivery -> applyChessAiMove(side, expectedMoves, levelBefore, delivery));
    }

    /** 把后台算出的着法应用到棋局；局面在此期间变了就丢弃。 */
    private void applyChessAiMove(com.example.gosim.chess.PieceColor side, int expectedMoves,
                                  Difficulty levelBefore, AiMoveRunner.Delivery<ChessMove> delivery) {
        if (delivery.outcome() == AiMoveRunner.Outcome.ERROR) {
            aiTimer.stop();
            String message = delivery.error() == null ? "" : delivery.error().getMessage();
            statusLabel.setText(t("status.aiError", message));
            return;
        }
        if (chessGame.history().size() != expectedMoves || chessGame.currentPlayer() != side
                || !chessGame.isAiTurn()) {
            refresh();
            return;
        }
        String notice = delivery.outcome() == AiMoveRunner.Outcome.DOWNGRADED
                && delivery.level() != levelBefore ? slowAiNotice(delivery) : null;
        ChessMove move = delivery.value();
        if (move == null) {
            aiTimer.stop();
            statusLabel.setText(compose(notice, t("status.chessAiNoMove")));
            refresh();
            return;
        }
        ChessGame.PlayResult result = chessGame.play(move);
        chessRecorder.record(chessGame.history().get(chessGame.history().size() - 1));
        if (result.ok()) {
            SoundController.get().play(result.captured() != null ? SoundEffect.CAPTURE : SoundEffect.STONE);
        }
        statusLabel.setText(compose(notice,
                "AI[" + delivery.level().label() + "] " + side.label() + " " + result.message()));
        refresh();
    }

    private void undo() {
        if (room != null) {
            statusLabel.setText(t("room.noUndo"));
            return;
        }
        aiTimer.stop();
        if (tictactoeMode && tictactoePanel != null) {
            if (tictactoePanel.undo()) {
                statusLabel.setText(t("status.undone"));
            } else {
                statusLabel.setText(t("status.nothingToUndo"));
            }
            refresh();
            return;
        }
        if (solitaireMode && solitairePanel != null) {
            if (solitairePanel.undo()) {
                statusLabel.setText(t("status.undone"));
            } else {
                statusLabel.setText(t("status.nothingToUndo"));
            }
            refresh();
            return;
        }
        if (chessGame != null) {
            if (chessGame.undo()) {
                chessRecorder.undoLast();
                chessBoardPanel.clearSelection();
                statusLabel.setText(t("status.undone"));
            } else {
                statusLabel.setText(t("status.nothingToUndo"));
            }
            refresh();
            return;
        }
        if (game.undo()) {
            recorder.undoLast();
            statusLabel.setText(t("status.undone"));
        } else {
            statusLabel.setText(t("status.nothingToUndo"));
        }
        refresh();
    }

    private void undoDelete() {
        Game.PlayResult result = game.undoDelete();
        statusLabel.setText(result.message());
        refresh();
    }

    private void pass() {
        Game.PlayResult result = game.pass();
        statusLabel.setText(result.message());
        if (result.ok() && room != null && !applyingRemote) {
            room.sendMove(GamePayload.encodePass());
        }
        refresh();
    }

    private void finishScoring() {
        Game.PlayResult result = game.finishScoring();
        statusLabel.setText(result.message());
        refresh();
    }

    private void saveRecord() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(t("dialog.saveTitle"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath();
        try {
            if (chessGame != null) {
                chessRecorder.save(path);
            } else {
                recorder.save(path);
            }
            statusLabel.setText(t("status.recordSaved", path));
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, t("status.saveFail", ex.getMessage()), t("status.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void loadRecord() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(t("dialog.loadTitle"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            Path path = chooser.getSelectedFile().toPath();
            String head = java.nio.file.Files.readAllLines(path, java.nio.charset.StandardCharsets.UTF_8)
                    .stream().findFirst().orElse("");
            if (head.startsWith("CHESSSIM-RECORD")) {
                ChessGame loadedGame = ChessRecorder.load(path);
                aiTimer.stop();
                startDedicatedChess(loadedGame.variant(), loadedGame.variant().label());
                for (ChessGame.MoveRecord mr : loadedGame.history()) {
                    chessGame.play(mr.move());
                }
                statusLabel.setText(t("status.chessRecordLoaded", chessGame.moveCount()));
                refresh();
                return;
            }
            GameRecorder loaded = GameRecorder.load(path);
            Game replay = new Game(loaded.boardSize(), loaded.mode());
            for (RecordEntry entry : loaded.entries()) {
                replay.play(entry.row(), entry.col());
            }
            aiTimer.stop();
            // 从扑克/军棋等专用界面加载普通棋谱时，先退回普通棋盘，否则棋盘与界面不一致
            clearDedicatedModes();
            setDedicatedMode(false);
            showNormalBoard();
            game = replay;
            recorder = loaded;
            suppressNewGame = true;
            modeCombo.setSelectedItem(loaded.mode());
            sizeCombo.setSelectedItem(loaded.boardSize());
            suppressNewGame = false;
            boardPanel.setGame(game);
            syncMenuSelection();
            statusLabel.setText(t("status.recordLoaded", loaded.size()));
            fitWindow();
        } catch (IOException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, t("status.loadFail", ex.getMessage()), t("status.error"), JOptionPane.ERROR_MESSAGE);
        }
        refresh();
    }

    // ---------------------------------------------------------------- 主菜单功能

    /** 主菜单 → 开始游戏：打开游戏选择器，按所选游戏切换规则并开始。 */
    private void startGame() {
        GameCatalog game = new GameChooserDialog(this).showChooser();
        if (game != null) {
            startWithCatalog(game);
        }
    }

    /** 供启动时调用：直接按所选游戏开局（主窗口已构建好）。 */
    public void startWithCatalog(GameCatalog game) {
        if (game == null) return;
        // 分类入口：先弹二级菜单选具体玩法，选完再开局
        if (game.isCheckersCategory()) {
            GameCatalog picked = new CheckersChooserDialog(this).showChooser();
            if (picked != null) {
                startWithCatalog(picked);
            }
            return;
        }
        if (game.isChessCategory()) {
            GameCatalog picked = new ChessChooserDialog(this).showChooser();
            if (picked != null) {
                startWithCatalog(picked);
            }
            return;
        }
        if (game.isJunqiCategory()) {
            GameCatalog picked = new JunqiChooserDialog(this).showChooser();
            if (picked != null) {
                startWithCatalog(picked);
            }
            return;
        }
        if (game.isWeiqiCategory()) {
            GameCatalog picked = new GoChooserDialog(this).showChooser();
            if (picked != null) {
                startWithCatalog(picked);
            }
            return;
        }
        if (game.isPokerCategory()) {
            GameCatalog picked = new PokerChooserDialog(this).showChooser();
            if (picked != null) {
                startWithCatalog(picked);
            }
            return;
        }
        showGameView();
        if (game.isTicTacToe()) {
            startTicTacToe(game.label());
            return;
        }
        if (game.isMahjong()) {
            startMahjong(game.label());
            return;
        }
        if (!game.implemented()) {
            statusLabel.setText(t("status.notImplemented", game.label()));
            return;
        }
        if (game.isDedicatedChess()) {
            startDedicatedChess(game.chessVariant(), game.label());
            return;
        }
        if (game.isSolitaire()) {
            startSolitaire(game.label());
            return;
        }
        if (game.isPoker()) {
            startPoker(game.pokerVariant(), game.label());
            return;
        }
        if (game.isJunqi()) {
            startJunqi(game.junqiVariant(), game.label());
            return;
        }
        if (game.isCheckers()) {
            startCheckers(game.checkersVariant(), game.label());
            return;
        }
        if (game.isFlight()) {
            startFlight(game.label());
            return;
        }
        suppressNewGame = true;
        modeCombo.setSelectedItem(game.mode());
        suppressNewGame = false;
        newGame();
        statusLabel.setText(t("status.gameStarted", game.label(), game.mode().label()));
    }

    /** 下拉框统一按本地化 label 显示，而不是枚举的 toString()。 */
    private static <T> javax.swing.ListCellRenderer<T> labeledRenderer(java.util.function.Function<T, String> label) {
        return (list, value, index, selected, focus) -> {
            JLabel cell = new JLabel(value == null ? "" : label.apply(value));
            cell.setOpaque(true);
            cell.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            cell.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            return cell;
        };
    }

    /** 主菜单 → 加入游戏：加载存档 / 加入房间 / 创建房间。 */
    private void joinGame() {
        JoinGameDialog.Choice choice = new JoinGameDialog(this).showDialog();
        if (choice == null) {
            return;
        }
        switch (choice.kind()) {
            case LOAD_SAVE -> loadRecord();
            case JOIN_ROOM -> connectToRoom(choice.target(), choice.password());
            case HOST_ROOM -> hostRoom(choice.game(), choice.password(), choice.players());
        }
    }

    // ---------------------------------------------------------------- 联机

    /** 加入房间：后台连接，成功后再切界面，避免卡住事件线程。 */
    private void connectToRoom(String target, String password) {
        leaveRoomQuietly();
        statusLabel.setText(t("room.connecting"));
        new Thread(() -> {
            try {
                // 昵称用「客人」而不是「你」：房主的聊天记录里会显示发送者名字，
                // 写成「你」会让房主以为自己说的
                MultiplayerSession session = MultiplayerSession.join(target, password,
                        t("room.joined"), 4000, new RoomBridge());
                SwingUtilities.invokeLater(() -> enterGuestRoom(session));
            } catch (RoomException ex) {
                SwingUtilities.invokeLater(() -> reportRoomError(ex));
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this,
                        t("room.connectFail", ex.getMessage()), t("status.error"),
                        JOptionPane.ERROR_MESSAGE));
            }
        }, "gosim-join").start();
    }

    private void enterGuestRoom(MultiplayerSession session) {
        try {
            startGameFromKey(session.gameKey());
        } catch (RuntimeException ex) {
            session.close();
            JOptionPane.showMessageDialog(this, t("room.unsupported"), t("join.room.title"),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        room = session;
        mySeat = session.seat();
        spectating = session.isSpectator();
        // 把房主已经下过的棋补上，界面才与对方一致
        applyingRemote = true;
        try {
            for (String move : session.history()) {
                applyPayload(move);
            }
        } finally {
            applyingRemote = false;
        }
        attachRemoteLink();
        attachAuthority(false);
        showRoomPanel(session);
        // 补发房主缓存的聊天：放在 showRoomPanel（会清屏）之后，顺序才是欢迎语→历史消息
        replayChatHistory(session);
        statusLabel.setText(t("room.connected", session.code()));
        refresh();
        applySpectatorMode();
    }

    /**
     * 观战模式：棋盘区整块只读（{@link #boardLayer} 吞掉鼠标/键盘），
     * 麻将例外——它有自己的「换桌/换视角」下拉，不能整块封死。
     */
    private void applySpectatorMode() {
        if (boardLayer != null) {
            boardLayer.repaint();
        }
        if (spectating) {
            if (chessInputPanel != null) {
                chessInputPanel.setVisible(false);
            }
            if (room != null) {
                statusLabel.setText(t("room.connectedSpectating", room.code()));
            }
        }
    }

    /** 建房（两人）：保留给旧的反射调用与棋类玩法。 */
    private void hostRoom(GameCatalog catalog, String password) {
        hostRoom(catalog, password, 2);
    }

    /** 建房：先按所选玩法开局（强制双人、无 AI），再把房间号/密码亮出来。 */
    private void hostRoom(GameCatalog catalog, String password, int players) {
        if (catalog == null || !GameKeys.supports(catalog)) {
            JOptionPane.showMessageDialog(this, t("room.unsupported"), t("join.host.title"),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        leaveRoomQuietly();
        prepareTwoPlayerMode();
        startWithCatalog(catalog);
        String key = currentGameKey();
        boolean mahjong = catalog.isMahjong();
        int playerSeats = Math.max(2, Math.min(GameKeys.maxPlayers(catalog), players));
        // 所有玩法都开 6 个观战位：观战只读，只能看不能替玩家出牌
        int spectatorSlots = com.example.gosim.net.MultiplayerSession.MAX_SPECTATORS;
        try {
            MultiplayerSession session = MultiplayerSession.host(key, password, playerSeats,
                    spectatorSlots, t("room.hosting"), List.of(), new RoomBridge());
            room = session;
            mySeat = 0;
            if (mahjong) {
                startMahjongHall(session);
            } else {
                attachRemoteLink();
                attachAuthority(true);
            }
            showRoomPanel(session);
            statusLabel.setText(t("room.hostReady", session.code()));
            if (!session.discoveryActive()) {
                roomPanel.setStatus(t("room.discoveryOff", session.address()), true);
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, t("room.connectFail", ex.getMessage()),
                    t("status.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    /** 房主开麻将大厅：自己坐 0 号桌东位，其余座位按加入顺序分配，空位 AI 补。 */
    private void startMahjongHall(MultiplayerSession session) {
        mahjongHall = new com.example.gosim.mahjong.MahjongHall(
                new java.util.Random().nextLong(), session.maxSpectators());
        com.example.gosim.mahjong.MahjongAuthority hostTable = mahjongHall.table(0);
        // 大厅统一广播：这里的快照参数用不上，按每个客人的桌号/座位重新裁剪
        hostTable.setBroadcaster(snapshot -> publishMahjongHall());
        authority = hostTable;
        if (mahjongPanel != null) {
            mahjongPanel.setAuthority(hostTable);
            mahjongPanel.setTableCount(1);
        }
        startMahjongHallTimer();
    }

    private void startMahjongHallTimer() {
        if (mahjongHallTimer == null) {
            mahjongHallTimer = new Timer(45, e -> {
                if (mahjongHall == null) {
                    return;
                }
                if (mahjongHall.tick(System.currentTimeMillis())) {
                    publishMahjongHall();
                }
            });
            mahjongHallTimer.setRepeats(true);
        }
        mahjongHallTimer.start();
    }

    /** 多桌麻将：按每个客人的桌号与座位裁剪快照，观战位按自己选的桌/视角发。 */
    private void publishMahjongHall() {
        if (room == null || mahjongHall == null) {
            return;
        }
        int maxPlayers = room.maxSeats();
        room.forEachPeer((seat, spectator) -> {
            String snapshot = spectator
                    ? mahjongHall.snapshotForSpectator(seat - maxPlayers)
                    : mahjongHall.snapshotForPlayer(seat);
            if (snapshot != null && !snapshot.isBlank()) {
                room.sendStateTo(seat, snapshot);
            }
        });
        if (mahjongPanel != null) {
            mahjongPanel.setTableCount(mahjongHall.tableCount());
            mahjongPanel.refreshRemote();
        }
    }

    /** 联机对局统一走「双人、无 AI」，否则房主这边会自动落子，客人看到的局面就乱了。 */
    private void prepareTwoPlayerMode() {
        autoPlayEnabled = false;
        aiTimer.stop();
        suppressNewGame = true;
        playModeCombo.setSelectedItem(PlayMode.SINGLE);
        suppressNewGame = false;
    }

    /** 当前对局的玩法标识，用于告诉客人该开哪种棋。 */
    private String currentGameKey() {
        if (solitaireMode && solitairePanel != null) {
            return GameKeys.solitaire();
        }
        if (mahjongMode && mahjongPanel != null) {
            return GameKeys.mahjong();
        }
        if (flightMode && flightPanel != null) {
            return GameKeys.flight();
        }
        if (junqiMode && junqiPanel != null) {
            return GameKeys.junqi(junqiPanel.currentPage().mode());
        }
        if (pokerMode && pokerPanel != null) {
            return GameKeys.poker(pokerPanel.variant());
        }
        if (tictactoeMode && tictactoePanel != null) {
            return GameKeys.ticTacToe();
        }
        if (checkersMode && checkersPanel != null) {
            return GameKeys.checkers(checkersPanel.currentVariant());
        }
        if (chessGame != null) {
            return GameKeys.chess(chessGame.variant());
        }
        return GameKeys.board(game.mode(), game.board().size());
    }

    /** 客人侧：按房间里的玩法标识把界面切到同一种棋。 */
    private void startGameFromKey(String key) {
        prepareTwoPlayerMode();
        // 必须先把视图从大厅切到对局：少了这一步，客人会留在大厅卡片上，
        // 棋盘其实已经建好了（startWithCatalog 里也是先切视图再开局）
        showGameView();
        if (GameKeys.isSolitaire(key)) {
            startSolitaire(GameCatalog.SOLITAIRE.label());
            return;
        }
        if (GameKeys.isMahjong(key)) {
            startMahjong(GameCatalog.MAHJONG.label());
            return;
        }
        if (GameKeys.isFlight(key)) {
            startFlight(GameCatalog.AEROPLANE_CHESS.label());
            return;
        }
        if (GameKeys.isJunqi(key)) {
            com.example.gosim.junqi.JunqiGame.Mode mode = GameKeys.junqiMode(key);
            GameCatalog catalog = mode == com.example.gosim.junqi.JunqiGame.Mode.OPEN
                    ? GameCatalog.JUNQI_OPEN
                    : mode == com.example.gosim.junqi.JunqiGame.Mode.SETUP
                    ? GameCatalog.JUNQI_SETUP : GameCatalog.JUNQI_FANQI;
            startJunqi(catalog.junqiVariant(), catalog.label());
            return;
        }
        if (GameKeys.isPoker(key)) {
            com.example.gosim.poker.PokerVariant variant = GameKeys.pokerVariant(key);
            startPoker(variant, variant.label());
            return;
        }
        // 必须先把视图从大厅切到对局：startWithCatalog 里也是这么做的。
        // 少了这一步，客人会被留在「大厅」卡片上，而棋盘其实已经建好了。
        showGameView();
        if (GameKeys.isTicTacToe(key)) {
            startTicTacToe(GameCatalog.TIC_TAC_TOE.label());
            return;
        }
        if (GameKeys.isCheckers(key)) {
            CheckersVariant variant = GameKeys.checkersVariant(key);
            GameCatalog catalog = variant == CheckersVariant.CHINESE
                    ? GameCatalog.CHECKERS : GameCatalog.INTERNATIONAL_CHECKERS;
            startCheckers(variant, catalog.label());
            return;
        }
        if (GameKeys.isChess(key)) {
            ChessVariant variant = GameKeys.chessVariant(key);
            startDedicatedChess(variant, variant.label());
            return;
        }
        GameMode mode = GameKeys.boardMode(key);
        int size = GameKeys.boardSize(key);
        suppressNewGame = true;
        modeCombo.setSelectedItem(mode);
        sizeCombo.setSelectedItem(size);
        suppressNewGame = false;
        newGame();
    }

    /** 客人进房：把房主缓存的最近聊天补到界面上。 */
    private void replayChatHistory(MultiplayerSession session) {
        if (chatPanel == null) {
            return;
        }
        for (com.example.gosim.net.ChatEntry entry : session.chatHistory()) {
            // 按会话 ID 判断「我说的」：座位会被后来的人复用，历史里就会把自己的话染成别人的颜色
            chatPanel.append(entry.name(), entry.text(), entry.session().equals(session.sessionId()));
        }
    }

    /**
     * 建房/进房后把联机能力交给专用面板。
     * <p>只给「纯走子同步」的玩法接线：井字棋与跳棋。棋盘/象棋走的是原有回调，不经过这里。</p>
     */
    private void attachRemoteLink() {
        if (room == null) {
            return;
        }
        RemoteLink link = new RemoteLink() {
            @Override
            public boolean myTurn() {
                return canLocalMove();
            }

            @Override
            public void sendMove(String payload) {
                room.sendMove(payload);
            }

            @Override
            public void sendReset(String prefix) {
                room.sendMove(GamePayload.encodeReset(prefix));
            }

            @Override
            public boolean isHost() {
                return room.role() == MultiplayerSession.Role.HOST;
            }
        };
        if (tictactoeMode && tictactoePanel != null) {
            tictactoePanel.setRemoteLink(link);
        } else if (checkersMode && checkersPanel != null) {
            checkersPanel.setRemoteLink(link);
        }
    }

    /**
     * 接入服务端权威对局：房主持有真实引擎并裁决一切随机与隐藏信息。
     * <p>客人这边只发「意图」，状态一律由房主广播回来。</p>
     */
    private void attachAuthority(boolean hostSide) {
        authority = null;
        if (room == null) {
            return;
        }
        if (solitaireMode && solitairePanel != null) {
            com.example.gosim.solitaire.SolitaireAuthority a =
                    new com.example.gosim.solitaire.SolitaireAuthority(hostSide, 1);
            authority = a;
            solitairePanel.setAuthority(a);
            bindAuthority(a);
            // 牌桌标题换成联机版：单机是「点牌选中」，联机是「双方共用一副牌」
            boardScroll.setBorder(BorderFactory.createTitledBorder(
                    t("board.title.solitaireOnline", t("game.SOLITAIRE.label"))));
            boardScroll.revalidate();
            boardScroll.repaint();
            return;
        }
        if (flightMode && flightPanel != null) {
            com.example.gosim.flight.FlightAuthority a = new com.example.gosim.flight.FlightAuthority(
                    hostSide,
                    hostSide ? com.example.gosim.flight.FlightColor.RED : com.example.gosim.flight.FlightColor.BLUE,
                    hostSide ? com.example.gosim.flight.FlightColor.BLUE : com.example.gosim.flight.FlightColor.RED);
            authority = a;
            flightPanel.setAuthority(a);
            bindAuthority(a);
            return;
        }
        if (mahjongMode && mahjongPanel != null) {
            int seat = room == null ? 0 : room.seat();
            boolean spectating = room != null && room.isSpectator();
            int table = spectating ? 0 : seat / com.example.gosim.mahjong.MahjongGame.SEATS;
            int seatInTable = spectating ? -1 : seat % com.example.gosim.mahjong.MahjongGame.SEATS;
            boolean[] auto = new boolean[com.example.gosim.mahjong.MahjongGame.SEATS];
            java.util.Arrays.fill(auto, true);
            if (room != null) {
                for (int s : room.playerSeats()) {
                    if (s / com.example.gosim.mahjong.MahjongGame.SEATS == table) {
                        auto[s % com.example.gosim.mahjong.MahjongGame.SEATS] = false;
                    }
                }
            }
            com.example.gosim.mahjong.MahjongAuthority a =
                    new com.example.gosim.mahjong.MahjongAuthority(hostSide,
                            new java.util.Random().nextLong(), seatInTable, auto, table);
            authority = a;
            mahjongPanel.setTableCount(Math.max(1,
                    (room == null ? 2 : room.playerCount() + 3) / 4));
            mahjongPanel.setAuthority(a);
            bindAuthority(a);
            return;
        }
        if (junqiMode && junqiPanel != null) {
            com.example.gosim.junqi.JunqiAuthority a = new com.example.gosim.junqi.JunqiAuthority(
                    hostSide, junqiPanel.currentPage().mode());
            authority = a;
            junqiPanel.setAuthority(a);
            bindAuthority(a);
            return;
        }
        if (pokerMode && pokerPanel != null) {
            // 21 点联机是双人对决（各拿一手牌比大小），单人模式才是玩家 vs 庄家
            if (pokerPanel.variant() == com.example.gosim.poker.PokerVariant.BLACKJACK) {
                com.example.gosim.poker.PokerDuelAuthority a =
                        new com.example.gosim.poker.PokerDuelAuthority(hostSide);
                authority = a;
                pokerPanel.setDuelAuthority(a);
                bindAuthority(a);
                return;
            }
            com.example.gosim.poker.PokerAuthority a = new com.example.gosim.poker.PokerAuthority(
                    hostSide, pokerPanel.variant());
            authority = a;
            pokerPanel.setAuthority(a);
            bindAuthority(a);
            return;
        }
    }

    /** 把权威对象的动作上行与状态广播接到房间上。 */
    private void bindAuthority(com.example.gosim.net.Authority a) {
        boolean guest = room != null && room.role() == MultiplayerSession.Role.GUEST;
        a.setOutbound(action -> {
            if (room != null) {
                room.sendAction(action);
            }
        });
        a.setBroadcaster(snapshot -> {
            if (room != null) {
                room.sendState(snapshot);
            }
        });
        if (guest) {
            // 客人刚进房：先要一份当前状态（房主可能已经下了好几手）
            a.perform("sync");
        } else if (a instanceof com.example.gosim.solitaire.SolitaireAuthority solitaire) {
            // 接龙：客人那边也随机发了一份牌，得用房主这副覆盖掉
            solitaire.publishInitialBoard();
        }
    }

    /**
     * 离开房间后摘掉联机链路。
     * <p>面板里的回调捕获了 {@code room}，不断开的话下一次「新局」会对着已关闭的房间发包。</p>
     */
    private void detachRemoteLink() {
        if (mahjongHallTimer != null) {
            mahjongHallTimer.stop();
        }
        mahjongHall = null;
        if (mahjongPanel != null) {
            mahjongPanel.setAuthority(null);
        }
        if (tictactoePanel != null) {
            tictactoePanel.setRemoteLink(null);
        }
        if (solitairePanel != null) {
            solitairePanel.setAuthority(null);
            // 标题换回单人版
            boardScroll.setBorder(BorderFactory.createTitledBorder(
                    t("board.title.solitaire", t("game.SOLITAIRE.label"))));
            boardScroll.revalidate();
            boardScroll.repaint();
        }
        if (checkersPanel != null) {
            checkersPanel.setRemoteLink(null);
        }
    }

    /** 应用对方的一手（或补历史棋谱）；坏消息直接丢弃，不打断对局。 */
    private void applyPayload(String payload) {
        if (GamePayload.isTicTacToe(payload)) {
            if (tictactoePanel == null) {
                return;
            }
            if (GamePayload.isReset(payload)) {
                tictactoePanel.applyRemoteReset();
            } else {
                tictactoePanel.applyRemoteMove(GamePayload.ticTacToeCell(payload));
            }
            return;
        }
        if (GamePayload.isCheckers(payload)) {
            if (checkersPanel == null) {
                return;
            }
            if (GamePayload.isReset(payload)) {
                checkersPanel.currentPage().applyRemoteReset();
            } else {
                checkersPanel.currentPage().applyRemoteMove(payload);
            }
            return;
        }
        int before = countPieces();
        if (GamePayload.apply(payload, game, chessGame)) {
            if (payload != null && !payload.endsWith("|pass")) {
                SoundController.get().play(countPieces() < before ? SoundEffect.CAPTURE : SoundEffect.STONE);
            }
            boardPanel.repaint();
            if (chessGame != null) {
                chessBoardPanel.clearSelection();
            }
        }
    }

    /** 当前棋盘上的棋子数，用来判断对方这一手有没有吃子。 */
    private int countPieces() {
        if (chessGame != null) {
            int count = 0;
            for (int r = 0; r < chessGame.board().rows(); r++) {
                for (int c = 0; c < chessGame.board().cols(); c++) {
                    if (chessGame.board().get(r, c) != null) {
                        count++;
                    }
                }
            }
            return count;
        }
        int size = game.board().size();
        int count = 0;
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (game.board().get(r, c) != Stone.EMPTY) {
                    count++;
                }
            }
        }
        return count;
    }

    private void onLocalBoardMove(int row, int col) {
        if (room == null || applyingRemote) {
            return;
        }
        room.sendMove(GamePayload.encodeBoard(row, col));
    }

    private void onLocalChessMove(ChessMove move) {
        if (room == null || applyingRemote) {
            return;
        }
        room.sendMove(GamePayload.encodeChess(move));
    }

    /** 点击无效时的提示：联机里多半是「还没轮到你」。 */
    private void onIllegalMoveHint() {
        if (room != null && !canLocalMove()) {
            statusLabel.setText(t("room.notYourTurn"));
        } else if (chessGame != null) {
            statusLabel.setText(t("status.selectFirst"));
        } else {
            statusLabel.setText(t("status.notAllowed"));
        }
    }

    /** 联机时只允许在自己的回合落子；非联机永远放行。 */
    private boolean canLocalMove() {
        return room == null || mySeat == currentSeat();
    }

    private int currentSeat() {
        if (tictactoeMode && tictactoePanel != null) {
            return tictactoePanel.game().currentPlayer() == TicTacToeGame.Mark.X ? 0 : 1;
        }
        if (checkersMode && checkersPanel != null) {
            return checkersPanel.currentPage().currentColor() == PieceColor.RED ? 0 : 1;
        }
        if (chessGame != null) {
            return chessGame.currentPlayer() == com.example.gosim.chess.PieceColor.RED ? 0 : 1;
        }
        return game.currentPlayer() == Stone.BLACK ? 0 : 1;
    }

    private void showRoomPanel(MultiplayerSession session) {
        if (roomPanel == null) {
            return;
        }
        roomPanel.setRoom(session.code(), session.password(),
                session.role() == MultiplayerSession.Role.HOST, session.seat(),
                session.isSpectator());
        lastPeerCount = session.playerCount();
        roomPanel.setAddress(session.address());
        roomPanel.setPeers(session.playerCount(), session.maxSeats(),
                session.spectatorCount(), session.maxSpectators());
        roomPanel.setStatus(t(session.role() == MultiplayerSession.Role.HOST
                ? "room.opponentWaiting" : "room.opponentConnected"), false);
        roomPanel.setVisible(true);
        if (roomPanel.getParent() != null) {
            roomPanel.getParent().revalidate();
            roomPanel.getParent().repaint();
        }
        if (chatPanel != null) {
            chatPanel.clear();
            chatPanel.setInputEnabled(true);
        }
        if (chatRow != null) {
            chatRow.setVisible(true);
            chatRow.revalidate();
            chatRow.repaint();
        }
    }

    private void copyRoomCode() {
        if (room == null) {
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(room.code()), null);
        statusLabel.setText(t("room.copied"));
    }

    private void changeRoomPassword() {
        if (room == null) {
            return;
        }
        if (room.role() != MultiplayerSession.Role.HOST) {
            statusLabel.setText(t("room.hostOnly"));
            return;
        }
        String next = (String) JOptionPane.showInputDialog(this, t("room.changePrompt"),
                t("room.password"), JOptionPane.PLAIN_MESSAGE, null, null, room.password());
        if (next == null) {
            return;
        }
        String value = next.trim();
        room.changePassword(value);
        roomPanel.setPassword(value);
        statusLabel.setText(t("room.passwordUpdated"));
    }

    private void leaveRoom() {
        boolean had = room != null;
        leaveRoomQuietly();
        if (had) {
            statusLabel.setText(t("room.left"));
        }
        refresh();
    }

    /** 收到权威快照后刷新对应面板。 */
    private void refreshRemoteAuthority() {
        if (solitairePanel != null) {
            solitairePanel.refreshRemote();
        }
        if (flightPanel != null) {
            flightPanel.refreshRemote();
        }
        if (junqiPanel != null) {
            junqiPanel.refreshRemote();
        }
        if (pokerPanel != null) {
            pokerPanel.refreshRemote();
        }
        if (mahjongPanel != null) {
            mahjongPanel.refreshRemote();
        }
        refresh();
    }

    private void leaveRoomQuietly() {
        spectating = false;
        detachRemoteLink();
        if (room != null) {
            try {
                room.close();
            } catch (RuntimeException ignored) {
                // 已经断开
            }
            room = null;
        }
        mySeat = 0;
        if (roomPanel != null) {
            roomPanel.setVisible(false);
            if (roomPanel.getParent() != null) {
                roomPanel.getParent().revalidate();
            }
        }
        if (chatRow != null) {
            chatRow.setVisible(false);
            chatRow.revalidate();
        }
        if (chatPanel != null) {
            chatPanel.clear();
            chatPanel.setInputEnabled(false);
        }
    }

    private void reportRoomError(RoomException ex) {
        String message = switch (ex.reason()) {
            case NOT_FOUND -> t("room.notFound");
            case BAD_PASSWORD -> t("room.badPassword");
            case FULL -> t("room.full");
            case CLOSED -> t("room.closedByHost");
            default -> t("room.connectFail", ex.detail());
        };
        statusLabel.setText(message);
        JOptionPane.showMessageDialog(this, message, t("join.room.title"), JOptionPane.WARNING_MESSAGE);
    }

    /** 网络线程 → 事件线程的桥：所有房间事件都在 EDT 上改界面。 */
    private final class RoomBridge implements MultiplayerSession.Listener {
        @Override
        public void onRemoteMove(String payload) {
            SwingUtilities.invokeLater(() -> {
                if (room == null || canLocalMove()) {
                    return;   // 轮到自己时收到对方消息，说明次序错乱，丢弃
                }
                applyingRemote = true;
                try {
                    applyPayload(payload);
                } finally {
                    applyingRemote = false;
                }
                refresh();
            });
        }

        @Override
        public void onPeersChanged(int connected, int maxSeats) {
            SwingUtilities.invokeLater(() -> {
                if (roomPanel != null && roomPanel.isVisible()) {
                    roomPanel.setPeers(connected, maxSeats,
                            room == null ? 0 : room.spectatorCount(),
                            room == null ? 0 : room.maxSpectators());
                    if (connected > lastPeerCount) {
                        roomPanel.setStatus(t("room.opponentConnected"), false);
                        if (chatPanel != null) {
                            chatPanel.appendSystem(t("room.chatPeerJoined"));
                        }
                    } else if (connected < lastPeerCount) {
                        roomPanel.setStatus(t("room.opponentLeft"), true);
                        if (chatPanel != null) {
                            chatPanel.appendSystem(t("room.chatPeerLeft"));
                        }
                    }
                }
                lastPeerCount = connected;
                // 多桌麻将：新来的入座、走掉的交给 AI，然后按桌重发快照
                if (mahjongMode && mahjongHall != null && room != null) {
                    mahjongHall.syncPlayers(room.playerSeats());
                    publishMahjongHall();
                } else if (mahjongMode && mahjongPanel != null && room != null) {
                    // 客人/观战：桌数随玩家数变化，刷新观战下拉
                    mahjongPanel.setTableCount(Math.max(1, (room.playerCount() + 3) / 4));
                }
            });
        }

        @Override
        public void onAction(int seat, String action) {
            SwingUtilities.invokeLater(() -> {
                if (mahjongMode && mahjongHall != null && room != null) {
                    // 观战只允许换桌/换视角；玩家动作按座位路由到各自的桌
                    if (action.startsWith("watch|")) {
                        String[] parts = action.split("\\|");
                        int table = parts.length > 1 ? parseIntOr(parts[1], 0) : 0;
                        int follow = parts.length > 2 ? parseIntOr(parts[2], -1) : -1;
                        mahjongHall.watch(seat - room.maxSeats(), table, follow);
                    } else if (!"sync".equals(action) && seat < room.maxSeats()) {
                        mahjongHall.applyPlayerAction(seat, action);
                    }
                    publishMahjongHall();
                    return;
                }
                if (room != null && seat >= room.maxSeats()) {
                    // 观战只读：服务端已丢弃其它意图，这里只回复一份当前画面
                    if ("sync".equals(action) && authority != null) {
                        String view = authority.applyRemoteAction("sync");
                        if (view != null && !view.isBlank()) {
                            room.sendStateTo(seat, view);
                        }
                    }
                    return;
                }
                if (authority == null) {
                    return;
                }
                // 房主裁决客人的意图，再把结果广播回去
                String snapshot = authority.applyRemoteAction(action);
                if (snapshot != null && !snapshot.isBlank() && room != null) {
                    room.sendState(snapshot);
                }
                refreshRemoteAuthority();
            });
        }

        @Override
        public void onState(String snapshot) {
            SwingUtilities.invokeLater(() -> {
                if (authority == null) {
                    return;
                }
                authority.applySnapshot(snapshot);
                refreshRemoteAuthority();
            });
        }

        @Override
        public void onChat(int seat, String sessionId, String name, String text) {
            SwingUtilities.invokeLater(() -> {
                if (chatPanel != null) {
                    boolean mine = room != null && sessionId.equals(room.sessionId());
                    chatPanel.append(name, text, mine);
                }
            });
        }

        @Override
        public void onPasswordChanged(String password) {
            SwingUtilities.invokeLater(() -> {
                if (roomPanel != null) {
                    roomPanel.setPassword(password);
                }
            });
        }

        @Override
        public void onClosed(String reason) {
            SwingUtilities.invokeLater(() -> {
                if (room == null) {
                    return;
                }
                if (chatPanel != null) {
                    chatPanel.appendSystem(t("room.chatClosed"));
                }
                leaveRoomQuietly();
                statusLabel.setText(t("room.closedByHost"));
            });
        }
    }

    private static int parseIntOr(String text, int fallback) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** 菜单里的背景音乐开关：立即生效并给出提示（找不到声卡时说明原因）。 */
    private void toggleMusic() {
        MusicController music = MusicController.get();
        boolean on = music.toggle();
        if (musicMenuItem != null) {
            musicMenuItem.setSelected(on);
        }
        if (!on) {
            statusLabel.setText(t("status.musicOff"));
            return;
        }
        music.play(inLobby ? MusicStyle.LOBBY : MusicStyle.GAME);
        statusLabel.setText(t("status.musicOn"));
        Timer probe = new Timer(700, e -> {
            ((Timer) e.getSource()).stop();
            if (!MusicController.get().available()) {
                statusLabel.setText(t("status.musicUnavailable"));
            }
        });
        probe.setRepeats(false);
        probe.start();
    }

    /** 菜单里的音效开关：切换后放一声点击作为即时反馈。 */
    private void toggleSfx() {
        SoundController sound = SoundController.get();
        boolean on = sound.toggle();
        if (sfxMenuItem != null) {
            sfxMenuItem.setSelected(on);
        }
        if (!on) {
            statusLabel.setText(t("status.sfxOff"));
            return;
        }
        sound.play(SoundEffect.CLICK);
        statusLabel.setText(t("status.sfxOn"));
        Timer probe = new Timer(700, e -> {
            ((Timer) e.getSource()).stop();
            if (!SoundController.get().available()) {
                statusLabel.setText(t("status.sfxUnavailable"));
            }
        });
        probe.setRepeats(false);
        probe.start();
    }

    /** 主菜单 → 设置：集中配置常用选项。 */
    /**
     * 构建「AI 思考时限」的五个秒数微调框，回读用的 Map 由调用方传入。
     * <p>抽出来是为了能单测：设置对话框是模态的，靠脚本点「确定」验证接线太脆。</p>
     */
    JPanel buildAiTimeoutControls(java.util.Map<Difficulty, JSpinner> spinners) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        row.setOpaque(false);
        for (Difficulty level : Difficulty.values()) {
            JSpinner spinner = new JSpinner(new SpinnerNumberModel(
                    AiTiming.toSeconds(AiTiming.budgetMs(level)),
                    AiTiming.toSeconds(AiTiming.MIN_MS),
                    AiTiming.toSeconds(AiTiming.MAX_MS), 0.1));
            spinner.setPreferredSize(new Dimension(62, spinner.getPreferredSize().height));
            // 统一按一位小数显示，「4」才不会跟「0.9」并排时显得跳
            spinner.setEditor(new JSpinner.NumberEditor(spinner, "0.0"));
            row.add(new JLabel(level.label()));
            row.add(spinner);
            spinners.put(level, spinner);
        }
        JButton restore = new JButton(t("settings.aiTimeoutReset"));
        restore.setMargin(new Insets(2, 8, 2, 8));
        restore.addActionListener(e -> spinners.forEach((level, spinner) ->
                spinner.setValue(AiTiming.toSeconds(AiTiming.defaultMs(level)))));
        row.add(Box.createHorizontalStrut(6));
        row.add(restore);
        return row;
    }

    /** 把微调框里的秒数存进配置；对下一个 AI 请求立即生效。 */
    void saveAiTimeouts(java.util.Map<Difficulty, JSpinner> spinners) {
        int[] budgets = new int[Difficulty.values().length];
        for (Difficulty level : Difficulty.values()) {
            JSpinner spinner = spinners.get(level);
            if (spinner == null) {
                continue;
            }
            Object value = spinner.getValue();
            budgets[level.ordinal()] = AiTiming.toMillis(((Number) value).doubleValue());
        }
        AiTiming.saveBudgets(budgets);
    }

    private void openSettings() {
        JComboBox<Difficulty> diffBox = new JComboBox<>(Difficulty.values());
        diffBox.setRenderer(labeledRenderer(Difficulty::label));
        diffBox.setSelectedItem(difficulty);
        JComboBox<Boolean> autoBox = new JComboBox<>(new Boolean[]{true, false});
        autoBox.setSelectedItem(autoPlayEnabled);
        autoBox.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value,
                                                                   int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setText(Boolean.TRUE.equals(value) ? t("status.on") : t("status.off"));
                return this;
            }
        });
        JComboBox<Lang> langBox = new JComboBox<>(Lang.values());
        langBox.setSelectedItem(I18n.lang());
        langBox.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value,
                                                                   int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setText(value instanceof Lang lang ? lang.nativeName() : "");
                return this;
            }
        });

        JCheckBox musicBox = new JCheckBox(t("settings.music"), MusicController.get().enabled());
        musicBox.setOpaque(false);
        final JSlider volumeSlider = new JSlider(0, 100, MusicController.get().volume());
        volumeSlider.setMajorTickSpacing(25);
        volumeSlider.setMinorTickSpacing(5);
        volumeSlider.setPaintTicks(true);
        JLabel volumeText = new JLabel(t("settings.volumeValue", volumeSlider.getValue()));
        volumeSlider.addChangeListener(e -> volumeText.setText(t("settings.volumeValue", volumeSlider.getValue())));
        JPanel volumeRow = new JPanel(new BorderLayout(8, 0));
        volumeRow.setOpaque(false);
        volumeRow.add(volumeSlider, BorderLayout.CENTER);
        volumeRow.add(volumeText, BorderLayout.EAST);

        JCheckBox sfxBox = new JCheckBox(t("settings.sfx"), SoundController.get().enabled());
        sfxBox.setOpaque(false);
        final JSlider sfxVolume = new JSlider(0, 100, SoundController.get().volume());
        sfxVolume.setMajorTickSpacing(25);
        sfxVolume.setMinorTickSpacing(5);
        sfxVolume.setPaintTicks(true);
        JLabel sfxVolumeText = new JLabel(t("settings.volumeValue", sfxVolume.getValue()));
        sfxVolume.addChangeListener(e -> sfxVolumeText.setText(t("settings.volumeValue", sfxVolume.getValue())));
        JPanel sfxVolumeRow = new JPanel(new BorderLayout(8, 0));
        sfxVolumeRow.setOpaque(false);
        sfxVolumeRow.add(sfxVolume, BorderLayout.CENTER);
        sfxVolumeRow.add(sfxVolumeText, BorderLayout.EAST);

        JPanel grid = new JPanel(new GridLayout(8, 2, 8, 8));
        grid.add(new JLabel(t("settings.language")));
        grid.add(langBox);
        grid.add(new JLabel(t("settings.difficulty")));
        grid.add(diffBox);
        grid.add(new JLabel(t("settings.autoPlay")));
        grid.add(autoBox);
        grid.add(new JLabel(t("settings.music")));
        grid.add(musicBox);
        grid.add(new JLabel(t("settings.volume")));
        grid.add(volumeRow);
        grid.add(new JLabel(t("settings.sfx")));
        grid.add(sfxBox);
        grid.add(new JLabel(t("settings.sfxVolume")));
        grid.add(sfxVolumeRow);
        grid.add(new JLabel(t("settings.engine")));
        grid.add(new JLabel(t("settings.engineValue", engineManager.name(),
                engineManager.statusText(game.mode()))));

        // 看门狗时限：五个微调框摆在主表格下方，避免把左侧标签列撑宽
        java.util.Map<Difficulty, JSpinner> timeoutSpinners = new java.util.EnumMap<>(Difficulty.class);
        JPanel timeoutBlock = new JPanel(new BorderLayout(0, 4));
        timeoutBlock.setBorder(BorderFactory.createTitledBorder(t("settings.aiTimeout")));
        timeoutBlock.add(buildAiTimeoutControls(timeoutSpinners), BorderLayout.CENTER);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.add(grid, BorderLayout.CENTER);
        center.add(timeoutBlock, BorderLayout.SOUTH);

        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.add(center, BorderLayout.CENTER);
        JLabel hint = new JLabel("<html><i>" + t("settings.languageHint") + "</i></html>");
        hint.setForeground(new Color(112, 100, 88));
        JLabel timeoutHint = new JLabel("<html><i>" + t("settings.aiTimeoutHint") + "</i></html>");
        timeoutHint.setForeground(new Color(112, 100, 88));
        JPanel hints = new JPanel(new GridLayout(2, 1, 0, 2));
        hints.setOpaque(false);
        hints.add(hint);
        hints.add(timeoutHint);
        panel.add(hints, BorderLayout.SOUTH);

        int result = JOptionPane.showConfirmDialog(this, panel, t("settings.title"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        MusicController music = MusicController.get();
        music.setVolume(volumeSlider.getValue());
        if (musicBox.isSelected() != music.enabled()) {
            music.setEnabled(musicBox.isSelected());
        }
        if (music.enabled()) {
            music.play(inLobby ? MusicStyle.LOBBY : MusicStyle.GAME);
        }
        if (musicMenuItem != null) {
            musicMenuItem.setSelected(music.enabled());
        }

        SoundController sound = SoundController.get();
        sound.setVolume(sfxVolume.getValue());
        if (sfxBox.isSelected() != sound.enabled()) {
            sound.setEnabled(sfxBox.isSelected());
        }
        if (sfxMenuItem != null) {
            sfxMenuItem.setSelected(sound.enabled());
        }

        Difficulty selected = (Difficulty) diffBox.getSelectedItem();
        if (selected != null && selected != difficulty) {
            difficulty = selected;
            difficultyCombo.setSelectedItem(selected);
        }
        boolean wantAuto = Boolean.TRUE.equals(autoBox.getSelectedItem());
        if (wantAuto != autoPlayEnabled) {
            toggleAutoPlay();
        }
        // 先落地再谈换语言：换语言会重建窗口并提前 return，
        // 放在后面写就等于「跟语言一起改的时限」白改了。
        saveAiTimeouts(timeoutSpinners);

        Lang selectedLang = (Lang) langBox.getSelectedItem();
        if (selectedLang != null && selectedLang != I18n.lang()) {
            I18n.setLang(selectedLang);
            restartUi();
            return;
        }

        statusLabel.setText(t("status.settingsSaved", difficulty.label(),
                autoPlayEnabled ? t("status.on") : t("status.off")));
        refresh();
    }

    /** 语言切换后重建主窗口：界面文案在构造时生成，重建比逐个控件刷文案更可靠。 */
    private void restartUi() {
        leaveRoomQuietly();
        aiTimer.stop();
        endReturnTimer.stop();
        dispose();
        SwingUtilities.invokeLater(() -> {
            MainFrame next = new MainFrame();
            next.setVisible(true);   // 重建后同样停在大厅，由玩家重新选游戏
        });
    }

    /** 主菜单 → Github：在浏览器中打开项目仓库。 */
    private void openGithub() {
        String url = "https://github.com/";
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                statusLabel.setText(t("status.githubOpened"));
            } else {
                JOptionPane.showMessageDialog(this, t("status.githubUnsupported", url),
                        t("dialog.githubTitle"), JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (IOException | java.net.URISyntaxException e) {
            JOptionPane.showMessageDialog(this, t("status.githubFail", url, e.getMessage()),
                    t("dialog.githubTitle"), JOptionPane.WARNING_MESSAGE);
        }
    }

    // ---------------------------------------------------------------- 对话框

    private void configureKataGo() {
        JTextField exeField = new JTextField("katago", 20);
        JTextField modelField = new JTextField(20);
        JTextField configField = new JTextField(20);
        JPanel panel = new JPanel(new GridLayout(3, 2, 6, 6));
        panel.add(new JLabel(t("settings.kataGoExe")));
        panel.add(exeField);
        panel.add(new JLabel(t("settings.kataGoModel")));
        panel.add(modelField);
        panel.add(new JLabel(t("settings.kataGoConfig")));
        panel.add(configField);
        int result = JOptionPane.showConfirmDialog(this, panel, t("settings.kataGoTitle"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            engineManager.configure(exeField.getText(), modelField.getText(), configField.getText());
            statusLabel.setText(t("status.kataGoConfigured", engineManager.statusText(game.mode())));
            refresh();
        }
    }

    // ---------------------------------------------------------------- 回合读秒

    /** 每秒走一格：最后 5 秒滴答，归零提示超时（不代玩家走子）。 */
    private void tickTurnClock() {
        TurnClock.Event event = turnClock.tick();
        updateClockLabel();
        if (event == TurnClock.Event.TICK) {
            SoundController.get().play(SoundEffect.TICK);
        } else if (event == TurnClock.Event.TIMEOUT) {
            SoundController.get().play(SoundEffect.TIMEOUT);
            turnClockTimer.stop();
        }
    }

    /**
     * 让读秒与棋局状态保持一致：换手就重新计时；轮到 AI、对局结束或在大厅时停表。
     * 只在 {@link #refresh()} 里调用，用「手数+当前执子+状态」判断是否换了一手。
     */
    private void syncTurnClock() {
        if (turnClock == null || turnClockLabel == null) {
            return;
        }
        boolean applicable = !inLobby && isTurnBasedGame() && !isGameOver() && isHumanTurn();
        String signature = turnSignature();
        if (!signature.equals(lastTurnSignature)) {
            lastTurnSignature = signature;
            turnClock.reset();
        }
        if (!applicable) {
            stopTurnClock();
            return;
        }
        if (!turnClock.running()) {
            turnClock.start();
        }
        if (!turnClockTimer.isRunning()) {
            turnClockTimer.start();
        }
        turnClockLabel.setVisible(true);
        updateClockLabel();
    }

    private void stopTurnClock() {
        if (turnClockTimer != null) {
            turnClockTimer.stop();
        }
        if (turnClock != null) {
            turnClock.stop();
        }
        if (turnClockLabel != null) {
            turnClockLabel.setVisible(false);
        }
    }

    private void updateClockLabel() {
        if (turnClockLabel == null || turnClock == null) {
            return;
        }
        if (turnClock.expired() && !turnClock.running()) {
            turnClockLabel.setText(t("clock.timeout"));
            turnClockLabel.setForeground(new Color(178, 54, 38));
            return;
        }
        int seconds = turnClock.remaining();
        turnClockLabel.setText(t("clock.seconds", seconds));
        turnClockLabel.setForeground(seconds <= 5 ? new Color(178, 54, 38) : new Color(96, 84, 70));
    }

    private boolean chessActive() {
        return chessGame != null;
    }

    /** 读秒只用于逐手对弈的棋盘与象棋；扑克按街、飞行棋按掷骰，不适用。 */
    private boolean isTurnBasedGame() {
        if (pokerMode || junqiMode || checkersMode || flightMode || solitaireMode
                || tictactoeMode || mahjongMode) {
            return false;
        }
        return !chessActive() || chessGame != null;
    }

    private boolean isHumanTurn() {
        if (!canLocalMove()) {
            return false;
        }
        return chessActive() ? !chessGame.isAiTurn() : game.allowsHumanMove();
    }

    private boolean isGameOver() {
        if (chessActive()) {
            return chessGame.status() != ChessGame.Status.ONGOING;
        }
        return game.status() != Game.Status.ONGOING;
    }

    private String turnSignature() {
        if (chessActive()) {
            return "c" + chessGame.moveCount() + ":" + chessGame.currentPlayer() + ":" + chessGame.status();
        }
        return "b" + game.moves().size() + ":" + game.currentPlayer() + ":" + game.status();
    }

    private void showEngineStatus() {
        String gpuText;
        if (katagoInstallation.gpu() == null) {
            gpuText = t("status.gpuNone");
        } else {
            gpuText = t("status.gpuLine", katagoInstallation.gpu(),
                    t(katagoInstallation.gpu().powerfulEnough() ? "status.gpuGood" : "status.gpuWeak"));
        }
        String message = t("status.engineBody",
                engineManager.name(), katagoInstallation.backend().label(),
                difficulty.label(), difficulty.visits(),
                engineManager.statusText(game.mode()), gpuText);
        JOptionPane.showMessageDialog(this, message, t("status.engineTitle"), JOptionPane.INFORMATION_MESSAGE);
    }

    /** 全局绑定 F1 打开帮助窗口（在主窗口焦点范围内均生效）。 */
    private void bindF1Help() {
        KeyStroke f1 = KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0);
        JComponent root = (JComponent) getRootPane();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(f1, "showHelp");
        root.getActionMap().put("showHelp", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                showHelp();
            }
        });
    }

    /** 打开 F1 帮助窗口（走法与界面组件说明）。多处复用，避免重复创建。 */
    private void showHelp() {
        // 帮助是模态窗口：先取消待触发的自动返回，关闭后再重新判断，避免弹出双层对话框
        if (endReturnScheduled) {
            endReturnTimer.stop();
            endReturnScheduled = false;
        }
        if (helpDialog == null) {
            helpDialog = new HelpDialog(this);
        }
        helpDialog.setVisible(true);
        refresh();
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this, t("dialog.aboutBody"),
                t("dialog.aboutTitle"), JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * 任何「离开」入口的统一落点：窗口 X、菜单「退出」。
     * <p>还在对局里就先回主菜单——避免一个误触把整局连同房间一起关掉；
     * 已经在大厅里才真正退出程序。</p>
     */
    void requestExit() {
        if (!inLobby) {
            returnToMenu();
            return;
        }
        quitAction.run();
    }

    /** 真正退出的动作；测试可替换成计数，避免把测试 JVM 关掉。 */
    @SuppressWarnings("unused")
    private Runnable quitAction = this::exitApp;

    private void exitApp() {
        if (scoriaAi != null) scoriaAi.close();
        engineManager.close();
        dispose();
        System.exit(0);
    }

    /** 切换专用游戏模式下的工具栏/菜单可用性，避免普通棋类模式选项与专用游戏冲突。 */
    private void setDedicatedMode(boolean dedicated) {
        standardToolbar.setVisible(!dedicated);
        if (playModePanel != null) {
            playModePanel.setVisible(!dedicated);
        }
        if (newGameButton != null) {
            // 专用游戏自带「新对局」；普通棋类的「新游戏」不应在此时把玩家悄悄丢回五子棋棋盘
            newGameButton.setVisible(!dedicated);
        }
        if (newGameMenuItem != null) {
            newGameMenuItem.setEnabled(!dedicated);   // 同时屏蔽 Ctrl+N，避免同样的误切
        }
        if (modeMenuRef != null) modeMenuRef.setEnabled(!dedicated);
        if (gameMenuRef != null) gameMenuRef.setEnabled(!dedicated);
        // 专用游戏不使用棋谱/悔棋等普通棋盘功能
        if (dedicated) {
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
        } else {
            // 回到普通棋盘后恢复可用状态，避免菜单项一直灰着
            undoDeleteButton.setEnabled(game.canUndoDelete());
            undoDeleteMenuItem.setEnabled(game.canUndoDelete());
            passMenuItem.setEnabled(game.mode() == GameMode.TERRITORY);
            scoreMenuItem.setEnabled(game.mode() == GameMode.TERRITORY);
        }
    }

    /** 返回游戏选择主菜单：清理当前对局并重新打开选择器。 */
    private void returnToMenu() {
        leaveRoomQuietly();
        aiTimer.stop();
        goAi.cancel();          // 回大厅时作废在途的 AI 计算，避免它稍后改写棋盘
        chessAiWorker.cancel();
        endReturnTimer.stop();
        endReturnScheduled = false;
        leaveDedicatedChess();
        setDedicatedMode(false);
        showLobby();
    }

    /**
     * 检测当前游戏是否已结束；结束时延迟约 1.8 秒自动返回主菜单（留出看结果的时间）。
     * 未结束则取消尚未触发的返回（例如玩家在结果出现前开了新局）。
     */
    private void checkGameEnd() {
        boolean finished;
        if (tictactoeMode) {
            finished = false;   // 结束弹窗由面板自己负责
        } else if (solitaireMode) {
            // 接龙是单人牌局：通关后停在牌桌上欣赏，不自动弹回菜单
            finished = false;
        } else if (mahjongMode) {
            // 麻将一局结束停在牌桌看结果，玩家点「下一局」继续
            finished = false;
        } else if (flightMode) {
            finished = flightPanel != null && flightPanel.isFinished();
        } else if (checkersMode) {
            finished = checkersPanel != null && checkersPanel.isFinished();
        } else if (junqiMode) {
            finished = junqiPanel != null && junqiPanel.isFinished();
        } else if (pokerMode) {
            // 扑克只在玩家筹码输光时才返回菜单，单局结束不弹回（可继续开新局）
            finished = pokerPanel != null && pokerPanel.isBroke();
        } else if (chessGame != null) {
            finished = chessGame.status() != com.example.gosim.chess.ChessGame.Status.ONGOING;
        } else {
            finished = game.status() != Game.Status.ONGOING;
        }

        if (!finished) {
            if (endReturnScheduled) {
                endReturnTimer.stop();
                endReturnScheduled = false;
            }
            return;
        }
        if (room != null) return; // 联机对局留在房间里看结果，由玩家自己离开
        if (endReturnScheduled) return; // 已排定，避免重复
        endReturnScheduled = true;
        endReturnTimer.restart();
    }

    // ---------------------------------------------------------------- 刷新

    /** 刷新界面，并在游戏结束时自动排定返回主菜单。 */
    private void refresh() {
        refreshCore();
        checkGameEnd();
        syncTurnClock();
    }

    private void refreshCore() {
        // 扑克/军棋/跳棋/飞行棋没有可保存的棋谱；禁用「保存棋谱」，避免误存普通棋盘的旧记录
        if (saveMenuItem != null) {
            saveMenuItem.setEnabled(!(pokerMode || junqiMode || checkersMode || flightMode
                    || solitaireMode || tictactoeMode || mahjongMode));
        }
        if (mahjongMode) {
            if (mahjongSpeedPanel != null) {
                mahjongSpeedPanel.setVisible(true);
                mahjongSpeedPanel.update(mahjongPanel == null ? null : mahjongPanel.game(),
                        mahjongPanel == null ? 0 : mahjongPanel.localSeatForUi());
            }
            infoLabel.setText("<html>" + t("info.mahjong") + "</html>");
            analysisArea.setText(t("info.mahjongAnalysis"));
            clearBars();
            recordArea.setText(t("info.mahjongRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (tictactoeMode) {
            infoLabel.setText("<html>" + (tictactoePanel != null && tictactoePanel.isRemote()
                    ? t("info.tictactoeOnline") : t("info.tictactoe")) + "</html>");
            analysisArea.setText(t("info.tictactoeAnalysis"));
            clearBars();
            recordArea.setText(t("info.tictactoeRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (solitaireMode) {
            infoLabel.setText("<html>" + t("info.solitaire") + "</html>");
            analysisArea.setText(t("info.solitaireAnalysis"));
            clearBars();
            recordArea.setText(t("info.solitaireRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (flightMode) {
            infoLabel.setText("<html>" + t("info.flight") + "</html>");
            analysisArea.setText(t("info.flightAnalysis"));
            clearBars();
            recordArea.setText(t("info.flightRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (checkersMode) {
            infoLabel.setText("<html>" + (checkersPanel != null && checkersPanel.isRemote()
                    ? t("info.checkersOnline") : t("info.checkers")) + "</html>");
            analysisArea.setText(t("info.checkersAnalysis"));
            clearBars();
            recordArea.setText(t("info.checkersRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (junqiMode) {
            infoLabel.setText("<html>" + t("info.junqi") + "</html>");
            analysisArea.setText(t("info.junqiAnalysis"));
            clearBars();
            recordArea.setText(t("info.junqiRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (pokerMode) {
            infoLabel.setText("<html>" + t("info.poker",
                    pokerPanel == null ? "" : t("info.pokerRunning")) + "</html>");
            analysisArea.setText(t("info.pokerAnalysis"));
            clearBars();
            recordArea.setText(t("info.pokerRecord"));
            undoDeleteButton.setEnabled(false);
            undoDeleteMenuItem.setEnabled(false);
            passMenuItem.setEnabled(false);
            scoreMenuItem.setEnabled(false);
            chessInputPanel.setVisible(false);
            return;
        }
        if (chessGame != null) {
            refreshChess();
            return;
        }
        GameMode ruleMode = game.mode();
        PlayMode playMode = game.playMode();
        Stone player = game.currentPlayer();
        String controller = game.isAiTurn() ? "AI" : t("info.controllerPlayer");
        infoLabel.setText("<html>" + t("info.modeLine",
                playMode.label(), engineManager.name(), difficulty.label(),
                player == Stone.BLACK ? t("stone.black") : t("stone.white"), player.symbol(), controller,
                game.status().label(), game.blackCaptures(), game.whiteCaptures(), ruleMode.description()) + "</html>");

        WinRateAnalyzer.AnalysisResult analysis = WinRateAnalyzer.analyze(game);
        blackBar.setValue((int) analysis.blackRate());
        whiteBar.setValue((int) analysis.whiteRate());
        blackBar.setString(t("info.winrate.black", Math.round(analysis.blackRate()) + "%"));
        whiteBar.setString(t("info.winrate.white", Math.round(analysis.whiteRate()) + "%"));
        analysisArea.setText(analysis.detail() + "\n" + analysis.suggestion());
        analysisArea.setCaretPosition(0);

        List<Move> moves = game.moves();
        if (moves.size() < recorder.size()) {
            while (recorder.size() > moves.size()) {
                recorder.undoLast();
            }
        } else {
            List<Integer> captures = game.stepCaptures();
            for (int i = recorder.size(); i < moves.size(); i++) {
                recorder.record(moves.get(i), captures.get(i));
            }
        }
        recordArea.setText(recorder.toText());
        recordArea.setCaretPosition(0);

        undoDeleteButton.setEnabled(game.canUndoDelete());
        undoDeleteMenuItem.setEnabled(game.canUndoDelete());
        passMenuItem.setEnabled(ruleMode == GameMode.TERRITORY);
        scoreMenuItem.setEnabled(ruleMode == GameMode.TERRITORY);

        boardPanel.repaint();

        if (autoPlayEnabled && game.isAiTurn() && !aiTimer.isRunning()) {
            aiTimer.start();
        }
    }

    /** 棋类对局的刷新：信息、胜率（子力评估）、棋谱、AI 计时器。 */
    private void refreshChess() {
        PlayMode playMode = chessGame.playMode();
        com.example.gosim.chess.PieceColor player = chessGame.currentPlayer();
        String controller = chessGame.isAiTurn() ? "AI" : t("info.controllerPlayer");
        infoLabel.setText("<html>" + t("info.chessLine",
                chessGame.variant().label(), chessAi.name(), difficulty.label(),
                player.label(), controller,
                chessGame.checkText().isEmpty() ? chessGame.status().label() : chessGame.checkText(),
                chessGame.moveCount(), chessGame.variant().description()) + "</html>");

        double score = ChessEvaluator.evaluate(chessGame.board(), chessGame.variant());
        double redRate = ChessEvaluator.redWinRate(score);
        blackBar.setValue((int) redRate);
        whiteBar.setValue((int) (100 - redRate));
        blackBar.setString(t("info.winrate.red", String.format("%.1f", redRate) + "%"));
        whiteBar.setString(t("info.winrate.blackSide", String.format("%.1f", 100 - redRate) + "%"));
        String detail = t("info.eval", score >= 0 ? t("piece.RED") : t("piece.BLACK"),
                String.format("%.0f", Math.abs(score)));
        String suggestion = chessGame.checkText().isEmpty()
                ? t("info.chessHint") : chessGame.checkText() + t("info.mustRespond");
        analysisArea.setText(detail + "\n" + suggestion);
        analysisArea.setCaretPosition(0);

        // 同步棋谱：玩家走子也需记录
        while (chessRecorder.size() > chessGame.moveCount()) {
            chessRecorder.undoLast();
        }
        for (int i = chessRecorder.size(); i < chessGame.history().size(); i++) {
            chessRecorder.record(chessGame.history().get(i));
        }
        recordArea.setText(chessRecorder.toText());
        recordArea.setCaretPosition(0);

        // 文字走棋输入框：只有轮到该方且为人类行棋时可用
        boolean ongoing = chessGame.status() == ChessGame.Status.ONGOING;
        boolean humanTurn = ongoing && !chessGame.isAiTurn();
        boolean redTurn = humanTurn && chessGame.currentPlayer() == com.example.gosim.chess.PieceColor.RED;
        boolean blackTurn = humanTurn && chessGame.currentPlayer() == com.example.gosim.chess.PieceColor.BLACK;
        redMoveInput.setEnabled(redTurn);
        blackMoveInput.setEnabled(blackTurn);
        boolean xiangqi = chessGame.variant() == ChessVariant.XIANGQI;
        String redHint = t(xiangqi ? "chessInput.hintRedXiangqi" : "chessInput.hintWhite");
        String blackHint = t(xiangqi ? "chessInput.hintBlackXiangqi" : "chessInput.hintBlackChess");
        redMoveInput.setToolTipText(redTurn ? redHint : t("info.notRedTurn"));
        blackMoveInput.setToolTipText(blackTurn ? blackHint : t("info.notBlackTurn"));

        undoDeleteButton.setEnabled(false);
        undoDeleteMenuItem.setEnabled(false);
        passMenuItem.setEnabled(false);
        scoreMenuItem.setEnabled(false);
        chessBoardPanel.repaint();

        if (autoPlayEnabled && chessGame.isAiTurn() && !aiTimer.isRunning()) {
            aiTimer.start();
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
