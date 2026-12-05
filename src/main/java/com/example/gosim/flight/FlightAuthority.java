package com.example.gosim.flight;

import com.example.gosim.net.Authority;
import com.example.gosim.net.StateCodec;

/**
 * 飞行棋的服务端权威实现。
 * <p>骰子只在房主这边掷：客人点「掷骰」时上行 {@code roll} 意图，房主用本地随机数掷出点数，
 * 再把整个局面广播回去。客人自己改不了点数，也就不能掷出想要的 6。</p>
 * <p>动作协议：{@code roll}（掷骰）、{@code move|飞机序号}（走这架）、{@code end}（结束回合）。</p>
 */
public final class FlightAuthority extends Authority {

    private final FlightGame game;
    private final boolean hostSide;
    private final FlightColor local;
    private final FlightColor opponent;

    /**
     * @param hostSide 是否房主（权威）
     * @param local    本地执子颜色
     * @param opponent 对手执子颜色
     */
    public FlightAuthority(boolean hostSide, FlightColor local, FlightColor opponent) {
        this.hostSide = hostSide;
        this.local = local;
        this.opponent = opponent;
        this.game = new FlightGame();
        this.game.setActiveColors(local, opponent);
    }

    /** 本地对局（客人侧是被快照还原出来的视图）。 */
    public FlightGame game() {
        return game;
    }

    /** 本地执子颜色。 */
    public FlightColor localColor() {
        return local;
    }

    /** 对手执子颜色。 */
    public FlightColor opponentColor() {
        return opponent;
    }

    @Override
    public String gameKey() {
        return "flight";
    }

    @Override
    public void perform(String action) {
        if (hostSide) {
            applyLocal(action, local);
            broadcast(snapshotFor());
        } else {
            send(action);
        }
    }

    @Override
    public String applyRemoteAction(String action) {
        // 房主代客人执行：按客人的颜色判定回合
        applyLocal(action, opponent);
        return snapshotFor();
    }

    @Override
    public void applySnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        StateCodec.decode(StateCodec.fromTransport(snapshot), game);
    }

    /** 广播用快照（Base64 包一层，避免状态文本里的换行破坏协议）。 */
    private String snapshotFor() {
        return StateCodec.toTransport(StateCodec.encode(game));
    }

    /** 本地执行一个动作（acting 为行动方颜色）。 */
    private void applyLocal(String action, FlightColor acting) {
        if (action == null || action.isBlank()) {
            return;
        }
        String[] parts = action.split("\\|");
        switch (parts[0]) {
            case "roll" -> {
                if (game.current() == acting) {
                    game.roll();
                }
            }
            case "move" -> {
                if (parts.length >= 2 && game.current() == acting) {
                    try {
                        int index = Integer.parseInt(parts[1]);
                        if (index >= 0 && index < FlightGame.PLANES_PER_COLOR) {
                            game.move(game.plane(acting, index));
                        }
                    } catch (NumberFormatException ignored) {
                        // 动作格式不对就忽略
                    }
                }
            }
            case "end" -> {
                if (game.current() == acting) {
                    game.endTurn();
                }
            }
            default -> {
                // 未知动作忽略
            }
        }
    }
}
