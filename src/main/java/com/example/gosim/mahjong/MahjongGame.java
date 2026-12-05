package com.example.gosim.mahjong;

import com.example.gosim.i18n.I18n;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 四人麻将规则引擎（中式简化规则）。
 *
 * <p>座位固定为东/南/西/北，0 号是人类玩家，1-3 号由 AI 代管。出牌顺序
 * {@code 0 → 1 → 2 → 3 → 0}（下家是座位号 +1）。</p>
 *
 * <p>牌：万/筒/条各 1-9 各 4 张，东南西北中发白各 4 张，共 136 张。
 * 庄家 14 张、闲家 13 张，牌墙摸完流局。</p>
 *
 * <p>动作：摸牌后打牌；别家打牌后可胡/杠/碰，下家还能吃。胡牌判定见
 * {@link MahjongHand}（标准型 / 七对 / 十三幺）。结算按番数翻倍，封顶 6 番。</p>
 *
 * <p>状态机只有三个阶段：{@link Phase#DISCARD} 等当前玩家打牌，
 * {@link Phase#CLAIM} 等人类选择是否吃碰杠胡，{@link Phase#FINISHED} 已结算。
 * AI 的动作由界面循环调用 {@link MahjongAi#step(MahjongGame)} 推进，
 * 引擎本身不主动跑 AI，方便单步调试与测试。</p>
 */
public final class MahjongGame {

    /** 座位数。 */
    public static final int SEATS = 4;
    /** 人类玩家座位。 */
    public static final int HUMAN = 0;
    /** 起手牌数（庄家多一张）。 */
    public static final int HAND_SIZE = 13;
    /** 反应时间上限：客户端上报的数值再离谱也不会超过它。 */
    public static final int MAX_REACTION_MS = 60_000;

    /** 对局阶段。 */
    public enum Phase { DISCARD, CLAIM, FINISHED }

    /** 响应类型，同时用于优先级排序：胡 &gt; 杠 &gt; 碰 &gt; 吃。 */
    public enum ClaimType { HU, KONG, PON, CHI }

    /**
     * 一次可执行的响应。
     *
     * @param type      响应类型
     * @param seat      响应者座位
     * @param tile      别人打出的那张牌
     * @param handTiles 需要从手牌里拿出的牌（吃/碰/杠用；胡时为空）
     */
    public record Claim(ClaimType type, int seat, Tile tile, List<Tile> handTiles) {
        public Claim {
            handTiles = List.copyOf(handTiles);
        }

        /** 吃的组合展示，如「3万4万5万」。 */
        public String display() {
            if (type != ClaimType.CHI) {
                return tile.display();
            }
            List<Tile> all = new ArrayList<>(handTiles);
            all.add(tile);
            all.sort(Comparator.naturalOrder());
            StringBuilder sb = new StringBuilder();
            for (Tile t : all) {
                sb.append(t.shortName());
            }
            return sb.toString();
        }
    }

    /** 一名玩家：手牌、副露、牌河、累计分。 */
    public static final class Player {
        private final String name;
        private final List<Tile> hand = new ArrayList<>();
        private final List<Meld> melds = new ArrayList<>();
        private final List<Tile> discards = new ArrayList<>();
        private int score;

        Player(String name) {
            this.name = name;
        }

        public String name() {
            return name;
        }

        /** 手牌（已按牌种排序，索引与界面显示顺序一致）。 */
        public List<Tile> hand() {
            return List.copyOf(hand);
        }

        public List<Meld> melds() {
            return List.copyOf(melds);
        }

        public List<Tile> discards() {
            return List.copyOf(discards);
        }

        public int score() {
            return score;
        }

        public int handSize() {
            return hand.size();
        }

        public int meldCount() {
            return melds.size();
        }
    }

    private final List<Player> players = new ArrayList<>(SEATS);
    private final List<Tile> wall = new ArrayList<>();
    private final Random random;
    private final long seed;
    private int dealer;
    private int current;
    private Phase phase = Phase.DISCARD;
    private Tile lastDiscard;
    private int lastDiscardBy = -1;
    private List<Claim> pendingClaims = List.of();
    /** 抢牌窗口是否打开：出牌后所有能响应的人同时开始计时。 */
    private boolean claimWindowOpen;
    /** 本次窗口里已经放弃的座位。 */
    private boolean[] passed = new boolean[SEATS];
    /** 本次窗口里各座位提交的响应（每个座位最多一个，未提交为 null）。 */
    private Claim[] claimOffers = new Claim[SEATS];
    /** 本次窗口里各座位提交时的反应毫秒（越小越快）。 */
    private int[] claimReactionMs = new int[SEATS];
    /** 本次窗口里各座位是否已表态（抢或过）。 */
    private boolean[] claimResponded = new boolean[SEATS];
    /** 各座位最近一次抢牌的反应毫秒；-1 表示本局还没抢过。 */
    private int[] lastReactionMs = noReactions();
    private int winner = -1;
    private boolean selfDrawWin;
    private Tile winTile;
    private int fan;
    private int points;
    private int[] scoreDelta = new int[SEATS];
    private String lastAction = "";
    private int round;

    public MahjongGame() {
        this(new Random().nextLong());
    }

    private static int[] noReactions() {
        int[] values = new int[SEATS];
        java.util.Arrays.fill(values, -1);
        return values;
    }

    public MahjongGame(long seed) {
        this.seed = seed;
        this.random = new Random(seed);
        for (int i = 0; i < SEATS; i++) {
            players.add(new Player(I18n.t("mahjong.seat." + seatKey(i))));
        }
        startRound();
    }

    /** 重开一局（保留累计分，庄家轮转）。 */
    public void startRound() {
        // 上一局有人胡就由赢家坐庄，流局则下家坐庄
        if (round > 0) {
            dealer = winner >= 0 ? winner : (dealer + 1) % SEATS;
        }
        for (Player p : players) {
            p.hand.clear();
            p.melds.clear();
            p.discards.clear();
        }
        wall.clear();
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            for (int copy = 0; copy < 4; copy++) {
                wall.add(Tile.ofKind(kind));
            }
        }
        Collections.shuffle(wall, random);
        phase = Phase.DISCARD;
        winner = -1;
        selfDrawWin = false;
        winTile = null;
        fan = 0;
        points = 0;
        scoreDelta = new int[SEATS];
        pendingClaims = List.of();
        claimWindowOpen = false;
        passed = new boolean[SEATS];
        claimOffers = new Claim[SEATS];
        claimReactionMs = new int[SEATS];
        claimResponded = new boolean[SEATS];
        lastDiscard = null;
        lastDiscardBy = -1;
        round++;

        // 发牌：按座位顺序各 13 张，庄家多一张
        for (int i = 0; i < HAND_SIZE; i++) {
            for (int seat = 0; seat < SEATS; seat++) {
                players.get(seat).hand.add(drawTile());
            }
        }
        players.get(dealer).hand.add(drawTile());
        for (Player p : players) {
            sortHand(p);
        }
        current = dealer;
        lastAction = I18n.t("mahjong.log.deal", players.get(dealer).name());
    }

    /** 重新开局并清空累计分（庄家回到东）。 */
    public void resetAll() {
        for (Player p : players) {
            p.score = 0;
        }
        dealer = 0;
        round = 0;
        lastReactionMs = noReactions();
        startRound();
    }

    // ---------------------------------------------------------------- 只读视图

    public List<Player> players() {
        return List.copyOf(players);
    }

    public Player player(int seat) {
        return players.get(seat);
    }

    public int current() {
        return current;
    }

    public Phase phase() {
        return phase;
    }

    public int wallCount() {
        return wall.size();
    }

    /** 牌墙（只读副本；联机快照会把它整叠换成占位牌）。 */
    public List<Tile> wall() {
        return List.copyOf(wall);
    }

    public int dealer() {
        return dealer;
    }

    public int round() {
        return round;
    }

    public Tile lastDiscard() {
        return lastDiscard;
    }

    public int lastDiscardBy() {
        return lastDiscardBy;
    }

    public List<Claim> pendingClaims() {
        return pendingClaims;
    }

    /** 抢牌窗口是否开着。 */
    public boolean claimWindowOpen() {
        return claimWindowOpen;
    }

    /** 指定座位当前能抢的动作（窗口关着时为空）。 */
    public List<Claim> claimsFor(int seat) {
        if (!claimWindowOpen || seat < 0 || seat >= SEATS) {
            return List.of();
        }
        List<Claim> out = new ArrayList<>();
        for (Claim claim : pendingClaims) {
            if (claim.seat() == seat) {
                out.add(claim);
            }
        }
        return out;
    }

    /** 该座位本次窗口是否已经放弃。 */
    public boolean hasPassed(int seat) {
        return seat >= 0 && seat < SEATS && passed[seat];
    }

    public boolean isFinished() {
        return phase == Phase.FINISHED;
    }

    public int winner() {
        return winner;
    }

    public boolean selfDrawWin() {
        return selfDrawWin;
    }

    public Tile winTile() {
        return winTile;
    }

    public int fan() {
        return fan;
    }

    public int points() {
        return points;
    }

    public int[] scoreDelta() {
        return scoreDelta.clone();
    }

    public String lastAction() {
        return lastAction;
    }

    public long seed() {
        return seed;
    }

    /** 是否轮到指定座位打牌。 */
    public boolean canDiscard(int seat) {
        return phase == Phase.DISCARD && current == seat;
    }

    /** 是否轮到人类打牌。 */
    public boolean canHumanDiscard() {
        return canDiscard(HUMAN);
    }

    /** 指定座位摸牌后能否自摸胡。 */
    public boolean canSelfDraw(int seat) {
        return canDiscard(seat) && MahjongHand.isWinning(players.get(seat).hand(),
                players.get(seat).meldCount());
    }

    /** 人类摸牌后能否自摸胡。 */
    public boolean canHumanSelfDraw() {
        return canSelfDraw(HUMAN);
    }

    /** 指定座位可以暗杠的牌种（手里四张相同）。 */
    public List<Tile> concealedKongOptions(int seat) {
        if (!canDiscard(seat)) {
            return List.of();
        }
        return kongOptions(players.get(seat), true);
    }

    /** 人类可以暗杠的牌种。 */
    public List<Tile> concealedKongOptions() {
        return concealedKongOptions(HUMAN);
    }

    /** 指定座位可以加杠的牌种（已碰过，手里又有第四张）。 */
    public List<Tile> addedKongOptions(int seat) {
        if (!canDiscard(seat)) {
            return List.of();
        }
        return kongOptions(players.get(seat), false);
    }

    /** 人类可以加杠的牌种。 */
    public List<Tile> addedKongOptions() {
        return addedKongOptions(HUMAN);
    }

    private static List<Tile> kongOptions(Player p, boolean concealed) {
        List<Tile> out = new ArrayList<>();
        if (concealed) {
            int[] counts = MahjongHand.counts(p.hand);
            for (int kind = 0; kind < Tile.KINDS; kind++) {
                if (counts[kind] == 4) {
                    out.add(Tile.ofKind(kind));
                }
            }
            return out;
        }
        for (Meld meld : p.melds) {
            if (meld.type() == Meld.Type.PON) {
                Tile tile = meld.mainTile();
                if (p.hand.contains(tile)) {
                    out.add(tile);
                }
            }
        }
        return out;
    }

    /** 人类当前是否有一个可抢的响应（窗口开着、还没表态）。 */
    public boolean waitingForHumanClaim() {
        return claimWindowOpen && !passed[HUMAN] && !claimResponded[HUMAN]
                && !claimsFor(HUMAN).isEmpty();
    }

    /** 指定座位本次窗口是否已经表态（抢或过）；窗口关着时一律为 false。 */
    public boolean hasResponded(int seat) {
        return claimWindowOpen && seat >= 0 && seat < SEATS && claimResponded[seat];
    }

    /** 指定座位最近一次抢牌的反应毫秒；-1 表示本局还没抢过。 */
    public int lastReactionMs(int seat) {
        if (seat < 0 || seat >= SEATS) {
            return -1;
        }
        return lastReactionMs[seat];
    }

    // ---------------------------------------------------------------- 人类动作

    /** 打出一张手牌（按手牌索引）。 */
    public String discard(int handIndex) {
        return discard(HUMAN, handIndex);
    }

    /** 指定座位打出一张手牌（联机时客人走这里）。 */
    public String discard(int seat, int handIndex) {
        if (phase == Phase.FINISHED) {
            return I18n.t("mahjong.log.finished");
        }
        if (phase != Phase.DISCARD) {
            return I18n.t("mahjong.log.notDiscardPhase");
        }
        if (current != seat) {
            return I18n.t("mahjong.log.notYourTurn");
        }
        Player p = players.get(seat);
        if (handIndex < 0 || handIndex >= p.hand.size()) {
            return I18n.t("mahjong.log.badTile");
        }
        return doDiscard(seat, handIndex);
    }

    /** 人类自摸胡。 */
    public String humanSelfDrawWin() {
        if (!canHumanSelfDraw()) {
            return I18n.t("mahjong.log.cannotWin");
        }
        return selfDrawWin(HUMAN);
    }

    /** 指定座位自摸胡（AI 也走这里）。 */
    public String selfDrawWin(int seat) {
        Player p = players.get(seat);
        if (phase != Phase.DISCARD || current != seat
                || !MahjongHand.isWinning(p.hand, p.meldCount())) {
            return I18n.t("mahjong.log.cannotWin");
        }
        settle(seat, p.hand.get(p.hand.size() - 1), true);
        return lastAction;
    }

    /** 人类暗杠。 */
    public String humanConcealedKong(Tile tile) {
        if (!concealedKongOptions().contains(tile)) {
            return I18n.t("mahjong.log.cannotKong");
        }
        return concealedKong(HUMAN, tile);
    }

    /** 人类加杠。 */
    public String humanAddedKong(Tile tile) {
        if (!addedKongOptions().contains(tile)) {
            return I18n.t("mahjong.log.cannotKong");
        }
        return addedKong(HUMAN, tile);
    }

    /**
     * 指定座位提交一个响应，并带上自己的反应时间（毫秒，越小越快）。
     * <p>窗口不会因为先提交而关闭：等所有能响应的座位都表态，或到点后自动结算，
     * 选反应最快的那一个执行。这样网络延迟只影响「什么时候看到按钮」，
     * 不影响「看到之后反应有多快」。</p>
     */
    public String submitClaim(int seat, Claim claim, int reactionMs) {
        if (!claimWindowOpen || claim == null || claim.seat() != seat
                || passed[seat] || claimResponded[seat] || !pendingClaims.contains(claim)) {
            return I18n.t("mahjong.log.noSuchClaim");
        }
        claimOffers[seat] = claim;
        claimReactionMs[seat] = Math.max(0, Math.min(reactionMs, MAX_REACTION_MS));
        claimResponded[seat] = true;
        lastReactionMs[seat] = claimReactionMs[seat];
        lastAction = I18n.t("mahjong.log.claimIn", players.get(seat).name(),
                seconds(claimReactionMs[seat]));
        if (allResponded()) {
            return resolveWindow();
        }
        return lastAction;
    }

    /** 人类放弃抢牌；不影响其他人继续抢。 */
    public String passClaim() {
        return passClaim(HUMAN);
    }

    /** 指定座位放弃抢牌；所有人都表态后自动结算。 */
    public String passClaim(int seat) {
        if (!claimWindowOpen || seat < 0 || seat >= SEATS
                || passed[seat] || claimResponded[seat]) {
            return I18n.t("mahjong.log.noClaimToPass");
        }
        passed[seat] = true;
        claimResponded[seat] = true;
        lastAction = I18n.t("mahjong.log.pass", players.get(seat).name());
        if (allResponded()) {
            return resolveWindow();
        }
        return lastAction;
    }

    /** 抢牌窗口到点：按已收到的响应自动判定最快者；没人抢就下家摸牌。 */
    public String closeClaimWindow() {
        if (!claimWindowOpen) {
            return lastAction;
        }
        return resolveWindow();
    }

    private boolean allResponded() {
        for (Claim claim : pendingClaims) {
            if (!claimResponded[claim.seat()]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 在已提交的响应里挑反应最快的一个执行。
     * <p>反应时间相同时按「离出牌者近」的顺序兜底，保证结果确定。</p>
     */
    private String resolveWindow() {
        Claim best = null;
        int bestMs = Integer.MAX_VALUE;
        int bestOrder = Integer.MAX_VALUE;
        for (Claim claim : pendingClaims) {
            int seat = claim.seat();
            Claim offer = claimOffers[seat];
            if (offer == null || passed[seat]) {
                continue;
            }
            int ms = claimReactionMs[seat];
            int order = (seat - lastDiscardBy + SEATS) % SEATS;
            if (ms < bestMs || (ms == bestMs && order < bestOrder)) {
                best = offer;
                bestMs = ms;
                bestOrder = order;
            }
        }
        claimWindowOpen = false;
        pendingClaims = List.of();
        if (best == null) {
            return nextTurn();
        }
        String result = applyClaim(best);
        lastAction = result + " " + I18n.t("mahjong.log.claimSpeed", seconds(bestMs));
        return lastAction;
    }

    private static String seconds(int millis) {
        return String.format(java.util.Locale.ROOT, "%.2fs", millis / 1000.0);
    }

    // ---------------------------------------------------------------- 内部流程

    private Tile drawTile() {
        return wall.remove(wall.size() - 1);
    }

    private static void sortHand(Player p) {
        p.hand.sort(Comparator.naturalOrder());
    }

    /**
     * 当前玩家打出一张牌，然后把所有能响应的动作摆上桌，等大家抢。
     * <p>以前这里会按「胡 &gt; 杠 &gt; 碰 &gt; 吃 + 座位顺序」自动裁决；现在改成
     * 抢牌窗口：谁先点谁拿，窗口由界面计时关闭（见 {@link #closeClaimWindow()}）。</p>
     */
    String doDiscard(int seat, int handIndex) {
        Player p = players.get(seat);
        Tile tile = p.hand.remove(handIndex);
        p.discards.add(tile);
        lastDiscard = tile;
        lastDiscardBy = seat;
        lastAction = I18n.t("mahjong.log.discard", p.name(), tile.display());

        List<Claim> claims = collectClaims(tile, seat, -1);
        if (claims.isEmpty()) {
            return nextTurn();
        }
        pendingClaims = List.copyOf(claims);
        passed = new boolean[SEATS];
        claimOffers = new Claim[SEATS];
        claimReactionMs = new int[SEATS];
        claimResponded = new boolean[SEATS];
        claimWindowOpen = true;
        phase = Phase.CLAIM;
        lastAction += " " + I18n.t("mahjong.log.claimOpen");
        return lastAction;
    }

    /**
     * 收集所有可响应的动作。
     *
     * @param except 额外排除的座位（人类过牌后要把他排除）
     */
    private List<Claim> collectClaims(Tile tile, int from, int except) {
        List<Claim> out = new ArrayList<>();
        for (int step = 1; step < SEATS; step++) {
            int seat = (from + step) % SEATS;
            if (seat == except) {
                continue;
            }
            Player p = players.get(seat);
            int meldCount = p.meldCount();
            // 胡
            List<Tile> winHand = new ArrayList<>(p.hand);
            winHand.add(tile);
            if (MahjongHand.isWinning(winHand, meldCount)) {
                out.add(new Claim(ClaimType.HU, seat, tile, List.of()));
                continue;   // 能胡就不再看碰杠吃
            }
            // 杠（手里三张）
            if (countOf(p.hand, tile) >= 3) {
                out.add(new Claim(ClaimType.KONG, seat, tile, List.of(tile, tile, tile)));
                continue;
            }
            // 碰（手里两张）
            if (countOf(p.hand, tile) >= 2) {
                out.add(new Claim(ClaimType.PON, seat, tile, List.of(tile, tile)));
                continue;
            }
            // 吃：只有下家能吃，且只能吃数牌
            if (seat == (from + 1) % SEATS && !tile.honor()) {
                for (List<Tile> pair : chiPairs(p.hand, tile)) {
                    out.add(new Claim(ClaimType.CHI, seat, tile, pair));
                }
            }
        }
        out.sort(Comparator
                .comparingInt((Claim c) -> c.type().ordinal())
                .thenComparingInt(c -> (c.seat() - from + SEATS) % SEATS));
        return out;
    }

    /** 手牌里能与 tile 组成顺子的两张牌组合。 */
    private static List<List<Tile>> chiPairs(List<Tile> hand, Tile tile) {
        List<List<Tile>> out = new ArrayList<>();
        if (tile.honor()) {
            return out;
        }
        int rank = tile.rank();
        // 以 tile 为最小、中间、最大三种情况
        addChiPair(out, hand, tile, rank + 1, rank + 2);
        addChiPair(out, hand, tile, rank - 1, rank + 1);
        addChiPair(out, hand, tile, rank - 2, rank - 1);
        return out;
    }

    private static void addChiPair(List<List<Tile>> out, List<Tile> hand, Tile tile, int a, int b) {
        if (a < 1 || a > 9 || b < 1 || b > 9) {
            return;
        }
        Tile ta = new Tile(tile.suit(), a);
        Tile tb = new Tile(tile.suit(), b);
        if (hand.contains(ta) && hand.contains(tb)) {
            out.add(List.of(ta, tb));
        }
    }

    private String applyClaim(Claim claim) {
        claimWindowOpen = false;
        pendingClaims = List.of();
        return switch (claim.type()) {
            case PON -> doPon(claim);
            case KONG -> doExposedKong(claim);
            case CHI -> doChi(claim);
            case HU -> doDiscardWin(claim);
        };
    }

    /** 点炮胡：把放炮的牌从牌河移到手里，再结算。 */
    private String doDiscardWin(Claim claim) {
        Player p = players.get(claim.seat());
        removeLastDiscard();
        p.hand.add(claim.tile());
        sortHand(p);
        settle(claim.seat(), claim.tile(), false, new ArrayList<>(p.hand));
        return lastAction;
    }

    private String doPon(Claim claim) {
        Player p = players.get(claim.seat());
        removeTiles(p.hand, claim.tile(), 2);
        removeLastDiscard();
        p.melds.add(Meld.pon(claim.tile()));
        current = claim.seat();
        phase = Phase.DISCARD;
        sortHand(p);
        lastAction = I18n.t("mahjong.log.pon", p.name(), claim.tile().display());
        return lastAction;
    }

    private String doChi(Claim claim) {
        Player p = players.get(claim.seat());
        for (Tile tile : claim.handTiles()) {
            p.hand.remove(tile);
        }
        removeLastDiscard();
        List<Tile> all = new ArrayList<>(claim.handTiles());
        all.add(claim.tile());
        all.sort(Comparator.naturalOrder());
        p.melds.add(Meld.chi(all.get(0), all.get(1), all.get(2)));
        current = claim.seat();
        phase = Phase.DISCARD;
        sortHand(p);
        lastAction = I18n.t("mahjong.log.chi", p.name(), claim.display());
        return lastAction;
    }

    private String doExposedKong(Claim claim) {
        Player p = players.get(claim.seat());
        removeTiles(p.hand, claim.tile(), 3);
        removeLastDiscard();
        p.melds.add(Meld.kong(Meld.Type.KONG_EXPOSED, claim.tile()));
        current = claim.seat();
        sortHand(p);
        lastAction = I18n.t("mahjong.log.kong", p.name(), claim.tile().display());
        return drawAfterKong(claim.seat());
    }

    public String concealedKong(int seat, Tile tile) {
        Player p = players.get(seat);
        if (phase != Phase.DISCARD || current != seat || countOf(p.hand, tile) < 4) {
            return I18n.t("mahjong.log.cannotKong");
        }
        removeTiles(p.hand, tile, 4);
        p.melds.add(Meld.kong(Meld.Type.KONG_CONCEALED, tile));
        sortHand(p);
        current = seat;
        lastAction = I18n.t("mahjong.log.concealedKong", p.name(), tile.display());
        return drawAfterKong(seat);
    }

    public String addedKong(int seat, Tile tile) {
        Player p = players.get(seat);
        if (phase != Phase.DISCARD || current != seat || !p.hand.contains(tile)) {
            return I18n.t("mahjong.log.cannotKong");
        }
        p.hand.remove(tile);
        int index = -1;
        for (int i = 0; i < p.melds.size(); i++) {
            Meld meld = p.melds.get(i);
            if (meld.type() == Meld.Type.PON && meld.mainTile().equals(tile)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            return I18n.t("mahjong.log.cannotKong");
        }
        p.melds.set(index, Meld.kong(Meld.Type.KONG_ADDED, tile));
        sortHand(p);
        current = seat;
        lastAction = I18n.t("mahjong.log.addedKong", p.name(), tile.display());
        return drawAfterKong(seat);
    }

    /** 杠后从牌墙补一张；牌墙空了就流局。 */
    private String drawAfterKong(int seat) {
        if (wall.isEmpty()) {
            return drawGame();
        }
        Player p = players.get(seat);
        p.hand.add(drawTile());
        sortHand(p);
        phase = Phase.DISCARD;
        return lastAction + " " + I18n.t("mahjong.log.kongDraw", p.name());
    }

    private String nextTurn() {
        claimWindowOpen = false;
        pendingClaims = List.of();
        current = (current + 1) % SEATS;
        if (wall.isEmpty()) {
            return drawGame();
        }
        Player p = players.get(current);
        p.hand.add(drawTile());
        sortHand(p);
        phase = Phase.DISCARD;
        lastAction = I18n.t("mahjong.log.draw", p.name());
        return lastAction;
    }

    private String drawGame() {
        claimWindowOpen = false;
        pendingClaims = List.of();
        phase = Phase.FINISHED;
        winner = -1;
        lastAction = I18n.t("mahjong.log.drawGame");
        return lastAction;
    }

    private void removeLastDiscard() {
        if (lastDiscardBy < 0) {
            return;
        }
        List<Tile> discards = players.get(lastDiscardBy).discards;
        if (!discards.isEmpty()) {
            discards.remove(discards.size() - 1);
        }
    }

    private static int countOf(List<Tile> hand, Tile tile) {
        int n = 0;
        for (Tile t : hand) {
            if (t.equals(tile)) {
                n++;
            }
        }
        return n;
    }

    private static void removeTiles(List<Tile> hand, Tile tile, int count) {
        for (int i = 0; i < count; i++) {
            hand.remove(tile);
        }
    }

    // ---------------------------------------------------------------- 结算

    private void settle(int seat, Tile tile, boolean selfDraw) {
        List<Tile> winHand = new ArrayList<>(players.get(seat).hand);
        if (!winHand.contains(tile)) {
            winHand.add(tile);
        }
        settle(seat, tile, selfDraw, winHand);
    }

    private void settle(int seat, Tile tile, boolean selfDraw, List<Tile> winHand) {
        Player p = players.get(seat);
        claimWindowOpen = false;
        pendingClaims = List.of();
        phase = Phase.FINISHED;
        winner = seat;
        selfDrawWin = selfDraw;
        winTile = tile;

        int melds = p.meldCount();
        int fanCount = 1; // 平胡
        boolean sevenPairs = melds == 0 && MahjongHand.isSevenPairs(winHand);
        boolean thirteen = melds == 0 && MahjongHand.isThirteenOrphans(winHand);
        if (thirteen) {
            fanCount += 5;
        } else if (sevenPairs) {
            fanCount += 3;
        } else if (allPungs(p, winHand)) {
            fanCount += 1;
        }
        if (flush(p, winHand)) {
            fanCount += 3;
        }
        if (melds == 0) {
            fanCount += 1;   // 门清
        }
        if (selfDraw) {
            fanCount += 1;
        }
        fanCount = Math.min(fanCount, 6);

        int unit = 1 << fanCount;   // 2^番，封顶 64
        points = unit;
        scoreDelta = new int[SEATS];
        if (selfDraw) {
            for (int i = 0; i < SEATS; i++) {
                if (i != seat) {
                    scoreDelta[i] -= unit;
                    scoreDelta[seat] += unit;
                }
            }
        } else {
            int from = lastDiscardBy >= 0 ? lastDiscardBy : (seat + 2) % SEATS;
            scoreDelta[from] -= unit;
            scoreDelta[seat] += unit;
        }
        for (int i = 0; i < SEATS; i++) {
            players.get(i).score += scoreDelta[i];
        }
        fan = fanCount;
        lastAction = I18n.t(selfDraw ? "mahjong.log.selfDrawWin" : "mahjong.log.discardWin",
                p.name(), tile.display(), fanCount, unit);
        if (thirteen) {
            lastAction += " " + I18n.t("mahjong.fan.thirteenOrphans");
        } else if (sevenPairs) {
            lastAction += " " + I18n.t("mahjong.fan.sevenPairs");
        } else if (allPungs(p, winHand)) {
            lastAction += " " + I18n.t("mahjong.fan.allPungs");
        }
        if (flush(p, winHand)) {
            lastAction += " " + I18n.t("mahjong.fan.flush");
        }
        if (melds == 0) {
            lastAction += " " + I18n.t("mahjong.fan.concealed");
        }
        if (selfDraw) {
            lastAction += " " + I18n.t("mahjong.fan.selfDraw");
        }
    }

    /** 碰碰胡：所有副露都是刻子/杠，手牌也能全拆成刻子 + 将。 */
    private static boolean allPungs(Player p, List<Tile> winHand) {
        for (Meld meld : p.melds()) {
            if (meld.type() == Meld.Type.CHI) {
                return false;
            }
        }
        int[] counts = MahjongHand.counts(winHand);
        for (int kind = 0; kind < Tile.KINDS; kind++) {
            if (counts[kind] < 2) {
                continue;
            }
            counts[kind] -= 2;
            boolean ok = true;
            for (int n : counts) {
                if (n % 3 != 0) {
                    ok = false;
                    break;
                }
            }
            counts[kind] += 2;
            if (ok) {
                return true;
            }
        }
        return false;
    }

    /** 清一色：手牌 + 副露全部是同一花色，且不含字牌。 */
    private static boolean flush(Player p, List<Tile> winHand) {
        Tile.Suit suit = null;
        for (Tile tile : winHand) {
            if (tile.honor()) {
                return false;
            }
            if (suit == null) {
                suit = tile.suit();
            } else if (suit != tile.suit()) {
                return false;
            }
        }
        for (Meld meld : p.melds()) {
            for (Tile tile : meld.tiles()) {
                if (tile.honor() || (suit != null && suit != tile.suit())) {
                    return false;
                }
                suit = tile.suit();
            }
        }
        return suit != null;
    }

    /** 该座位当前是否听牌；返回听的牌种（人类提示用）。 */
    public List<Tile> waits(int seat) {
        Player p = players.get(seat);
        int need = 4 - p.meldCount();
        if (p.hand.size() != need * 3 + 1) {
            return List.of();
        }
        return MahjongHand.waits(p.hand, p.meldCount());
    }

    /** 人类手牌是否已听牌。 */
    public boolean humanReady() {
        return !waits(HUMAN).isEmpty();
    }

    private static String seatKey(int seat) {
        return switch (seat) {
            case 0 -> "EAST";
            case 1 -> "SOUTH";
            case 2 -> "WEST";
            default -> "NORTH";
        };
    }
}
