package com.example.gosim.solitaire;

import com.example.gosim.net.Authority;
import com.example.gosim.net.StateCodec;
import com.example.gosim.poker.Card;
import com.example.gosim.poker.Rank;
import com.example.gosim.poker.Suit;

import java.util.ArrayList;
import java.util.List;

/**
 * 接龙的服务端权威实现：双方<b>共用同一副牌</b>、轮流走棋，先通关者胜。
 * <p>为什么是共用一副牌而不是各玩各的：接龙的核心信息是「牌堆里下一张是什么」。
 * 传统接龙靠玩家记牌，这是难度的一部分；两人各持一副同样的牌时，
 * 任何一方都能通过比对两人的局面反推整副牌序——难度瞬间消失。
 * 共用一副牌则谁也看不到未翻开的牌，等价于单机难度。</p>
 * <p>隐藏信息按<b>观众视角</b>裁剪：未翻开的暗牌只给出「位置与朝向」，
 * 牌面本身不过网（否则客人能算出下一张翻到什么）。</p>
 * <p>座位：0 号是房主，1 号是客人。房主是权威，走棋顺序由房主维护。</p>
 * <p>动作协议：
 * {@code move|动作|来源|来源序号|目标|目标序号|张数}、
 * {@code undo}、{@code newdeal}、{@code sync}。</p>
 */
public final class SolitaireAuthority extends Authority {

    /** 客人座位。 */
    public static final int GUEST_SEAT = 1;
    /** 房主座位。 */
    public static final int HOST_SEAT = 0;

    /** 占位牌：用来顶替暗牌的牌面，客人看不出真实是什么。 */
    private static final Card PLACEHOLDER = new Card(Suit.SPADES, Rank.ACE);

    private final boolean hostSide;
    private final int mySeat;
    /** 每次翻几张（1 或 3）。 */
    private final int drawCount;

    /** 权威牌局：只有房主这边是真实的那一副。 */
    private SolitaireGame game;
    /** 当前轮到谁走。 */
    private int turn;
    /** 本局谁通关了（-1 表示还没人通关）。 */
    private int winner = -1;

    /**
     * @param hostSide 是否房主（权威）
     * @param drawCount 每次翻几张
     */
    public SolitaireAuthority(boolean hostSide, int drawCount) {
        this.hostSide = hostSide;
        this.mySeat = hostSide ? HOST_SEAT : GUEST_SEAT;
        this.drawCount = Math.max(1, Math.min(3, drawCount));
        // 客人侧先建一个空壳，等房主的快照覆盖：双方必须拿到同一副牌
        this.game = new SolitaireGame(new java.util.Random().nextLong(), this.drawCount);
        this.turn = HOST_SEAT;
    }

    /** 本地座位号（0 房主 / 1 客人）。 */
    public int mySeat() {
        return mySeat;
    }

    /** 当前轮到的座位。 */
    public int turn() {
        return turn;
    }

    /** 通关者座位（-1 表示还没人通关）。 */
    public int winner() {
        return winner;
    }

    /** 牌局（客人侧是被快照还原的视图）。 */
    public SolitaireGame game() {
        return game;
    }

    /** 是否轮到本地。 */
    public boolean myTurn() {
        return turn == mySeat && winner < 0;
    }

    @Override
    public String gameKey() {
        return "solitaire";
    }

    @Override
    public void perform(String action) {
        if (hostSide) {
            applyLocal(action, HOST_SEAT);
            broadcast(snapshotFor(GUEST_SEAT));
        } else {
            send(action);
        }
    }

    /**
     * 房主在客人连上后调用：把当前这副牌广播过去。
     * <p>客人进房时自己也随机发了一份牌，必须用房主的覆盖掉，
     * 否则两端从第一手就不在同一个局面里。</p>
     */
    public void publishInitialBoard() {
        if (hostSide) {
            broadcast(snapshotFor(GUEST_SEAT));
        }
    }

    @Override
    public String applyRemoteAction(String action) {
        // 房主代客人执行：只有轮到客人才算数
        applyLocal(action, GUEST_SEAT);
        // 不管是什么动作都回一份快照：客人据此刷新（sync 是纯请求）
        return snapshotFor(GUEST_SEAT);
    }

    @Override
    public void applySnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        String text = StateCodec.fromTransport(snapshot);
        // 快照前带着「轮到谁 / 谁通关」两个小字段，先拆出来再还原牌局
        int split = text.indexOf(';');
        String meta = split < 0 ? "" : text.substring(0, split);
        String body = split < 0 ? text : text.substring(split + 1);
        for (String part : meta.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            if ("turn".equals(kv[0])) {
                turn = Integer.parseInt(kv[1]);
            } else if ("winner".equals(kv[0])) {
                winner = Integer.parseInt(kv[1]);
            }
        }
        StateCodec.decode(body, game);
    }

    /** 按观众视角生成快照：暗牌只给朝向，不给牌面。 */
    private String snapshotFor(int seat) {
        String full = StateCodec.encode(game);
        Object view = StateCodec.parse(full, SolitaireGame.class,
                (path, value) -> redact(path, value));
        String meta = "turn=" + turn + ",winner=" + winner;
        return StateCodec.toTransport(meta + ";" + StateCodec.encode(view));
    }

    /**
     * 抹掉暗牌的牌面。
     * <p>接龙的暗牌有三处：牌堆（{@code stock} 整叠）、牌列底部（{@code tableau[n]} 里
     * {@code faceUp=false} 的那些）、弃牌堆（{@code waste} 里除最上面一张）。
     * 牌面换成占位牌后，位置与朝向不变——客人能照常看到牌背、数量与可动性。</p>
     * <p>注意只抹「牌面」不抹「明暗」：明牌的牌面必须是真的，
     * 否则客人算不出哪张能接哪张，界面就废了。</p>
     */
    private Object redact(String path, Object value) {
        if (value instanceof SolitaireGame.Slot slot) {
            // 单个槽位：暗牌的牌面换成占位牌
            return slot.faceUp() ? slot : new SolitaireGame.Slot(PLACEHOLDER, false);
        }
        if (!(value instanceof List<?> list)) {
            return value;
        }
        // 牌堆：整叠都是暗牌
        if (path.equals("stock")) {
            List<SolitaireGame.Slot> out = new ArrayList<>(list.size());
            for (Object slot : list) {
                out.add(new SolitaireGame.Slot(PLACEHOLDER, false));
            }
            return out;
        }
        // 弃牌堆：只有最上面一张是明的
        if (path.equals("waste")) {
            List<SolitaireGame.Slot> out = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                SolitaireGame.Slot slot = (SolitaireGame.Slot) list.get(i);
                out.add(i == list.size() - 1 ? slot : new SolitaireGame.Slot(PLACEHOLDER, false));
            }
            return out;
        }
        return value;
    }

    /** 本地执行一个动作（seat 是行动方座位）。 */
    private void applyLocal(String action, int seat) {
        if (action == null || action.isBlank() || winner >= 0) {
            return;
        }
        // 只有轮到这一方才允许动棋：否则客人可以连发意图，把自己那手也改了
        if (!"sync".equals(action) && !"newdeal".equals(action) && turn != seat) {
            return;
        }
        String[] parts = action.split("\\|");
        try {
            switch (parts[0]) {
                case "move" -> {
                    if (parts.length >= 7) {
                        SolitaireGame.Move move = new SolitaireGame.Move(
                                SolitaireGame.Action.valueOf(parts[1]),
                                SolitaireGame.Pile.valueOf(parts[2]),
                                Integer.parseInt(parts[3]),
                                SolitaireGame.Pile.valueOf(parts[4]),
                                Integer.parseInt(parts[5]),
                                Integer.parseInt(parts[6]));
                        if (game.apply(move)) {
                            afterMove(seat);
                        }
                    }
                }
                case "undo" -> {
                    // 联机不提供悔棋：牌局是双方共用的，撤销栈只有一条，
                    // 「撤销」实际撤掉的是对方刚走的那一步，还会把行动权抢回自己手里。
                    // 界面已经藏了撤销按钮，这里再兜住伪造的动作。
                }
                case "newdeal" -> {
                    // 只有房主能换牌局：客人发来的 newdeal 会把房主正在下的棋直接洗掉
                    if (seat == HOST_SEAT) {
                        game = new SolitaireGame(new java.util.Random().nextLong(), drawCount);
                        turn = HOST_SEAT;
                        winner = -1;
                    }
                }
                case "sync" -> {
                    // 什么都不做：只是要一份当前状态
                }
                default -> {
                }
            }
        } catch (RuntimeException ignored) {
            // 动作格式不对就忽略
        }
    }

    /** 走完一步后：判断通关、换手。 */
    private void afterMove(int seat) {
        if (game.isWon()) {
            winner = seat;
            return;
        }
        turn = seat == HOST_SEAT ? GUEST_SEAT : HOST_SEAT;
    }
}
