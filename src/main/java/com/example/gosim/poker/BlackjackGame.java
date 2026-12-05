package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * 21点职业赛制：玩家 vs 庄家，6 副牌靴，筹码下注。
 * 规则：最小/最大注、A 记 1 或 11、要牌/停牌/加倍/分牌/保险/认输；
 * 庄家软 17 停牌（S17）；Blackjack 赔 3:2，保险赔 2:1，认输退一半。
 * 支持分牌产生的多手牌，逐手结算。
 */
public final class BlackjackGame {

    public static final int MIN_BET = 5;
    public static final int MAX_BET = 500;
    public static final int INITIAL_BANKROLL = 1000;
    public static final int DECKS = 6;
    public static final double BLACKJACK_PAYOUT = 1.5;

    public enum Phase { BETTING, PLAYER_TURN, DEALER_TURN, FINISHED }
    public enum Result { WIN, LOSE, PUSH, BLACKJACK_WIN, SURRENDER, NONE }

    /** 一手牌（分牌后每手独立下注与结算）。 */
    public static final class Hand {
        private final List<Card> cards = new ArrayList<>();
        private final int bet;
        private boolean doubled;
        private boolean splitAces;
        private boolean surrendered;
        private Result result = Result.NONE;
        private int payout;

        public Hand(int bet) {
            this.bet = bet;
        }

        public List<Card> cards() { return List.copyOf(cards); }
        public int bet() { return bet; }
        public boolean doubled() { return doubled; }
        public boolean splitAces() { return splitAces; }
        public boolean surrendered() { return surrendered; }
        public Result result() { return result; }
        public int payout() { return payout; }
        public int score() { return BlackjackGame.score(cards); }
        public int size() { return cards.size(); }

        void markDoubled() { doubled = true; }
        void markSplitAces() { splitAces = true; }
        void markSurrendered() { surrendered = true; }
        void setResult(Result r, int payout) { this.result = r; this.payout = payout; }
    }

    private final List<Card> shoe = new ArrayList<>();
    private int shoeIndex;
    private final List<Hand> hands = new ArrayList<>();
    private int activeHand = 0;
    private final List<Card> dealer = new ArrayList<>();
    private Phase phase = Phase.BETTING;
    private int bankroll = INITIAL_BANKROLL;
    private int currentBet = MIN_BET;
    private int insuranceBet = 0;
    private boolean insuranceOffered = false;
    private int round = 0;
    private int lastNetChange = 0;
    private String lastAction = I18n.t("poker.log.bj.placeBetHint");

    public BlackjackGame() {
        buildShoe();
    }

    /** 重新洗 6 副牌靴。 */
    private void buildShoe() {
        shoe.clear();
        for (int d = 0; d < DECKS; d++) {
            for (Suit suit : Suit.values()) {
                if (suit == Suit.JOKER) continue;
                for (Rank rank : Rank.values()) {
                    if (rank.value() > 14) continue;
                    shoe.add(new Card(suit, rank));
                }
            }
        }
        java.util.Collections.shuffle(shoe);
        shoeIndex = 0;
    }

    /** 牌靴余量不足 1 副时重洗。 */
    private Card draw() {
        if (shoeIndex >= shoe.size() - 52) {
            buildShoe();
        }
        return shoe.get(shoeIndex++);
    }

    /** 计算点数：A 作 1 或 11 取不爆的最大值。 */
    public static int score(List<Card> cards) {
        int sum = 0;
        int aces = 0;
        for (Card c : cards) {
            int v = c.rank().value();
            if (v == 14) { aces++; sum += 11; }
            else if (v > 10) sum += 10;
            else sum += v;
        }
        while (sum > 21 && aces > 0) {
            sum -= 10;
            aces--;
        }
        return sum;
    }

    /** 是否软牌（含 A 且按 11 计）。 */
    public static boolean isSoft(List<Card> cards) {
        int sum = 0;
        int aces = 0;
        for (Card c : cards) {
            int v = c.rank().value();
            if (v == 14) { aces++; sum += 11; }
            else if (v > 10) sum += 10;
            else sum += v;
        }
        return aces > 0 && sum <= 21;
    }

    /** 下注并开局。 */
    public String placeBet(int amount) {
        if (phase != Phase.BETTING) return I18n.t("poker.log.bj.cannotBet");
        if (amount < MIN_BET || amount > MAX_BET) {
            return I18n.t("poker.log.bj.betRange", MIN_BET, MAX_BET);
        }
        if (amount > bankroll) return I18n.t("poker.log.bj.notEnoughChips", bankroll);
        currentBet = amount;
        bankroll -= amount;
        hands.clear();
        hands.add(new Hand(amount));
        dealer.clear();
        insuranceBet = 0;
        insuranceOffered = false;
        activeHand = 0;
        round++;
        lastNetChange = -amount;

        // 发牌：玩家、庄家、玩家、庄家
        hands.get(0).cards.add(draw());
        dealer.add(draw());
        hands.get(0).cards.add(draw());
        dealer.add(draw());

        // 庄家明牌 A → 提供保险
        if (dealer.get(0).rank() == Rank.ACE) {
            insuranceOffered = true;
            phase = Phase.PLAYER_TURN;
            lastAction = I18n.t("poker.log.bj.insuranceOffer", amount / 2);
            // 保险前不立即结算玩家 Blackjack，等保险决定后统一处理
            return lastAction;
        }
        checkInitialBlackjack();
        return lastAction;
    }

    /** 检查起手 Blackjack（保险之后调用）。 */
    private void checkInitialBlackjack() {
        Hand h = hands.get(0);
        boolean playerBJ = h.score() == 21 && h.size() == 2;
        boolean dealerBJ = dealerScore() == 21 && dealer.size() == 2;
        if (dealerBJ) {
            settleDealerBlackjack(playerBJ);
        } else if (playerBJ) {
            int payout = currentBet + (int) Math.floor(currentBet * BLACKJACK_PAYOUT);
            bankroll += payout;
            h.setResult(Result.BLACKJACK_WIN, payout);
            lastNetChange += payout;
            phase = Phase.FINISHED;
            lastAction = I18n.t("poker.log.bj.blackjack", payout - currentBet);
        } else {
            phase = Phase.PLAYER_TURN;
            lastAction = I18n.t(canSurrender()
                    ? "poker.log.bj.yourTurnSurrender" : "poker.log.bj.yourTurn");
        }
    }

    /** 买保险（押注一半，赔 2:1）。 */
    public String takeInsurance() {
        if (!insuranceOffered || phase != Phase.PLAYER_TURN) return I18n.t("poker.log.bj.cannotInsure");
        insuranceBet = currentBet / 2;
        bankroll -= insuranceBet;
        lastNetChange -= insuranceBet;
        insuranceOffered = false;
        checkInitialBlackjack();
        return I18n.t("poker.log.bj.insured", insuranceBet, lastAction);
    }

    /** 不买保险。 */
    public String declineInsurance() {
        if (!insuranceOffered || phase != Phase.PLAYER_TURN) return I18n.t("poker.log.bj.noInsurance");
        insuranceOffered = false;
        checkInitialBlackjack();
        return lastAction;
    }

    /** 庄家 Blackjack 时的结算（含保险）。 */
    private void settleDealerBlackjack(boolean playerBJ) {
        Hand h = hands.get(0);
        int payout = 0;
        Result r;
        if (playerBJ) {
            payout = currentBet; // 退还本金
            r = Result.PUSH;
        } else {
            r = Result.LOSE; // 本金已扣
        }
        h.setResult(r, payout);
        bankroll += payout;
        lastNetChange += payout;
        if (insuranceBet > 0) {
            int insPayout = insuranceBet * 3; // 2:1 赔率，含本金
            bankroll += insPayout;
            lastNetChange += insPayout;
            lastAction = I18n.t("poker.log.bj.dealerBlackjack",
                    I18n.t("poker.log.bj.insPayout", insPayout),
                    I18n.t(playerBJ ? "poker.log.bj.bothBlackjack" : "poker.log.bj.dealerWins"));
        } else {
            lastAction = I18n.t("poker.log.bj.dealerBlackjack", "",
                    I18n.t(playerBJ ? "poker.log.bj.bothBlackjack" : "poker.log.bj.dealerWins"));
        }
        phase = Phase.FINISHED;
    }

    /** 要牌。 */
    public String hit() {
        Hand h = hands.get(activeHand);
        if (phase != Phase.PLAYER_TURN || h.surrendered() || h.result() != Result.NONE) return I18n.t("poker.log.bj.cannotHit");
        if (h.splitAces()) return I18n.t("poker.log.bj.splitAcesNoHit");
        Card c = draw();
        h.cards.add(c);
        int s = h.score();
        if (s > 21) {
            h.setResult(Result.LOSE, 0);
            lastAction = I18n.t("poker.log.bj.hitBust", c.display(), s);
            advanceHandOrDealer();
        } else if (s == 21 || h.splitAces()) {
            lastAction = I18n.t("poker.log.bj.hitStand", c.display(), s);
            h.setResult(Result.NONE, 0); // 待庄家比较
            advanceHandOrDealer();
        } else {
            lastAction = I18n.t("poker.log.bj.hit", c.display(), s);
        }
        return lastAction;
    }

    /** 停牌。 */
    public String stand() {
        Hand h = hands.get(activeHand);
        if (phase != Phase.PLAYER_TURN) return I18n.t("poker.log.bj.cannotStand");
        lastAction = I18n.t("poker.log.bj.stand", h.score());
        advanceHandOrDealer();
        return lastAction;
    }

    /** 加倍：下注翻倍，只再拿一张牌。 */
    public String doubleDown() {
        Hand h = hands.get(activeHand);
        if (phase != Phase.PLAYER_TURN) return I18n.t("poker.log.bj.cannotDouble");
        if (h.size() != 2) return I18n.t("poker.log.bj.doubleNeedsTwo");
        if (bankroll < currentBet) return I18n.t("poker.log.bj.doubleNoChips");
        bankroll -= currentBet;
        h.markDoubled();
        lastNetChange -= currentBet;
        Card c = draw();
        h.cards.add(c);
        int s = h.score();
        if (s > 21) {
            h.setResult(Result.LOSE, 0);
            lastAction = I18n.t("poker.log.bj.doubleBust", c.display(), s);
        } else {
            lastAction = I18n.t("poker.log.bj.doubleStand", c.display(), s);
        }
        advanceHandOrDealer();
        return lastAction;
    }

    /** 分牌：两张同点数的牌分成两手，每手追加等额下注。 */
    public String split() {
        Hand h = hands.get(activeHand);
        if (phase != Phase.PLAYER_TURN) return I18n.t("poker.log.bj.cannotSplit");
        if (h.size() != 2) return I18n.t("poker.log.bj.splitNeedsTwo");
        if (h.cards.get(0).rank().value() != h.cards.get(1).rank().value()) return I18n.t("poker.log.bj.splitNeedsSame");
        // 最多四手：少了这道闸，联机端可以反复发 split 把一手牌拆成十几手
        if (hands.size() >= 4) return I18n.t("poker.log.bj.cannotSplit");
        if (bankroll < currentBet) return I18n.t("poker.log.bj.splitNoChips");
        bankroll -= currentBet;
        lastNetChange -= currentBet;

        Card moved = h.cards.remove(1);
        Hand newHand = new Hand(currentBet);
        newHand.cards.add(moved);
        boolean aceSplit = moved.rank() == Rank.ACE;
        if (aceSplit) h.markSplitAces();
        newHand.cards.add(draw());
        if (aceSplit) newHand.markSplitAces();
        h.cards.add(draw());
        hands.add(activeHand + 1, newHand);
        lastAction = I18n.t(aceSplit ? "poker.log.bj.splitAces" : "poker.log.bj.splitDone");
        if (aceSplit) {
            // A 分牌后两手自动停牌，进入庄家回合
            advanceHandOrDealer();
        }
        return lastAction;
    }

    /** 认输：退还一半下注。 */
    public String surrender() {
        Hand h = hands.get(activeHand);
        if (phase != Phase.PLAYER_TURN) return I18n.t("poker.log.bj.cannotSurrender");
        if (h.size() != 2) return I18n.t("poker.log.bj.surrenderNeedsTwo");
        int refund = currentBet / 2;
        bankroll += refund;
        lastNetChange += refund;
        h.markSurrendered();
        h.setResult(Result.SURRENDER, refund);
        lastAction = I18n.t("poker.log.bj.surrender", refund);
        advanceHandOrDealer();
        return lastAction;
    }

    /** 当前手完成后：轮到下一手或庄家。 */
    private void advanceHandOrDealer() {
        // 找下一个未结算的手
        int next = activeHand + 1;
        while (next < hands.size() && hands.get(next).result() != Result.NONE) next++;
        if (next < hands.size()) {
            activeHand = next;
            lastAction += I18n.t("poker.log.bj.nextHand", activeHand + 1);
            return;
        }
        phase = Phase.DEALER_TURN;
        dealerPlay();
    }

    /** 庄家补牌：软 17 停牌（S17），补至 17 点以上。 */
    private void dealerPlay() {
        while (dealerScore() < 17) {
            dealer.add(draw());
        }
        settleAll();
    }

    /** 所有手牌结算。 */
    private void settleAll() {
        int ds = dealerScore();
        boolean dealerBust = ds > 21;
        for (Hand h : hands) {
            if (h.result() != Result.NONE) continue; // 已结算（爆牌/认输）
            int ps = h.score();
            int effectiveBet = h.bet() * (h.doubled() ? 2 : 1);
            Result r;
            int payout;
            if (dealerBust) {
                r = Result.WIN;
                payout = effectiveBet * 2;
            } else if (ps > ds) {
                r = Result.WIN;
                payout = effectiveBet * 2;
            } else if (ps < ds) {
                r = Result.LOSE;
                payout = 0;
            } else {
                r = Result.PUSH;
                payout = effectiveBet;
            }
            h.setResult(r, payout);
            bankroll += payout;
            lastNetChange += payout;
        }
        phase = Phase.FINISHED;
        lastAction += I18n.t("poker.log.bj.dealerResult",
                dealerBust ? I18n.t("poker.log.bj.bust") : I18n.t("poker.log.bj.points", ds),
                summary());
    }

    /** 结算摘要。 */
    private String summary() {
        int wins = 0;
        for (Hand h : hands) {
            if (h.result() == Result.WIN || h.result() == Result.BLACKJACK_WIN) wins++;
        }
        return lastNetChange >= 0
                ? I18n.t("poker.log.bj.summaryWin", lastNetChange, wins, hands.size())
                : I18n.t("poker.log.bj.summaryLose", Math.abs(lastNetChange), wins, hands.size());
    }

    /** 开始新一局（保留筹码与牌靴）。 */
    public String newRound() {
        if (phase != Phase.FINISHED && phase != Phase.BETTING) return I18n.t("poker.log.bj.notFinished");
        hands.clear();
        dealer.clear();
        activeHand = 0;
        insuranceBet = 0;
        insuranceOffered = false;
        phase = Phase.BETTING;
        lastAction = I18n.t("poker.log.bj.placeBet", bankroll);
        return lastAction;
    }

    /** 重置全部（含筹码）。 */
    public void resetAll() {
        bankroll = INITIAL_BANKROLL;
        round = 0;
        buildShoe();
        // 不能走 newRound()：它拒绝在牌局进行中重置，会留下 PLAYER_TURN 的旧状态
        hands.clear();
        dealer.clear();
        activeHand = 0;
        insuranceBet = 0;
        insuranceOffered = false;
        phase = Phase.BETTING;
        lastAction = I18n.t("poker.log.bj.placeBet", bankroll);
    }

    public int dealerScore() { return score(dealer); }
    public List<Card> dealerCards() { return List.copyOf(dealer); }
    public List<Card> dealerVisible() {
        if (phase == Phase.FINISHED || phase == Phase.DEALER_TURN) return List.copyOf(dealer);
        return dealer.isEmpty() ? List.of() : List.of(dealer.get(0));
    }

    public List<Hand> hands() { return List.copyOf(hands); }
    public Hand activeHand() { return hands.isEmpty() ? null : hands.get(activeHand); }
    public int activeHandIndex() { return activeHand; }
    public Phase phase() { return phase; }
    public Result result() { return hands.isEmpty() ? Result.NONE : hands.get(0).result(); }
    public int bankroll() { return bankroll; }
    public int currentBet() { return currentBet; }
    public int insuranceBet() { return insuranceBet; }
    public boolean insuranceOffered() { return insuranceOffered; }
    public int round() { return round; }
    public int lastNetChange() { return lastNetChange; }
    public String lastAction() { return lastAction; }
    public boolean isPlayerTurn() { return phase == Phase.PLAYER_TURN; }
    public boolean isFinished() { return phase == Phase.FINISHED; }

    public boolean canHit() {
        Hand h = hands.isEmpty() ? null : hands.get(activeHand);
        return phase == Phase.PLAYER_TURN && h != null && h.result() == Result.NONE
                && !h.surrendered() && !h.splitAces() && h.score() < 21;
    }

    public boolean canDouble() {
        Hand h = hands.isEmpty() ? null : hands.get(activeHand);
        return phase == Phase.PLAYER_TURN && h != null && h.size() == 2
                && h.result() == Result.NONE && !h.splitAces() && bankroll >= currentBet;
    }

    public boolean canSplit() {
        Hand h = hands.isEmpty() ? null : hands.get(activeHand);
        return phase == Phase.PLAYER_TURN && h != null && h.size() == 2
                && h.result() == Result.NONE && !h.splitAces()
                && h.cards.get(0).rank().value() == h.cards.get(1).rank().value()
                && bankroll >= currentBet && hands.size() < 4;
    }

    public boolean canSurrender() {
        Hand h = hands.isEmpty() ? null : hands.get(activeHand);
        return phase == Phase.PLAYER_TURN && h != null && h.size() == 2
                && h.result() == Result.NONE && !h.splitAces();
    }

    public String resultText() {
        if (phase != Phase.FINISHED) return I18n.t("poker.log.bj.inProgress");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hands.size(); i++) {
            if (i > 0) sb.append(" / ");
            Hand h = hands.get(i);
            String r = switch (h.result()) {
                case WIN -> I18n.t("poker.log.bj.res.win");
                case LOSE -> I18n.t("poker.log.bj.res.lose");
                case PUSH -> I18n.t("poker.log.bj.res.push");
                case BLACKJACK_WIN -> I18n.t("poker.log.bj.res.blackjack");
                case SURRENDER -> I18n.t("poker.log.bj.res.surrender");
                case NONE -> I18n.t("poker.log.bj.res.pending");
            };
            sb.append(I18n.t("poker.log.bj.handResult", i + 1, r));
        }
        return sb.toString();
    }

    public String describe() {
        if (hands.isEmpty()) return I18n.t("poker.log.bj.describeIdle", bankroll);
        StringBuilder sb = new StringBuilder(I18n.t("poker.log.bj.describeChips", bankroll));
        for (int i = 0; i < hands.size(); i++) {
            Hand h = hands.get(i);
            sb.append(" | ").append(I18n.t("poker.log.bj.describeHand", i + 1, h.score()))
                    .append(h.doubled() ? I18n.t("poker.log.bj.doubledSuffix") : "");
        }
        sb.append(" | ").append(I18n.t("poker.log.bj.describeDealer",
                phase == Phase.FINISHED || phase == Phase.DEALER_TURN ? String.valueOf(dealerScore()) : "?"));
        return sb.toString();
    }
}
