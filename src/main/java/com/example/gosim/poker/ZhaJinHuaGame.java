package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * 炸金花完整规则：3 人各 3 张暗牌，多轮下注，可弃牌/跟注/加注/比牌/开牌。
 * 职业惯例：暗注（不看牌）与明注（看牌后加倍）；比牌需支付当前注额；
 * 每局收底注，剩一人或开牌定胜负，赢家得底池。
 */
public final class ZhaJinHuaGame {

    public static final int INITIAL_CHIPS = 1000;
    public static final int ANTE = 5;
    public static final int BASE_BET = 10;   // 暗注基准
    public static final int MAX_BET = 100;   // 单次加注上限

    public enum Phase { BETTING, SHOWDOWN, FINISHED }

    public record Seat(String name, List<Card> cards, int chips, boolean folded, boolean looked) {
        public Seat withChips(int c) { return new Seat(name, cards, c, folded, looked); }
        public Seat withFolded(boolean f) { return new Seat(name, cards, chips, f, looked); }
        public Seat withLooked(boolean l) { return new Seat(name, cards, chips, folded, l); }
    }

    private final List<Seat> seats = new ArrayList<>();
    private Deck deck;
    private Phase phase = Phase.BETTING;
    private int pot;
    private int currentBet = BASE_BET;   // 当前轮注额（暗注基准）
    private int roundBet = BASE_BET;     // 本轮起始注额，用于判断加注
    private int turn = 0;                // 当前行动座位
    private int actedSinceRaise = 0;     // 自上次加注以来的行动人次
    private int roundsWithoutRaise = 0;  // 连续无加注轮数，达上限强制开牌
    private int lastRaiseBy = -1;
    private int winner = -1;
    private String lastAction = "";
    private int round = 0;
    private int[] netChange = new int[3];

    public ZhaJinHuaGame() {
        newRound();
    }

    /** 新一局：洗牌发牌，收底注，重置本局状态（保留筹码）。 */
    public void newRound() {
        deck = new Deck(false).shuffle();
        seats.clear();
        String[] names = {I18n.t("poker.you"), "AI-1", "AI-2"};
        for (int i = 0; i < 3; i++) {
            int chips = savedChips != null ? savedChips[i] : INITIAL_CHIPS;
            seats.add(new Seat(names[i], new ArrayList<>(deck.deal(3)), chips, false, false));
        }
        // 收底注
        for (int i = 0; i < 3; i++) {
            int pay = Math.min(ANTE, seats.get(i).chips());
            seats.set(i, seats.get(i).withChips(seats.get(i).chips() - pay));
            netChange[i] = -pay;
        }
        pot = ANTE * 3;
        currentBet = BASE_BET;
        roundBet = BASE_BET;
        turn = 0;
        actedSinceRaise = 0;
        roundsWithoutRaise = 0;
        lastRaiseBy = -1;
        phase = Phase.BETTING;
        winner = -1;
        lastAction = I18n.t("poker.log.zjh.newRound", ANTE, currentBet);
        round++;
    }

    private int[] savedChips = null;

    /** 保存当前筹码供下一局使用。 */
    private void saveChips() {
        savedChips = new int[3];
        for (int i = 0; i < 3; i++) savedChips[i] = seats.get(i).chips();
    }

    /** 重置全部（含筹码）。 */
    public void resetAll() {
        savedChips = null;
        round = 0;
        newRound();
    }

    /** 当前座位实际应付注额：看牌后明注加倍。 */
    public int betFor(int seatIndex) {
        return seats.get(seatIndex).looked() ? currentBet * 2 : currentBet;
    }

    /** 看牌：之后该座位下注按明注（加倍）。 */
    public String look(int seatIndex) {
        if (phase != Phase.BETTING) return I18n.t("poker.log.zjh.cannotLook");
        seats.set(seatIndex, seats.get(seatIndex).withLooked(true));
        lastAction = I18n.t("poker.log.zjh.look", seats.get(seatIndex).name());
        return lastAction;
    }

    /** 弃牌。 */
    public String fold(int seatIndex) {
        if (phase != Phase.BETTING) return I18n.t("poker.log.zjh.cannotFold");
        if (seatIndex < 0 || seatIndex >= seats.size() || seatIndex != turn) {
            return I18n.t("poker.log.zjh.cannotFold");
        }
        seats.set(seatIndex, seats.get(seatIndex).withFolded(true));
        lastAction = I18n.t("poker.log.zjh.fold", seats.get(seatIndex).name());
        actedSinceRaise++;
        checkLastOne();
        if (phase == Phase.BETTING) advanceTurn();
        return lastAction;
    }

    /** 跟注：付当前注额（明注加倍）。 */
    public String call(int seatIndex) {
        if (phase != Phase.BETTING) return I18n.t("poker.log.zjh.cannotCall");
        if (seatIndex < 0 || seatIndex >= seats.size() || seatIndex != turn) {
            return I18n.t("poker.log.zjh.cannotCall");
        }
        int pay = Math.min(betFor(seatIndex), seats.get(seatIndex).chips());
        seats.set(seatIndex, seats.get(seatIndex).withChips(seats.get(seatIndex).chips() - pay));
        pot += pay;
        netChange[seatIndex] -= pay;
        lastAction = I18n.t(seats.get(seatIndex).looked()
                ? "poker.log.zjh.callVisible" : "poker.log.zjh.callBlind",
                seats.get(seatIndex).name(), pay);
        actedSinceRaise++;
        advanceTurn();
        return lastAction;
    }

    /** 加注：提升当前注额（不超过上限）。 */
    public String raise(int seatIndex, int targetBet) {
        if (phase != Phase.BETTING) return I18n.t("poker.log.zjh.cannotRaise");
        if (seatIndex < 0 || seatIndex >= seats.size() || seatIndex != turn) {
            return I18n.t("poker.log.zjh.cannotRaise");
        }
        if (targetBet <= currentBet) return I18n.t("poker.log.zjh.raiseTooLow", currentBet);
        if (targetBet > MAX_BET) return I18n.t("poker.log.zjh.raiseTooHigh", MAX_BET);
        int pay = Math.min(betFor(seatIndex) + (targetBet - currentBet), seats.get(seatIndex).chips());
        seats.set(seatIndex, seats.get(seatIndex).withChips(seats.get(seatIndex).chips() - pay));
        pot += pay;
        netChange[seatIndex] -= pay;
        currentBet = targetBet;
        roundBet = targetBet;
        actedSinceRaise = 0; // 加注后重新计一轮
        roundsWithoutRaise = 0;
        lastRaiseBy = seatIndex;
        lastAction = I18n.t("poker.log.zjh.raise", seats.get(seatIndex).name(), targetBet, pay);
        advanceTurn();
        return lastAction;
    }

    /** 比牌：seatIndex 挑战 targetIndex，双方各付当前注额，输家出局。 */
    public String compare(int seatIndex, int targetIndex) {
        if (phase != Phase.BETTING) return I18n.t("poker.log.zjh.cannotCompare");
        if (seatIndex < 0 || seatIndex >= seats.size() || seatIndex != turn) {
            return I18n.t("poker.log.zjh.cannotCompare");
        }
        if (targetIndex < 0 || targetIndex >= seats.size() || seatIndex == targetIndex
                || seats.get(targetIndex).folded()) {
            return I18n.t("poker.log.zjh.badCompareTarget");
        }
        int payA = Math.min(betFor(seatIndex), seats.get(seatIndex).chips());
        int payB = Math.min(betFor(targetIndex), seats.get(targetIndex).chips());
        seats.set(seatIndex, seats.get(seatIndex).withChips(seats.get(seatIndex).chips() - payA));
        seats.set(targetIndex, seats.get(targetIndex).withChips(seats.get(targetIndex).chips() - payB));
        pot += payA + payB;
        netChange[seatIndex] -= payA;
        netChange[targetIndex] -= payB;

        ThreeCardEvaluator.Score a = ThreeCardEvaluator.evaluate(seats.get(seatIndex).cards());
        ThreeCardEvaluator.Score b = ThreeCardEvaluator.evaluate(seats.get(targetIndex).cards());
        int loser = a.compareTo(b) >= 0 ? targetIndex : seatIndex;
        seats.set(loser, seats.get(loser).withFolded(true));
        lastAction = I18n.t("poker.log.zjh.compare", seats.get(seatIndex).name(), seats.get(loser).name(),
                loser == targetIndex ? a.describe() : b.describe());
        actedSinceRaise++;
        checkLastOne();
        if (phase == Phase.BETTING) advanceTurn();
        return lastAction;
    }

    /** 只剩一人时结算。 */
    private void checkLastOne() {
        int alive = 0;
        int survivor = -1;
        for (int i = 0; i < seats.size(); i++) {
            if (!seats.get(i).folded()) { alive++; survivor = i; }
        }
        if (alive <= 1 && survivor >= 0) {
            awardPot(survivor, I18n.t("poker.log.zjh.winAllFolded", seats.get(survivor).name()));
        }
    }

    /** 开牌比大小（所有未弃牌者）。 */
    public String showdown() {
        if (phase == Phase.FINISHED) return I18n.t("poker.log.zjh.finished");
        int best = -1;
        ThreeCardEvaluator.Score bestScore = null;
        StringBuilder sb = new StringBuilder(I18n.t("poker.log.zjh.showdown"));
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).folded()) continue;
            ThreeCardEvaluator.Score s = ThreeCardEvaluator.evaluate(seats.get(i).cards());
            sb.append(I18n.t("poker.log.zjh.entry", seats.get(i).name(), s.describe())).append(' ');
            if (bestScore == null || s.compareTo(bestScore) > 0) { best = i; bestScore = s; }
        }
        if (best >= 0) {
            awardPot(best, sb + I18n.t("poker.log.zjh.result",
                    seats.get(best).name(), bestScore.describe()));
        }
        return lastAction;
    }

    /** 把底池给赢家。 */
    private void awardPot(int winnerIndex, String desc) {
        winner = winnerIndex;
        seats.set(winnerIndex, seats.get(winnerIndex).withChips(seats.get(winnerIndex).chips() + pot));
        netChange[winnerIndex] += pot;
        phase = Phase.FINISHED;
        lastAction = desc + I18n.t("poker.log.zjh.winsPot", pot);
        saveChips();
    }

    /** 推进到下一个未弃牌的座位；所有未弃牌者都行动过则开始新一轮。 */
    private void advanceTurn() {
        int alive = 0;
        for (Seat s : seats) if (!s.folded()) alive++;
        if (actedSinceRaise >= alive) {
            // 一轮完成
            if (currentBet >= MAX_BET || roundsWithoutRaise >= 2) {
                // 注额封顶或连续多轮无人加注，自动开牌避免无限跟注
                showdown();
                return;
            }
            actedSinceRaise = 0;
            roundsWithoutRaise++;
            roundBet = currentBet;
            lastAction += I18n.t("poker.log.zjh.newRoundMark");
        }
        // 从当前座位往后找下一个未弃牌者
        for (int step = 1; step <= 3; step++) {
            int candidate = (turn + step) % 3;
            if (!seats.get(candidate).folded()) {
                turn = candidate;
                return;
            }
        }
    }

    /** AI 决策：按牌力决定看牌/加注/跟注/弃牌/比牌。 */
    public String aiAct(int seatIndex) {
        if (phase != Phase.BETTING || seats.get(seatIndex).folded()) return "";
        ThreeCardEvaluator.Score s = ThreeCardEvaluator.evaluate(seats.get(seatIndex).cards());
        int strength = s.category().strength();
        // 强牌看牌（明注吸引跟注）
        if (strength >= 5 && !seats.get(seatIndex).looked()) {
            return look(seatIndex) + I18n.t("poker.log.zjh.chain")
                    + (strength >= 6 ? raise(seatIndex, Math.min(MAX_BET, currentBet + 20)) : call(seatIndex));
        }
        // 豹子/同花顺直接加注
        if (strength >= 6 && currentBet < MAX_BET) {
            return raise(seatIndex, Math.min(MAX_BET, currentBet + 20));
        }
        // 弱牌面对大注弃牌
        if (strength <= 2 && currentBet >= 40) {
            return fold(seatIndex);
        }
        // 中等牌力可尝试比牌
        if (strength >= 4) {
            for (int t = 0; t < 3; t++) {
                if (t != seatIndex && !seats.get(t).folded()) {
                    return compare(seatIndex, t);
                }
            }
        }
        return call(seatIndex);
    }

    public List<Seat> seats() { return List.copyOf(seats); }
    public Seat seat(int i) { return seats.get(i); }
    public Phase phase() { return phase; }
    public int pot() { return pot; }
    public int currentBet() { return currentBet; }
    public int roundBet() { return roundBet; }
    public int turn() { return turn; }
    public int winner() { return winner; }
    public int round() { return round; }
    public int[] netChange() { return netChange.clone(); }
    public String lastAction() { return lastAction; }
    public boolean isPlayerTurn() { return isPlayerTurn(0); }

    /** 指定座位是否轮到他行动（联机时客人是 1 号座位）。 */
    public boolean isPlayerTurn(int seat) {
        return phase == Phase.BETTING && turn == seat && seat < seats.size() && !seats.get(seat).folded();
    }
}
