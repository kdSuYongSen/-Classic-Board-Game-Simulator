package com.example.gosim.net;

import java.util.function.Consumer;

/**
 * 服务端权威对局：房主持有真实引擎并裁决一切随机与隐藏信息，客人只持有按快照还原的视图。
 * <p>为什么需要它：扑克要发牌、军棋有暗棋、飞行棋要掷骰——这些如果放在客户端，
 * 对手改一下本地状态就能看到别人的底牌或自己掷出想要的点数。房主作为权威统一裁决后，
 * 客户端只能表达「我想要什么」，不能自己决定结果。</p>
 * <p>两侧面板都只调用 {@link #perform(String)}：
 * <ul>
 *   <li>权威侧：本地执行动作，然后把新状态广播出去；</li>
 *   <li>客人侧：把意图上行，等房主广播状态再刷新。</li>
 * </ul>
 */
public abstract class Authority {

    private Consumer<String> outbound = action -> { };
    private Consumer<String> broadcaster = snapshot -> { };

    /** 玩法标识，客人据此知道这是哪种玩法。 */
    public abstract String gameKey();

    /** 面板调用：执行一个动作（权威侧本地执行并广播，客人侧只上行意图）。 */
    public abstract void perform(String action);

    /** 权威侧：处理客人发来的意图，返回要广播的快照（空串表示不广播）。 */
    public abstract String applyRemoteAction(String action);

    /** 客人侧：套用房主广播的快照。 */
    public abstract void applySnapshot(String snapshot);

    /** 客人侧：动作上行通道（发给房主）。 */
    public final void setOutbound(Consumer<String> outbound) {
        this.outbound = outbound == null ? action -> { } : outbound;
    }

    /** 权威侧：快照广播通道（发给客人）。 */
    public final void setBroadcaster(Consumer<String> broadcaster) {
        this.broadcaster = broadcaster == null ? snapshot -> { } : broadcaster;
    }

    protected final void send(String action) {
        outbound.accept(action);
    }

    protected final void broadcast(String snapshot) {
        if (snapshot != null && !snapshot.isBlank()) {
            broadcaster.accept(snapshot);
        }
    }
}
