package com.example.gosim.poker;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 双人 21 点对决：双方各自一手牌，共用一副牌靴，摊牌比点数。
 * <p>为什么不是「一人玩、一人看」：单人版只有一个玩家对着庄家，
 * 联机时客人没有位置、也没有决策权——那样的「联机」只是看客人在演。
 * 改成双方各拿一手牌、轮流要牌停牌、最后比大小，两边都有决策权，
 * 角色才真正对等。</p>
 * <p>隐藏信息：摊牌前双方都看不到对方的底牌（连点数都看不到）。
 * 这正是要服务端权威的原因——牌靴与发牌都在房主手里，
 * 客人拿到的是「自己的牌 + 对方的暗牌数」，改本地状态也偷看不到。</p>
 * <p>座位：0 号是房主，1 号是客人。每局由座位号小的一方先行动。</p>
 */
public final class BlackjackDuelGame {

    /** 最小下注。 */
    public static final int MIN_BET = 5;
    /** 最大下注。 */
    public static final int MAX_BET = 500;
    /** 起始筹码。 */
    public static final int INITIAL_BANKROLL = 1000;
    /** 牌靴副数。 */
    public static final int DECKS = 6;

    /** 房主座位。 */
    public static final int HOST_SEAT = 0;
    /** 客人座位。 */
    public static final int GUEST_SEAT = 1;

    public enum Phase {
        /** 下注阶段：双方各自下注。 */
        BETTING,
        /** 行动阶段：轮到某一方要牌/停牌。 */
        PLAYER_TURN,
        /** 摊牌结算。 */
        FINISHED
    }

    public enum Result { WIN, LOSE, PUSH, BLACKJACK_WIN, BUST, NONE }

    /** 一个座位的状态。 */
    public static final class Seat {
        final int index;
        int chips = INITIAL_BANKROLL;
        int bet;
        final List<Card> cards = new ArrayList<>();
        boolean stood;
        boolean doubled;
        boolean busted;
        Result result = Result.NONE;
        int payout;

        Seat(int index) {
            this.index = index;
        }

        public int chips() { return chips; }
        public int bet() { return bet; }
        public List<Card> cards() { return List.copyOf(cards); }
        public boolean stood() { return stood; }
        public boolean doubled() { return doubled; }
        public boolean busted() { return busted; }
        public Result result() { return result; }
        public int payout() { return payout; }
        public int score() { return BlackjackGame.score(cards); }
        /** 是否已把牌亮出来（摊牌后双方都亮）。 */
        public boolean revealed() { return result != Result.NONE; }
    }

    private final List<Card> shoe = new ArrayList<>();
    private int shoeIndex;
    private final Seat[] seats = { new Seat(HOST_SEAT), new Seat(GUEST_SEAT) };
    private Phase phase = Phase.BETTING;
    /** 当前轮到谁行动。 */
    private int turn = HOST_SEAT;
    private int round;
    private String lastAction = I18n.t("poker.log.bj.duelStart");

    public BlackjackDuelGame() {
        this(0L, false);
    }

    /**
     * 指定种子开局（测试与复盘用）。
     *
     * @param seed     洗牌种子
     * @param fixedSeed true 时用固定种子，牌序可复现
     */
    public BlackjackDuelGame(long seed, boolean fixedSeed) {
        this.fixedSeed = fixedSeed;
        this.baseSeed = seed;
        buildShoe();
        startRound();
    }

    /** 是否用固定种子（牌序可复现）。 */
    private final boolean fixedSeed;
    /** 本局的洗牌种子。 */
    private final long baseSeed;
    /** 洗牌计数器：每局换牌时用它派生新种子。 */
    private int shuffleCount;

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
        if (fixedSeed) {
            Collections.shuffle(shoe, new java.util.Random(baseSeed + shuffleCount++));
        } else {
            Collections.shuffle(shoe);
        }
        shoeIndex = 0;
    }

    private Card draw() {
        if (shoeIndex >= shoe.size() - 52) {
            buildShoe();
        }
        return shoe.get(shoeIndex++);
    }

    // ---------------------------------------------------------------- 回合流程

    /** 开一局：清空双方手牌与下注。 */
    public String startRound() {
        for (Seat s : seats) {
            s.cards.clear();
            s.bet = 0;
            s.stood = false;
            s.doubled = false;
            s.busted = false;
            s.result = Result.NONE;
            s.payout = 0;
        }
        phase = Phase.BETTING;
        turn = HOST_SEAT;
        round++;
        lastAction = I18n.t("poker.log.bj.duelRound", round);
        return lastAction;
    }

    /** 下注。 */
    public String placeBet(int seatIndex, int amount) {
        Seat seat = seatOf(seatIndex);
        if (phase != Phase.BETTING) {
            return I18n.t("poker.log.bj.cannotBet");
        }
        if (seat.bet > 0) {
            return I18n.t("poker.log.bj.alreadyBet");
        }
        int bet = Math.max(MIN_BET, Math.min(MAX_BET, amount));
        if (seat.chips < bet) {
            return I18n.t("poker.log.bj.notEnoughChips", seat.chips);
        }
        seat.bet = bet;
        seat.chips -= bet;
        // 双方都下完注才发牌：发牌顺序按座位号，牌靴共用
        if (seats[0].bet > 0 && seats[1].bet > 0) {
            deal();
        }
        lastAction = I18n.t("poker.log.bj.duelBet", seatIndex, bet);
        return lastAction;
    }

    /** 双方下注完毕：发牌。 */
    private void deal() {
        for (Seat s : seats) {
            s.cards.add(draw());
            s.cards.add(draw());
        }
        // 座位号小的一方先行动
        turn = HOST_SEAT;
        // 天牌（两张 21）记下来，但先不结算：
        // 对方还能再要一张牌搏 21，真实 21 点也是这个规则。
        // 只有双方都不能再要了（都停牌或都爆牌）才摊牌。
        for (Seat s : seats) {
            if (s.score() == 21) {
                s.stood = true;
            }
        }
        if (seats[0].stood && seats[1].stood) {
            settle();
            return;
        }
        // 天牌方已经停牌，轮到对方行动
        phase = Phase.PLAYER_TURN;
        if (seats[turn].stood) {
            turn = 1 - turn;
        }
        lastAction = I18n.t("poker.log.bj.duelYourTurn", turn);
    }

    /** 要牌。 */
    public String hit(int seatIndex) {
        Seat seat = seatOf(seatIndex);
        if (phase != Phase.PLAYER_TURN || turn != seatIndex || seat.result != Result.NONE || seat.stood) {
            return I18n.t("poker.log.bj.cannotHit");
        }
        Card c = draw();
        seat.cards.add(c);
        int s = seat.score();
        if (s > 21) {
            seat.busted = true;
            seat.result = Result.BUST;
            lastAction = I18n.t("poker.log.bj.hitBust", c.display(), s);
            afterAction(seatIndex);
        } else if (s == 21) {
            seat.stood = true;
            lastAction = I18n.t("poker.log.bj.hitStand", c.display(), s);
            afterAction(seatIndex);
        } else {
            lastAction = I18n.t("poker.log.bj.hit", c.display(), s);
        }
        return lastAction;
    }

    /** 停牌。 */
    public String stand(int seatIndex) {
        Seat seat = seatOf(seatIndex);
        if (phase != Phase.PLAYER_TURN || turn != seatIndex || seat.result != Result.NONE) {
            return I18n.t("poker.log.bj.cannotStand");
        }
        seat.stood = true;
        lastAction = I18n.t("poker.log.bj.stand", seat.score());
        afterAction(seatIndex);
        return lastAction;
    }

    /** 加倍：下注翻倍，只再拿一张牌。 */
    public String doubleDown(int seatIndex) {
        Seat seat = seatOf(seatIndex);
        if (phase != Phase.PLAYER_TURN || turn != seatIndex || seat.result != Result.NONE || seat.stood) {
            return I18n.t("poker.log.bj.cannotDouble");
        }
        if (seat.cards.size() != 2) {
            return I18n.t("poker.log.bj.doubleNeedsTwo");
        }
        if (seat.chips < seat.bet) {
            return I18n.t("poker.log.bj.doubleNoChips");
        }
        seat.chips -= seat.bet;
        seat.bet *= 2;
        seat.doubled = true;
        Card c = draw();
        seat.cards.add(c);
        int s = seat.score();
        if (s > 21) {
            seat.busted = true;
            seat.result = Result.BUST;
            lastAction = I18n.t("poker.log.bj.doubleBust", c.display(), s);
        } else {
            seat.stood = true;
            lastAction = I18n.t("poker.log.bj.doubleStand", c.display(), s);
        }
        afterAction(seatIndex);
        return lastAction;
    }

    /**
     * 一方处理完：换人或摊牌。
     *
     * <p>顺序很重要：先看对方是否已经结束（那就摊牌），否则一律把回合交给对方。</p>
     * <p>这里曾经是「自己爆牌就直接 settle() 并 return」，而 settle() 在对方还没停牌时
     * 会自我否决（{@link #canSettle}），于是回合既没交出去也没结算——phase 卡在
     * PLAYER_TURN、turn 停在已经爆牌的座位上，双方按钮都点不动，一局就此僵死。
     * 对家爆牌后自己仍有权把牌走完（也可能一起爆，那就是平局），所以必须交接。</p>
     */
    private void afterAction(int seatIndex) {
        Seat other = seats[1 - seatIndex];
        if (other.result != Result.NONE || other.stood) {
            // 对方已经结束（爆牌、天牌或停牌）：能摊就摊；
            // 若自己还没结束，settle() 会自我否决，回合仍留在自己手上，可以继续要牌。
            settle();
            return;
        }
        turn = 1 - seatIndex;
        lastAction = I18n.t("poker.log.bj.duelYourTurn", turn);
    }

    /** 摊牌比大小。只有双方都不能再要牌时才结算。 */
    private void settle() {
        Seat a = seats[HOST_SEAT];
        Seat b = seats[GUEST_SEAT];
        if (!canSettle(a, b)) {
            return;
        }
        int pot = a.bet + b.bet;
        phase = Phase.FINISHED;

        // 天牌（两张 21）自动赢；对方若也是天牌则平局
        boolean aNatural = a.cards.size() == 2 && a.score() == 21 && !a.busted;
        boolean bNatural = b.cards.size() == 2 && b.score() == 21 && !b.busted;
        if (aNatural && bNatural) {
            a.result = Result.PUSH;
            b.result = Result.PUSH;
            a.payout = pot / 2;
            b.payout = pot / 2;
        } else if (aNatural) {
            a.result = Result.WIN;
            b.result = Result.LOSE;
            a.payout = pot;
            b.payout = 0;
        } else if (bNatural) {
            b.result = Result.WIN;
            a.result = Result.LOSE;
            b.payout = pot;
            a.payout = 0;
        } else if (a.busted && b.busted) {
            a.result = Result.PUSH;
            b.result = Result.PUSH;
            a.payout = pot / 2;
            b.payout = pot / 2;
        } else if (a.busted) {
            a.result = Result.LOSE;
            b.result = Result.WIN;
            b.payout = pot;
            a.payout = 0;
        } else if (b.busted) {
            b.result = Result.LOSE;
            a.result = Result.WIN;
            a.payout = pot;
            b.payout = 0;
        } else if (a.score() > b.score()) {
            a.result = Result.WIN;
            b.result = Result.LOSE;
            a.payout = pot;
            b.payout = 0;
        } else if (a.score() < b.score()) {
            b.result = Result.WIN;
            a.result = Result.LOSE;
            b.payout = pot;
            a.payout = 0;
        } else {
            a.result = Result.PUSH;
            b.result = Result.PUSH;
            a.payout = pot / 2;
            b.payout = pot / 2;
        }
        a.chips += a.payout;
        b.chips += b.payout;
        lastAction = I18n.t("poker.log.bj.duelResult",
                a.score(), b.score(), a.chips, b.chips);
    }

    /** 双方是否都已结束（停牌或爆牌），可以摊牌。 */
    private static boolean canSettle(Seat a, Seat b) {
        boolean aDone = a.stood || a.busted;
        boolean bDone = b.stood || b.busted;
        return aDone && bDone;
    }

    private Seat seatOf(int index) {
        return seats[index == 0 ? 0 : 1];
    }

    // ---------------------------------------------------------------- 对外接口

    public Seat seat(int index) {
        return seatOf(index);
    }

    public Phase phase() { return phase; }
    public int turn() { return turn; }
    public int round() { return round; }
    public String lastAction() { return lastAction; }
    public boolean isFinished() { return phase == Phase.FINISHED; }

    /** 是否轮到某个座位行动。 */
    public boolean isPlayerTurn(int seatIndex) {
        return phase == Phase.PLAYER_TURN && turn == seatIndex;
    }

    /** 某个座位是否已下注。 */
    public boolean hasBet(int seatIndex) {
        return seatOf(seatIndex).bet > 0;
    }

    /** 摊牌前，对方的牌看不到（连点数都不给）。 */
    public int visibleScore(int viewerSeat, int targetSeat) {
        Seat target = seatOf(targetSeat);
        if (viewerSeat == targetSeat || target.revealed()) {
            return target.score();
        }
        return -1;
    }

    /** 状态描述。 */
    public String describe() {
        StringBuilder sb = new StringBuilder(I18n.t("poker.log.bj.duelDescribe",
                seats[0].chips, seats[1].chips));
        sb.append(" | ").append(I18n.t("poker.log.bj.duelHand0", seats[0].score()));
        sb.append(" | ").append(I18n.t("poker.log.bj.duelHand1", seats[1].score()));
        return sb.toString();
    }
}
