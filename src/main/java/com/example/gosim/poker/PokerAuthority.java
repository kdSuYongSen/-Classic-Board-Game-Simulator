package com.example.gosim.poker;

import com.example.gosim.net.Authority;
import com.example.gosim.net.StateCodec;

import java.util.List;

/**
 * 扑克的服务端权威实现：发牌、下注、底牌都在房主这边，客人只能表达意图。
 * <p>隐藏信息按<b>观众视角</b>裁剪后才广播：客人只能拿到自己的底牌，
 * 对手的底牌根本不过网（否则客人改一下本地状态就能偷看）。</p>
 * <p>座位：0 号是房主，1 号是客人，2 号由房主代管的 AI 行动。</p>
 * <p>动作协议（按玩法不同）：
 * {@code look}、{@code call}、{@code raise|金额}、{@code fold}、{@code compare|座位}、{@code show}、
 * {@code bid|分数}、{@code pass}、{@code play|牌号,牌号,...}。</p>
 */
public final class PokerAuthority extends Authority {

    /** 客人座位。 */
    public static final int GUEST_SEAT = 1;
    /** 房主座位。 */
    public static final int HOST_SEAT = 0;
    /** 由房主代管的 AI 座位。 */
    public static final int AI_SEAT = 2;

    private final PokerVariant variant;
    private final boolean hostSide;
    private final int mySeat;

    private BlackjackGame blackjack;
    private ZhaJinHuaGame zjh;
    private DouDizhuGame ddz;
    private TexasHoldemGame holdem;

    /**
     * @param hostSide 是否房主（权威）
     * @param variant  玩法
     */
    public PokerAuthority(boolean hostSide, PokerVariant variant) {
        this.hostSide = hostSide;
        this.variant = variant;
        this.mySeat = hostSide ? HOST_SEAT : GUEST_SEAT;
        switch (variant) {
            case BLACKJACK -> blackjack = new BlackjackGame();
            case ZHAJINHUA -> zjh = new ZhaJinHuaGame();
            case DOUDIZHU -> ddz = new DouDizhuGame();
            case TEXAS_HOLDEM -> holdem = new TexasHoldemGame(3);
        }
    }

    public PokerVariant variant() {
        return variant;
    }

    /** 本地座位号（0 房主 / 1 客人）。 */
    public int mySeat() {
        return mySeat;
    }

    public BlackjackGame blackjack() {
        return blackjack;
    }

    public ZhaJinHuaGame zjh() {
        return zjh;
    }

    public DouDizhuGame ddz() {
        return ddz;
    }

    public TexasHoldemGame holdem() {
        return holdem;
    }

    @Override
    public String gameKey() {
        return "poker|" + variant.name();
    }

    @Override
    public void perform(String action) {
        if (hostSide) {
            applyLocal(action, HOST_SEAT);
            advanceAi();
            broadcast(snapshotFor(GUEST_SEAT));
        } else {
            send(action);
        }
    }

    @Override
    public String applyRemoteAction(String action) {
        // 房主代客人执行
        applyLocal(action, GUEST_SEAT);
        advanceAi();
        return snapshotFor(GUEST_SEAT);
    }

    /**
     * 让 AI 座位行动，直到轮到人。
     * <p>AI 跑在房主这边：客人既不能替 AI 出牌，也改不了 AI 的结果。</p>
     */
    private void advanceAi() {
        int guard = 0;
        switch (variant) {
            case ZHAJINHUA -> {
                while (zjh.phase() == ZhaJinHuaGame.Phase.BETTING
                        && zjh.turn() == AI_SEAT && guard++ < 20) {
                    zjh.aiAct(AI_SEAT);
                }
            }
            case DOUDIZHU -> {
                while (ddz.phase() == DouDizhuGame.Phase.BIDDING
                        && ddz.bidTurn() == AI_SEAT && guard++ < 6) {
                    ddz.bid(AI_SEAT, ddz.aiBid(AI_SEAT));
                }
                guard = 0;
                while (ddz.phase() == DouDizhuGame.Phase.PLAYING
                        && ddz.turn() == AI_SEAT && guard++ < 20) {
                    ddz.aiAct(AI_SEAT);
                }
            }
            case TEXAS_HOLDEM -> {
                while (holdem.turn() == AI_SEAT && !holdem.bettingComplete()
                        && holdem.street() != TexasHoldemGame.Street.SHOWDOWN && guard++ < 12) {
                    holdem.aiAct(AI_SEAT);
                }
            }
            case BLACKJACK -> {
                // 21 点的庄家由引擎自己处理
            }
        }
    }

    @Override
    public void applySnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        String text = StateCodec.fromTransport(snapshot);
        switch (variant) {
            case BLACKJACK -> StateCodec.decode(text, blackjack);
            case ZHAJINHUA -> StateCodec.decode(text, zjh);
            case DOUDIZHU -> StateCodec.decode(text, ddz);
            case TEXAS_HOLDEM -> StateCodec.decode(text, holdem);
        }
    }

    /** 按座位视角生成快照：别人的底牌被换成空集合。 */
    private String snapshotFor(int seat) {
        String full = StateCodec.encode(current());
        Object view = StateCodec.parse(full, currentType(),
                (path, value) -> redact(path, value, seat));
        return StateCodec.toTransport(StateCodec.encode(view));
    }

    private Object current() {
        return switch (variant) {
            case BLACKJACK -> blackjack;
            case ZHAJINHUA -> zjh;
            case DOUDIZHU -> ddz;
            case TEXAS_HOLDEM -> holdem;
        };
    }

    private Class<?> currentType() {
        return switch (variant) {
            case BLACKJACK -> BlackjackGame.class;
            case ZHAJINHUA -> ZhaJinHuaGame.class;
            case DOUDIZHU -> DouDizhuGame.class;
            case TEXAS_HOLDEM -> TexasHoldemGame.class;
        };
    }

    /**
     * 抹掉不属于该座位的底牌，以及<b>尚未发出的牌堆</b>。
     * <p>炸金花：{@code seats[i].cards}；斗地主：{@code seats[i].hand}；
     * 德州扑克：{@code seats[i].hole}。</p>
     * <p>牌堆（{@code deck.cards}）与斗地主底牌（{@code bottomCards}）同样不能过网：
     * 客人一旦看到未发的牌，就能算出「下一张会发什么」，暗牌保护就形同虚设。
     * 斗地主底牌在定地主后本来就公开，所以只在地主未定（叫牌阶段）时抹掉。</p>
     */
    private Object redact(String path, Object value, int seat) {
        // 牌堆：整叠抹掉。客人永远不需要它——发牌由房主裁决。
        if (path.endsWith("deck.cards")) {
            return List.of();
        }
        // 斗地主底牌：叫牌阶段保密，定地主后公开
        if (path.equals("bottomCards") && currentLandlordUndecided()) {
            return List.of();
        }
        if (!(value instanceof List<?>)) {
            return value;
        }
        // 命中「某个座位的底牌」时替换成空集合；其余列表原样保留
        int owner = seatOfCardPath(path);
        if (owner >= 0 && owner != seat) {
            return List.of();
        }
        return value;
    }

    /** 斗地主是否还在叫牌阶段（地主未定，底牌保密）。 */
    private boolean currentLandlordUndecided() {
        return variant == com.example.gosim.poker.PokerVariant.DOUDIZHU
                && ddz != null && ddz.landlord() < 0;
    }

    /** 从路径里解析出这是第几个座位的底牌；不是底牌返回 -1。 */
    private static int seatOfCardPath(String path) {
        int at = path.indexOf("seats[");
        if (at < 0) {
            return -1;
        }
        int end = path.indexOf(']', at);
        if (end < 0) {
            return -1;
        }
        try {
            return Integer.parseInt(path.substring(at + "seats[".length(), end));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** 本地执行一个动作（seat 是行动方座位）。 */
    private void applyLocal(String action, int seat) {
        if (action == null || action.isBlank()) {
            return;
        }
        String[] parts = action.split("\\|");
        try {
            switch (variant) {
                case BLACKJACK -> applyBlackjack(parts);
                case ZHAJINHUA -> applyZhaJinHua(parts, seat);
                case DOUDIZHU -> applyDouDizhu(parts, seat);
                case TEXAS_HOLDEM -> applyTexasHoldem(parts, seat);
            }
        } catch (NumberFormatException ignored) {
            // 动作格式不对就忽略
        }
    }

    private void applyBlackjack(String[] parts) {
        switch (parts[0]) {
            case "bet" -> {
                if (parts.length >= 2) {
                    blackjack.placeBet(Integer.parseInt(parts[1]));
                }
            }
            case "hit" -> blackjack.hit();
            case "stand" -> blackjack.stand();
            case "double" -> blackjack.doubleDown();
            case "split" -> blackjack.split();
            case "surrender" -> blackjack.surrender();
            case "insurance" -> blackjack.takeInsurance();
            case "decline" -> blackjack.declineInsurance();
            case "newround" -> blackjack.newRound();
            default -> {
            }
        }
    }

    private void applyZhaJinHua(String[] parts, int seat) {
        switch (parts[0]) {
            case "look" -> zjh.look(seat);
            case "call" -> zjh.call(seat);
            case "raise" -> {
                if (parts.length >= 2) {
                    zjh.raise(seat, Integer.parseInt(parts[1]));
                }
            }
            case "fold" -> zjh.fold(seat);
            case "compare" -> {
                if (parts.length >= 2) {
                    zjh.compare(seat, Integer.parseInt(parts[1]));
                }
            }
            case "show" -> zjh.showdown();
            case "newround" -> zjh.newRound();
            default -> {
            }
        }
    }

    private void applyDouDizhu(String[] parts, int seat) {
        switch (parts[0]) {
            case "bid" -> {
                if (parts.length >= 2) {
                    ddz.bid(seat, Integer.parseInt(parts[1]));
                }
            }
            case "pass" -> ddz.pass(seat);
            case "play" -> {
                if (parts.length >= 2 && !parts[1].isBlank()) {
                    String[] nums = parts[1].split(",");
                    List<Integer> indices = new java.util.ArrayList<>(nums.length);
                    for (String num : nums) {
                        indices.add(Integer.parseInt(num.trim()));
                    }
                    ddz.play(seat, indices);
                }
            }
            case "newround" -> ddz.newRound();
            default -> {
            }
        }
    }

    private void applyTexasHoldem(String[] parts, int seat) {
        switch (parts[0]) {
            case "act" -> {
                if (parts.length >= 3) {
                    TexasHoldemGame.Action action = TexasHoldemGame.Action.valueOf(parts[1]);
                    int raiseTo = parts.length >= 3 && !parts[2].isBlank()
                            ? Integer.parseInt(parts[2]) : 0;
                    holdem.act(seat, action, raiseTo);
                }
            }
            case "next" -> {
                // 下注没走完不能发下一街：否则客人一条 "next" 就能跳过所有人的下注
                // （只在自己回合发也够赚——别人还没表态，公共牌已经翻出来了）
                if (holdem.bettingComplete()) {
                    holdem.nextStreet();
                }
            }
            case "newround" -> holdem.newRound(3);
            default -> {
            }
        }
    }
}
