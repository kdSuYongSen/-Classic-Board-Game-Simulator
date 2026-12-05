package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * 德州扑克完整下注：小盲/大盲，四轮下注（翻牌前/翻牌/转牌/河牌），
 * 跟注/加注/全下/弃牌，摊牌按 7 选 5 牌型分池（含全下封顶简化）。
 */
public final class TexasHoldemGame {

    public static final int INITIAL_CHIPS = 1000;
    public static final int SMALL_BLIND = 5;
    public static final int BIG_BLIND = 10;

    public enum Street {
        PRE_FLOP, FLOP, TURN, RIVER, SHOWDOWN;

        /** 街道名称取自 poker.street.* 资源键。 */
        public String label() { return I18n.t("poker.street." + name()); }
    }
    public enum Action { FOLD, CALL, RAISE, ALL_IN, CHECK }

    public record Seat(String name, List<Card> hole, int chips, boolean folded, boolean allIn) {
        public Seat withChips(int c) { return new Seat(name, hole, c, folded, allIn); }
        public Seat withFolded(boolean f) { return new Seat(name, hole, chips, f, allIn); }
        public Seat withAllIn(boolean a) { return new Seat(name, hole, chips, folded, a); }
    }

    public record ShowdownResult(int winner, HandEvaluator.HandScore score, String description) {}

    private final List<Seat> seats = new ArrayList<>();
    private Deck deck;
    private List<Card> community = new ArrayList<>();
    private Street street = Street.PRE_FLOP;
    private int pot;
    private int currentBet = BIG_BLIND;
    private int[] committed = new int[6];  // 本街各座位已下注
    private int[] totalCommitted = new int[6]; // 本局各座位累计投入
    private int dealer = 0;
    private int turn = 0;
    private int lastRaiseBy = -1;
    private int[] savedChips = null;
    private int round = 0;
    private int winner = -1;
    private ShowdownResult result;
    private String lastAction = "";

    public TexasHoldemGame() { this(3); }

    public TexasHoldemGame(int playerCount) {
        if (playerCount < 2 || playerCount > 6) throw new IllegalArgumentException(I18n.t("poker.err.playerCount"));
        newRound(playerCount);
    }

    public void newRound(int playerCount) {
        if (playerCount < 2 || playerCount > 6) playerCount = 3;
        deck = new Deck(false).shuffle();
        seats.clear();
        for (int i = 0; i < playerCount; i++) {
            String name = i == 0 ? I18n.t("poker.you") : "AI-" + i;
            int chips = savedChips != null ? savedChips[i] : INITIAL_CHIPS;
            seats.add(new Seat(name, new ArrayList<>(deck.deal(2)), chips, false, false));
        }
        pot = 0;
        committed = new int[6];
        totalCommitted = new int[6];
        dealer = (dealer + 1) % playerCount;
        street = Street.PRE_FLOP;
        community.clear();
        winner = -1;
        result = null;
        round++;

        // 收盲注：两人桌 dealer 自己就是小盲（否则盲注归属会整个错一位）
        int sb = playerCount == 2 ? dealer : (dealer + 1) % playerCount;
        int bb = playerCount == 2 ? (dealer + 1) % playerCount : (dealer + 2) % playerCount;
        postBlind(sb, SMALL_BLIND, "poker.log.holdem.smallBlind");
        postBlind(bb, BIG_BLIND, "poker.log.holdem.bigBlind");
        currentBet = BIG_BLIND;
        lastRaiseBy = bb;
        // 翻牌前：两人桌小盲（dealer）先行动；三人桌 UTG 在大盲后
        turn = playerCount == 2 ? sb : (dealer + 3) % playerCount;
        lastAction = I18n.t("poker.log.holdem.newRound", dealer, seats.get(sb).name(), seats.get(bb).name());
    }

    private void postBlind(int idx, int amount, String label) {
        Seat s = seats.get(idx);
        int pay = Math.min(amount, s.chips());
        seats.set(idx, s.withChips(s.chips() - pay));
        committed[idx] += pay;
        totalCommitted[idx] += pay;
        pot += pay;
        lastAction += " " + I18n.t("poker.log.holdem.blindPost", I18n.t(label), pay);
    }

    public void newRound() { newRound(seats.isEmpty() ? 3 : seats.size()); }

    public void resetAll() {
        savedChips = null;
        dealer = 0;
        round = 0;
        newRound();
    }

    /** 下注动作。 */
    public String act(int seatIndex, Action action, int raiseTo) {
        if (street == Street.SHOWDOWN) return I18n.t("poker.log.holdem.finished");
        if (seatIndex < 0 || seatIndex >= seats.size()) return I18n.t("poker.log.holdem.cannotAct");
        // 只能轮到自己才能行动：联机权威层会把客人发来的动作直接转给引擎，
        // 少这一道校验，一条伪造报文就能连下三注或替别人弃牌。
        if (seatIndex != turn) return I18n.t("poker.log.holdem.cannotAct");
        Seat s = seats.get(seatIndex);
        if (s.folded() || s.allIn()) return I18n.t("poker.log.holdem.cannotAct");
        switch (action) {
            case FOLD -> {
                seats.set(seatIndex, s.withFolded(true));
                lastAction = I18n.t("poker.log.holdem.fold", s.name());
            }
            case CHECK -> {
                if (committed[seatIndex] < currentBet) return I18n.t("poker.log.holdem.cannotCheck");
                lastAction = I18n.t("poker.log.holdem.check", s.name());
            }
            case CALL -> {
                int need = currentBet - committed[seatIndex];
                int pay = Math.min(need, s.chips());
                seats.set(seatIndex, s.withChips(s.chips() - pay));
                committed[seatIndex] += pay;
                totalCommitted[seatIndex] += pay;
                pot += pay;
                boolean allin = seats.get(seatIndex).chips() == 0;
                if (allin) seats.set(seatIndex, seats.get(seatIndex).withAllIn(true));
                lastAction = I18n.t("poker.log.holdem.call", s.name(), pay,
                        allin ? I18n.t("poker.log.holdem.allInMark") : "");
            }
            case RAISE -> {
                int target = Math.max(raiseTo, currentBet + BIG_BLIND);
                int need = target - committed[seatIndex];
                int pay = Math.min(need, s.chips());
                seats.set(seatIndex, s.withChips(s.chips() - pay));
                committed[seatIndex] += pay;
                totalCommitted[seatIndex] += pay;
                pot += pay;
                // 短码跟到不足时只能按实际投入提高注额：否则后面的人要为
                // 一个别人根本没投进去的「目标注额」买单
                currentBet = Math.max(currentBet, committed[seatIndex]);
                lastRaiseBy = seatIndex;
                boolean allin = seats.get(seatIndex).chips() == 0;
                if (allin) seats.set(seatIndex, seats.get(seatIndex).withAllIn(true));
                lastAction = I18n.t("poker.log.holdem.raise", s.name(), target, pay,
                        allin ? I18n.t("poker.log.holdem.allInMark") : "");
            }
            case ALL_IN -> {
                int pay = s.chips();
                seats.set(seatIndex, s.withChips(0).withAllIn(true));
                committed[seatIndex] += pay;
                totalCommitted[seatIndex] += pay;
                pot += pay;
                if (committed[seatIndex] > currentBet) {
                    currentBet = committed[seatIndex];
                    lastRaiseBy = seatIndex;
                }
                lastAction = I18n.t("poker.log.holdem.allIn", s.name(), pay);
            }
        }
        checkHandEnd();
        // 行动后把行动权交给下一位。全下的人自己已经不能再行动，
        // 如果因为他 allIn 就不推进，turn 会永远停在一个行动不了的人身上，
        // 整张桌子都会卡住（AI 自动行动也会空转）。
        if (street != Street.SHOWDOWN) {
            advanceTurn();
        }
        return lastAction;
    }

    /** 检查是否只剩一人（直接获胜）或该进下一街。 */
    private void checkHandEnd() {
        int alive = 0;
        int survivor = -1;
        for (int i = 0; i < seats.size(); i++) {
            if (!seats.get(i).folded()) { alive++; survivor = i; }
        }
        if (alive <= 1 && survivor >= 0) {
            award(survivor, I18n.t("poker.log.holdem.winAllFolded", seats.get(survivor).name()), null);
            return;
        }
        // 本街所有未弃牌且非全下者都已跟平 → 进下一街（由 UI/AI 调 nextStreet）
    }

    /** 是否本街下注完成（所有未弃牌未全下者已跟到 currentBet）。 */
    public boolean bettingComplete() {
        for (int i = 0; i < seats.size(); i++) {
            Seat s = seats.get(i);
            if (s.folded() || s.allIn()) continue;
            if (committed[i] < currentBet) return false;
        }
        // 若最后一个加注者之外无人回应，也需至少一次行动；用 lastRaiseBy 与 turn 判断
        return true;
    }

    /** 推进到下一街（发公共牌）。 */
    public String nextStreet() {
        if (street == Street.SHOWDOWN) return I18n.t("poker.log.holdem.finished");
        switch (street) {
            case PRE_FLOP -> { community.addAll(deck.deal(3)); street = Street.FLOP; }
            case FLOP -> { community.add(deck.dealOne()); street = Street.TURN; }
            case TURN -> { community.add(deck.dealOne()); street = Street.RIVER; }
            case RIVER -> { showdown(); return lastAction; }
            default -> { }
        }
        committed = new int[6]; // 新街重置下注
        currentBet = 0;
        lastRaiseBy = -1;
        turn = firstToAct();
        lastAction = I18n.t("poker.log.holdem.nextStreet", street.label(), join(community));
        return lastAction;
    }

    /** 下一街第一个行动者：dealer 后第一个未弃牌者。 */
    private int firstToAct() {
        for (int step = 1; step <= seats.size(); step++) {
            int c = (dealer + step) % seats.size();
            if (!seats.get(c).folded() && !seats.get(c).allIn()) return c;
        }
        return (dealer + 1) % seats.size();
    }

    /** 其他人都弃牌时，把所有底池给唯一生还者。 */
    private void award(int survivor, String desc, HandEvaluator.HandScore score) {
        int[] chips = new int[seats.size()];
        for (int i = 0; i < seats.size(); i++) chips[i] = seats.get(i).chips();
        chips[survivor] += pot;
        for (int i = 0; i < seats.size(); i++) seats.set(i, seats.get(i).withChips(chips[i]));
        savedChips = chips;
        this.winner = survivor;
        street = Street.SHOWDOWN;
        result = new ShowdownResult(survivor, score, desc + I18n.t("poker.log.holdem.winsPot", pot));
        lastAction = result.description();
    }

    /** 一个边池：金额 + 有资格竞争该池的座位。 */
    public record SidePot(int amount, List<Integer> eligible) { }

    /** 构建主池与边池：按累计投入分层，每层由投入达到该层且未弃牌者竞争。 */
    public List<SidePot> buildPots() {
        List<Integer> levels = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            if (totalCommitted[i] > 0 && !levels.contains(totalCommitted[i])) levels.add(totalCommitted[i]);
        }
        levels.sort(Integer::compareTo);
        List<SidePot> pots = new ArrayList<>();
        int prev = 0;
        for (int level : levels) {
            int amount = 0;
            List<Integer> eligible = new ArrayList<>();
            for (int i = 0; i < seats.size(); i++) {
                int contribution = Math.min(totalCommitted[i], level) - Math.min(totalCommitted[i], prev);
                if (contribution > 0) amount += contribution;
                if (totalCommitted[i] >= level && !seats.get(i).folded()) eligible.add(i);
            }
            if (amount > 0) pots.add(new SidePot(amount, eligible));
            prev = level;
        }
        return pots;
    }

    /** 某座位的摊牌牌型（公共牌不足时回退到底牌启发式）。 */
    private HandEvaluator.HandScore scoreOf(int i) {
        List<Card> seven = new ArrayList<>(seats.get(i).hole());
        seven.addAll(community);
        if (seven.size() >= 5) return HandEvaluator.evaluate7(seven);
        // 摊牌时公共牌应已发齐，这里是兜底
        return HandEvaluator.evaluate7(completeWithDummy(seven));
    }

    /** 兜底：牌不足时补占位牌凑 5 张（不会在正常摊牌触发）。 */
    private List<Card> completeWithDummy(List<Card> cards) {
        List<Card> out = new ArrayList<>(cards);
        for (Suit s : Suit.values()) {
            if (s == Suit.JOKER) continue;
            for (Rank r : Rank.values()) {
                if (r.value() > 14) continue;
                if (out.size() >= 5) return out;
                out.add(new Card(s, r));
            }
        }
        return out;
    }

    /** 摊牌：逐池按牌型分配，平局平分。 */
    public ShowdownResult showdown() {
        List<SidePot> pots = buildPots();
        StringBuilder sb = new StringBuilder(I18n.t("poker.log.holdem.showdown"));
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).folded()) continue;
            sb.append(I18n.t("poker.log.holdem.entry", seats.get(i).name(), scoreOf(i).describe())).append(' ');
        }

        int[] chips = new int[seats.size()];
        for (int i = 0; i < seats.size(); i++) chips[i] = seats.get(i).chips();
        int[] won = new int[seats.size()];
        int mainWinner = -1;
        HandEvaluator.HandScore mainScore = null;
        StringBuilder detail = new StringBuilder();

        for (SidePot pot : pots) {
            if (pot.eligible().isEmpty()) continue; // 无人竞争则池保留（理论上不会发生）
            if (pot.eligible().size() == 1) {
                int w = pot.eligible().get(0);
                chips[w] += pot.amount();
                won[w] += pot.amount();
                if (mainWinner < 0) mainWinner = w;
                detail.append(I18n.t("poker.log.holdem.potSingle", pot.amount(), seats.get(w).name())).append(' ');
                continue;
            }
            // 找该池内最佳牌型
            HandEvaluator.HandScore best = null;
            List<Integer> top = new ArrayList<>();
            for (int i : pot.eligible()) {
                HandEvaluator.HandScore s = scoreOf(i);
                if (best == null || s.compareTo(best) > 0) { best = s; top.clear(); top.add(i); }
                else if (s.compareTo(best) == 0) top.add(i);
            }
            int share = pot.amount() / top.size();
            int remainder = pot.amount() % top.size();
            for (int k = 0; k < top.size(); k++) {
                int w = top.get(k);
                int take = share + (k == 0 ? remainder : 0); // 余数给第一个赢家
                chips[w] += take;
                won[w] += take;
                if (mainWinner < 0) { mainWinner = w; mainScore = best; }
                detail.append(I18n.t("poker.log.holdem.potWin", pot.amount(), seats.get(w).name(),
                        best.describe(), take)).append(' ');
            }
        }
        // 无人跟注的余额（弃牌者超出所有层合计的部分）归最后未弃牌者
        int distributed = 0;
        for (int w : won) distributed += w;
        int leftover = pot - distributed;
        if (leftover > 0 && mainWinner >= 0) {
            chips[mainWinner] += leftover;
            won[mainWinner] += leftover;
        }

        for (int i = 0; i < seats.size(); i++) seats.set(i, seats.get(i).withChips(chips[i]));
        savedChips = chips;
        this.winner = mainWinner;
        street = Street.SHOWDOWN;
        String winners = "";
        for (int i = 0; i < seats.size(); i++) {
            if (won[i] > 0) winners += I18n.t("poker.log.holdem.winnerEntry", seats.get(i).name(), won[i]) + " ";
        }
        result = new ShowdownResult(mainWinner, mainScore,
                sb + I18n.t("poker.log.holdem.showdownResult", detail.toString().trim(), winners.trim()));
        lastAction = result.description();
        return result;
    }

    /** AI 决策：按牌力与当前下注决定。 */
    public String aiAct(int seatIndex) {
        if (street == Street.SHOWDOWN || seats.get(seatIndex).folded() || seats.get(seatIndex).allIn()) return "";
        List<Card> seven = new ArrayList<>(seats.get(seatIndex).hole());
        seven.addAll(community);
        // 公共牌不足时（翻牌前）用底牌启发式，不调用需5张的 evaluate7
        int cat;
        if (seven.size() >= 5) {
            cat = HandEvaluator.evaluate7(seven).category().strength();
        } else {
            int maxRank = seats.get(seatIndex).hole().stream()
                    .mapToInt(c -> c.rank().value()).max().orElse(0);
            boolean pair = seats.get(seatIndex).hole().size() == 2
                    && seats.get(seatIndex).hole().get(0).rank() == seats.get(seatIndex).hole().get(1).rank();
            cat = pair ? 3 : maxRank >= 12 ? 2 : 1;
        }
        int need = currentBet - committed[seatIndex];
        if (cat <= 2 && need > 60) return act(seatIndex, Action.FOLD, 0);
        if (cat >= 7) return act(seatIndex, Action.ALL_IN, 0);
        if (cat >= 5 && currentBet < 200) return act(seatIndex, Action.RAISE, currentBet + 20);
        if (need == 0) return act(seatIndex, Action.CHECK, 0);
        return act(seatIndex, Action.CALL, 0);
    }

    public void advanceTurn() {
        if (street == Street.SHOWDOWN) return;
        for (int step = 1; step <= seats.size(); step++) {
            int c = (turn + step) % seats.size();
            if (!seats.get(c).folded() && !seats.get(c).allIn()) { turn = c; return; }
        }
    }

    public List<Seat> seats() { return List.copyOf(seats); }
    public Seat seat(int i) { return seats.get(i); }
    public List<Card> community() { return List.copyOf(community); }
    public Street street() { return street; }
    public int pot() { return pot; }
    public int currentBet() { return currentBet; }
    public int committed(int i) { return committed[i]; }
    public int dealer() { return dealer; }
    public int turn() { return turn; }
    public int winner() { return winner; }
    public ShowdownResult result() { return result; }
    public int round() { return round; }
    public String lastAction() { return lastAction; }
    public boolean isPlayerTurn() {
        return isPlayerTurn(0);
    }

    /** 指定座位是否轮到他行动（联机时客人是 1 号座位）。 */
    public boolean isPlayerTurn(int seat) {
        return street != Street.SHOWDOWN && turn == seat && seat < seats.size()
                && !seats.get(seat).folded() && !seats.get(seat).allIn();
    }

    private static String join(List<Card> cards) {
        return cards.stream().map(Card::display).reduce("", (a, b) -> a + b);
    }
}
