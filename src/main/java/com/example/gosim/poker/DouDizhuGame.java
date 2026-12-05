package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 斗地主完整赛制：3 人 54 张牌，叫分定地主与底分，倍数系统（炸弹/王炸/春天），
 * 出牌压制或过，先出完者胜，按 底分×倍数 结算筹码。
 */
public final class DouDizhuGame {

    public static final int INITIAL_CHIPS = 1000;
    public static final int MIN_BID = 1;
    public static final int MAX_BID = 3;

    public enum Phase { BIDDING, PLAYING, FINISHED }

    public record Seat(String name, List<Card> hand, boolean landlord, int chips) {
        public Seat withHand(List<Card> h) { return new Seat(name, h, landlord, chips); }
        public Seat withLandlord(boolean l) { return new Seat(name, hand, l, chips); }
        public Seat withChips(int c) { return new Seat(name, hand, landlord, c); }
    }

    private final List<Seat> seats = new ArrayList<>();
    private Deck deck;
    private List<Card> bottomCards = new ArrayList<>();
    private Phase phase = Phase.BIDDING;
    private int landlord = -1;
    private int turn = 0;
    private int bidTurn = 0;
    private int[] bids = new int[3];
    private int highestBid = 0;
    private int highestBidder = -1;
    private int baseScore = 1;       // 底分（叫分）
    private int multiplier = 1;      // 倍数
    private DouDizhuCombo lastCombo;
    private int lastPlayedBy = -1;
    private int passes = 0;
    private int winner = -1;
    private int[] playedCount = new int[3]; // 各座位出过几手牌（判断春天/反春天）
    private String lastAction = "";
    private int round = 0;
    private int[] savedChips = null;

    public DouDizhuGame() {
        newRound();
    }

    /** 新一局：洗牌发牌，叫分阶段（保留筹码）。 */
    public void newRound() {
        deck = new Deck(true).shuffle();
        seats.clear();
        String[] names = {I18n.t("poker.you"), "AI-1", "AI-2"};
        for (int i = 0; i < 3; i++) {
            List<Card> hand = new ArrayList<>(deck.deal(17));
            hand.sort(Comparator.comparingInt((Card c) -> c.rank().value()).reversed());
            int chips = savedChips != null ? savedChips[i] : INITIAL_CHIPS;
            seats.add(new Seat(names[i], hand, false, chips));
        }
        bottomCards = new ArrayList<>(deck.deal(3));
        phase = Phase.BIDDING;
        landlord = -1;
        bidTurn = 0;
        bids = new int[3];
        highestBid = 0;
        highestBidder = -1;
        baseScore = 1;
        multiplier = 1;
        turn = 0;
        lastCombo = null;
        lastPlayedBy = -1;
        passes = 0;
        winner = -1;
        playedCount = new int[3];
        lastAction = I18n.t("poker.log.ddz.bidPrompt");
        round++;
    }

    /** 重置全部（含筹码）。 */
    public void resetAll() {
        savedChips = null;
        round = 0;
        newRound();
    }

    /** 叫分：0=不叫，1-3 分。 */
    public String bid(int seatIndex, int score) {
        if (phase != Phase.BIDDING || seatIndex != bidTurn) return I18n.t("poker.log.ddz.notBidTurn");
        if (score < 0 || score > MAX_BID) return I18n.t("poker.log.ddz.bidRange");
        if (score != 0 && score <= highestBid) return I18n.t("poker.log.ddz.bidHigher", highestBid);
        bids[seatIndex] = score;
        if (score > highestBid) { highestBid = score; highestBidder = seatIndex; }
        lastAction = I18n.t(score == 0 ? "poker.log.ddz.bidPass" : "poker.log.ddz.bidValue",
                seats.get(seatIndex).name(), score);

        if (highestBid == MAX_BID) {
            return finishBidding(); // 3分直接定地主
        }
        bidTurn++;
        if (bidTurn >= 3) {
            return finishBidding();
        }
        lastAction += I18n.t("poker.log.ddz.nextBidder", seats.get(bidTurn).name());
        return lastAction;
    }

    /** 玩家叫分（兼容旧 API）。 */
    public String playerBid(boolean want) {
        if (phase != Phase.BIDDING) return I18n.t("poker.log.ddz.notBidding");
        return bid(0, want ? Math.max(MIN_BID, highestBid + 1 <= MAX_BID ? highestBid + 1 : MAX_BID) : 0);
    }

    private String finishBidding() {
        if (highestBidder == -1) {
            // 全不叫：简化处理为「0 号强制当地主、底分 1」。
            // 真实规则是流局重发，但那样在单机里会连续重发好几轮，
            // 界面只能干等着，体验比硬定一个地主差。
            highestBidder = 0;
            highestBid = 1;
        }
        landlord = highestBidder;
        baseScore = highestBid;
        multiplier = 1;
        List<Card> lh = new ArrayList<>(seats.get(landlord).hand());
        lh.addAll(bottomCards);
        lh.sort(Comparator.comparingInt((Card c) -> c.rank().value()).reversed());
        seats.set(landlord, seats.get(landlord).withHand(lh).withLandlord(true));
        phase = Phase.PLAYING;
        turn = landlord;
        lastAction += I18n.t("poker.log.ddz.landlord", seats.get(landlord).name(), baseScore);
        return lastAction;
    }

    /** 出牌：按手牌索引。炸弹/王炸自动翻倍。 */
    public String play(int seat, List<Integer> indices) {
        if (phase != Phase.PLAYING || seat != turn) return I18n.t("poker.log.ddz.notPlayTurn");
        if (indices == null || indices.isEmpty()) return I18n.t("poker.log.ddz.badIndex");
        List<Card> chosen = new ArrayList<>();
        List<Integer> used = new ArrayList<>(indices.size());
        for (int idx : indices) {
            // 同一个索引不能出现两次：否则「一对」只由一张牌组成，
            // 手牌却被删掉两张不同的牌，桌面与手牌从此对不上。
            if (idx < 0 || idx >= seats.get(seat).hand().size() || used.contains(idx)) {
                return I18n.t("poker.log.ddz.badIndex");
            }
            used.add(idx);
            chosen.add(seats.get(seat).hand().get(idx));
        }
        DouDizhuCombo combo = DouDizhuCombo.recognize(chosen);
        if (combo == null) return I18n.t("poker.log.ddz.badCombo");
        if (!combo.beats(lastCombo)) return I18n.t("poker.log.ddz.cannotBeat");

        // 倍数：炸弹/王炸 ×2
        if (combo.type() == DouDizhuCombo.Type.BOMB || combo.type() == DouDizhuCombo.Type.ROCKET) {
            multiplier *= 2;
        }
        playedCount[seat]++;

        List<Card> newHand = new ArrayList<>(seats.get(seat).hand());
        indices.stream().sorted(Comparator.reverseOrder())
                .forEach(idx -> newHand.remove(idx.intValue()));
        seats.set(seat, seats.get(seat).withHand(newHand));

        lastCombo = combo;
        lastPlayedBy = seat;
        passes = 0;
        lastAction = I18n.t("poker.log.ddz.play", seats.get(seat).name(), combo)
                + (multiplier > 1 ? I18n.t("poker.log.ddz.multiplier", multiplier) : "");
        if (newHand.isEmpty()) {
            settle(seat);
        } else {
            turn = (turn + 1) % 3;
        }
        return lastAction;
    }

    /** 过牌。两人过后，最后一手出牌者重新出牌。 */
    public String pass(int seat) {
        if (phase != Phase.PLAYING || seat != turn) return I18n.t("poker.log.ddz.notPlayTurn");
        if (lastCombo == null || lastPlayedBy == seat) return I18n.t("poker.log.ddz.mustPlay");
        passes++;
        lastAction = I18n.t("poker.log.ddz.pass", seats.get(seat).name());
        if (passes >= 2) {
            turn = lastPlayedBy;
            lastCombo = null;
            passes = 0;
            lastAction += I18n.t("poker.log.ddz.restart", seats.get(turn).name());
        } else {
            turn = (turn + 1) % 3;
        }
        return lastAction;
    }

    /** 结算：底分×倍数，春天/反春天再翻倍。 */
    private void settle(int winSeat) {
        winner = winSeat;
        int springExtra = 1;
        // 春天：地主出完，两农民一张未出；反春天：农民出完，地主只出过一手
        if (winSeat == landlord) {
            if (playedCount[(landlord + 1) % 3] == 0 && playedCount[(landlord + 2) % 3] == 0) {
                springExtra = 2;
                lastAction += I18n.t("poker.log.ddz.spring");
            }
        } else {
            if (playedCount[landlord] <= 1) {
                springExtra = 2;
                lastAction += I18n.t("poker.log.ddz.antiSpring");
            }
        }
        int per = baseScore * multiplier * springExtra;
        saveChipsBeforeSettle();
        int[] chips = new int[3];
        for (int i = 0; i < 3; i++) chips[i] = seats.get(i).chips();
        if (winSeat == landlord) {
            for (int i = 0; i < 3; i++) if (i != landlord) {
                chips[landlord] += per;
                chips[i] -= per;
            }
        } else {
            // 农民胜：地主付两位农民各 per
            chips[landlord] -= per * 2;
            for (int i = 0; i < 3; i++) if (i != landlord) chips[i] += per;
        }
        for (int i = 0; i < 3; i++) seats.set(i, seats.get(i).withChips(chips[i]));
        savedChips = chips;
        phase = Phase.FINISHED;
        lastAction += I18n.t("poker.log.ddz.settle", seats.get(winSeat).name(),
                I18n.t(winSeat == landlord ? "poker.log.ddz.landlordMark" : "poker.log.ddz.farmerMark"),
                baseScore, multiplier, springExtra, per);
    }

    private void saveChipsBeforeSettle() { }

    /** AI 叫分：按牌力叫 1-3 分。 */
    public int aiBid(int seat) {
        int strength = 0;
        List<Card> h = seats.get(seat).hand();
        for (Card c : h) {
            if (c.rank() == Rank.BIG_JOKER || c.rank() == Rank.SMALL_JOKER) strength += 2;
            if (c.rank() == Rank.ACE) strength += 1;
            if (c.rank() == Rank.TWO) strength += 1;
        }
        for (Rank r : Rank.values()) {
            int cnt = 0;
            for (Card c : h) if (c.rank() == r) cnt++;
            if (cnt == 4) strength += 3;
        }
        int want = strength >= 8 ? 3 : strength >= 5 ? 2 : strength >= 3 ? 1 : 0;
        if (want <= highestBid) return 0;
        return want;
    }

    /** AI 出牌：找能压制的最小牌型，否则过。 */
    public String aiAct(int seat) {
        if (phase != Phase.PLAYING || seat != turn) return "";
        List<Card> hand = seats.get(seat).hand();
        List<List<Integer>> candidates = new ArrayList<>();
        for (int i = 0; i < hand.size(); i++) candidates.add(List.of(i));
        if (hand.size() >= 2) {
            for (int i = 0; i < hand.size() - 1; i++) {
                if (hand.get(i).rank() == hand.get(i + 1).rank()) candidates.add(List.of(i, i + 1));
            }
        }
        candidates.sort(Comparator.comparingInt(idx -> hand.get(idx.get(0)).rank().value()));
        for (List<Integer> idx : candidates) {
            List<Card> chosen = idx.stream().map(hand::get).toList();
            DouDizhuCombo combo = DouDizhuCombo.recognize(chosen);
            if (combo != null && combo.beats(lastCombo)) return play(seat, idx);
        }
        return pass(seat);
    }

    public List<Seat> seats() { return List.copyOf(seats); }
    public Seat seat(int i) { return seats.get(i); }
    public List<Card> bottomCards() { return List.copyOf(bottomCards); }
    public Phase phase() { return phase; }
    public int landlord() { return landlord; }
    public int turn() { return turn; }
    public int bidTurn() { return bidTurn; }
    public int[] bids() { return bids.clone(); }
    public int highestBid() { return highestBid; }
    public int baseScore() { return baseScore; }
    public int multiplier() { return multiplier; }
    public int winner() { return winner; }
    public DouDizhuCombo lastCombo() { return lastCombo; }
    public String lastAction() { return lastAction; }
    public int round() { return round; }
    public boolean isPlayerTurn() {
        return isPlayerTurn(0);
    }

    /** 指定座位是否轮到他行动（联机时客人是 1 号座位）。 */
    public boolean isPlayerTurn(int seat) {
        return (phase == Phase.BIDDING && bidTurn == seat) || (phase == Phase.PLAYING && turn == seat);
    }
}
