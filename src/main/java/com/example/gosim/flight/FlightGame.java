package com.example.gosim.flight;

import com.example.gosim.i18n.I18n;
import java.util.*;

/**
 * 飞行棋（标准简化版）：四方各 4 机。
 * progress: -1=基地, 0..51=环形航线(52格), 52..57=终点通道(6格), 57=到达终点。
 * 掷 6 可起飞一架或再掷一次；落在同色跳跃格(progress%4==0)额外前进 4 格；
 * 落在对方飞机所在环形格将其撞回基地；须精确走到 57 才算到达。
 * 先让 4 机全部到达终点者胜。
 */
public final class FlightGame {

    public static final int PLANES_PER_COLOR = 4;
    public static final int RING = 52;
    public static final int HOME_ENTER = 52;   // 进入终点通道的步数
    public static final int FINISH = 57;       // 终点

    /** 一架飞机。 */
    public static final class Plane {
        private final FlightColor color;
        private final int index;
        private int progress = -1;
        Plane(FlightColor color, int index) { this.color = color; this.index = index; }
        public FlightColor color() { return color; }
        public int index() { return index; }
        public int progress() { return progress; }
        void setProgress(int p) { progress = p; }
        public boolean inBase() { return progress < 0; }
        public boolean finished() { return progress >= FINISH; }
        public boolean flying() { return progress >= 0 && progress < HOME_ENTER; }
        public boolean inHome() { return progress >= HOME_ENTER && progress < FINISH; }
    }

    private final Map<FlightColor, Plane[]> planes = new EnumMap<>(FlightColor.class);
    private FlightColor current = FlightColor.RED;
    private FlightColor winner = null;
    private int dice = 0;
    /** 累计掷骰次数：界面据此判断这一手有没有掷骰，好放掷骰音。 */
    private int rollCount = 0;
    private int round = 0;
    private boolean rolledSix = false; // 掷6后可再掷
    private String lastAction = I18n.t("flight.log.start", current.label());
    private final Random rnd;
    /** 参与对局的颜色：单机四方，联机只留两方（其余颜色整局不参与）。 */
    private List<FlightColor> activeColors = new ArrayList<>(List.of(FlightColor.values()));

    public FlightGame(long seed) {
        this.rnd = new Random(seed);
        for (FlightColor c : FlightColor.values()) {
            Plane[] arr = new Plane[PLANES_PER_COLOR];
            for (int i = 0; i < PLANES_PER_COLOR; i++) arr[i] = new Plane(c, i);
            planes.put(c, arr);
        }
    }

    public FlightGame() { this(System.currentTimeMillis()); }

    public void reset() {
        for (FlightColor c : FlightColor.values()) {
            for (Plane p : planes.get(c)) p.setProgress(-1);
        }
        current = FlightColor.RED;
        winner = null;
        dice = 0;
        round = 0;
        rolledSix = false;
        lastAction = I18n.t("flight.log.newGame", current.label());
    }

    /**
     * 设定参与对局的颜色（联机双人：房主红、客人蓝）。
     * <p>其余颜色的飞机停在基地不参与，也不会轮到它们。</p>
     */
    public void setActiveColors(FlightColor... colors) {
        activeColors = new ArrayList<>(List.of(colors));
    }

    /** 当前参与对局的颜色。 */
    public List<FlightColor> activeColors() {
        return List.copyOf(activeColors);
    }

    /** 下一个该行动的颜色（跳过不参与的颜色）。 */
    private FlightColor nextActive(FlightColor from) {
        if (activeColors.size() < 2) {
            return from;
        }
        int index = activeColors.indexOf(from);
        if (index < 0) {
            return activeColors.get(0);
        }
        return activeColors.get((index + 1) % activeColors.size());
    }

    public Plane plane(FlightColor color, int index) { return planes.get(color)[index]; }
    public Plane[] planes(FlightColor color) { return planes.get(color).clone(); }
    public FlightColor current() { return current; }
    public FlightColor winner() { return winner; }
    public int dice() { return dice; }
    public int round() { return round; }
    public String lastAction() { return lastAction; }
    public boolean isFinished() { return winner != null; }
    public boolean canRollAgain() { return rolledSix; }

    /** 掷骰。 */
    public int rollCount() {
        return rollCount;
    }

    public int roll() {
        if (winner != null || dice != 0) return 0;
        dice = 1 + rnd.nextInt(6);
        rolledSix = (dice == 6);
        rollCount++;
        lastAction = rollText(dice);
        passIfStuck();
        return dice;
    }

    /** 掷出指定点数（测试/确定性用）。 */
    public int roll(int value) {
        if (winner != null || dice != 0 || value < 1 || value > 6) return 0;
        dice = value;
        rolledSix = (value == 6);
        rollCount++;
        lastAction = rollText(dice);
        passIfStuck();
        return dice;
    }

    /**
     * 掷完骰子若一架飞机都动不了，直接轮空。
     * <p>没有这一步，玩家会卡在「点数已掷出、但没有任何可点的目标」的死局里；
     * 以前界面靠「允许重复掷骰」掩盖了它，代价是玩家可以一直重掷到想要的点数。</p>
     */
    private void passIfStuck() {
        if (winner != null) {
            return;
        }
        for (Plane p : planes.get(current)) {
            if (canMove(p)) {
                return;
            }
        }
        lastAction += I18n.t("flight.log.stuck");
        endTurn();
    }

    private String rollText(int value) {
        return I18n.t(value == 6 ? "flight.log.rollSix" : "flight.log.roll", current.label(), value);
    }

    /** 环形绝对格编号（0-51），仅飞行中有效。 */
    public int ringCell(Plane p) {
        if (!p.flying()) return -1;
        return (p.color().startOffset() + p.progress()) % RING;
    }

    /** 该飞机能否移动（基于当前骰点）。 */
    public boolean canMove(Plane p) {
        if (winner != null || p.color() != current || dice == 0) return false;
        if (p.finished()) return false;
        if (p.inBase()) return dice == 6; // 只有6点能起飞
        int next = p.progress() + dice;
        return next <= FINISH; // 必须精确入终点
    }

    /** 移动一架飞机。返回是否成功。 */
    public boolean move(Plane p) {
        if (!canMove(p)) return false;
        StringBuilder act;
        if (p.inBase()) {
            p.setProgress(0); // 起飞到起点
            act = new StringBuilder(I18n.t("flight.log.takeoff", current.label(), p.index() + 1));
        } else {
            int from = p.progress();
            p.setProgress(from + dice);
            act = new StringBuilder(I18n.t("flight.log.move", current.label(), p.index() + 1, dice));
            // 同色跳跃格：飞行中落在 progress%4==0 的格，额外前进4格（但不越过终点）
            if (p.flying() && p.progress() % 4 == 0 && p.progress() + 4 <= FINISH) {
                p.setProgress(p.progress() + 4);
                act.append(I18n.t("flight.log.jump"));
            }
            // 撞子：飞行中落到对方飞行中的飞机所在环形格
            if (p.flying()) {
                int cell = ringCell(p);
                for (FlightColor c : FlightColor.values()) {
                    if (c == current) continue;
                    for (Plane op : planes.get(c)) {
                        if (op.flying() && ringCell(op) == cell) {
                            op.setProgress(-1);
                            act.append(I18n.t("flight.log.bumped", c.label()));
                        }
                    }
                }
            }
            if (p.progress() == FINISH) act.append(I18n.t("flight.log.finish"));
        }
        lastAction = act.toString();
        dice = 0;
        boolean again = rolledSix;
        rolledSix = false;
        if (checkWin(p.color())) {
            winner = p.color();
            lastAction += I18n.t("flight.log.win", p.color().label());
        } else if (!again) {
            advanceTurn();
        }
        return true;
    }

    /** 掷6后选择不再掷/无子可动，手动换手。 */
    public void endTurn() {
        if (winner != null) return;
        dice = 0;
        rolledSix = false;
        advanceTurn();
    }

    private void advanceTurn() {
        current = nextActive(current);
        if (!activeColors.isEmpty() && current == activeColors.get(0)) round++;
        lastAction += I18n.t("flight.log.nextTurn", current.label());
    }

    /** 某方4机是否全到达。 */
    private boolean checkWin(FlightColor color) {
        for (Plane p : planes.get(color)) {
            if (!p.finished()) return false;
        }
        return true;
    }

    /** 某方已到达终点的飞机数。 */
    public int finishedCount(FlightColor color) {
        int n = 0;
        for (Plane p : planes.get(color)) if (p.finished()) n++;
        return n;
    }

    /** AI 行动：掷骰并选择最优飞机移动。 */
    public boolean aiAct() {
        if (winner != null) return false;
        if (roll() == 0) {
            return true;   // 已掷未走或已自动轮空，不能再掷第二次
        }
        List<Plane> movable = new ArrayList<>();
        for (Plane p : planes.get(current)) if (canMove(p)) movable.add(p);
        if (movable.isEmpty()) {
            // 兜底：理论上 roll() 里的 passIfStuck 已经处理，这里防御性换手
            endTurn();
            return true;
        }
        // 评估：优先撞子 > 到达终点 > 踩跳跃格 > 起飞 > 前进最多
        movable.sort((a, b) -> Integer.compare(score(b), score(a)));
        return move(movable.get(0));
    }

    private int score(Plane p) {
        if (p.inBase()) return 10; // 起飞优先
        int s = 0;
        int next = p.progress() + dice;
        if (next == FINISH) s += 100;                       // 到达终点
        if (next < FINISH && next % 4 == 0) s += 30;        // 踩跳跃格
        // 撞子检测
        if (next < HOME_ENTER) {
            int cell = (p.color().startOffset() + next) % RING;
            for (FlightColor c : FlightColor.values()) {
                if (c == p.color()) continue;
                for (Plane op : planes.get(c)) {
                    if (op.flying() && ringCell(op) == cell) s += 50;
                }
            }
        }
        s += next - p.progress();
        return s;
    }
}
