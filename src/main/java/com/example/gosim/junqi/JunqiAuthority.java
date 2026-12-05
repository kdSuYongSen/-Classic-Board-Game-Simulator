package com.example.gosim.junqi;

import com.example.gosim.chess.PieceColor;
import com.example.gosim.net.Authority;
import com.example.gosim.net.StateCodec;

/**
 * 军棋的服务端权威实现。
 * <p>暗棋的关键在于「看不见」：翻棋前谁都不知道那格是什么，客人如果能自己看状态就能作弊。
 * 所以这里由房主持有真实棋盘，广播给客人时按<b>客人视角</b>裁剪——没翻开的子一律换成背面，
 * 颜色与兵种根本不过网。</p>
 * <p>动作协议：{@code flip|行|列}（翻棋）、{@code move|起始行|起始列|目标行|目标列}（走子/吃子）。</p>
 */
public final class JunqiAuthority extends Authority {

    private final JunqiGame game;
    private final boolean hostSide;
    private final JunqiGame.Mode mode;
    private final PieceColor local;
    private final PieceColor opponent;

    /**
     * @param hostSide 是否房主（权威）
     * @param mode     玩法：明棋 / 翻棋 / 布阵暗棋
     */
    public JunqiAuthority(boolean hostSide, JunqiGame.Mode mode) {
        this.hostSide = hostSide;
        this.mode = mode;
        this.local = hostSide ? PieceColor.RED : PieceColor.BLACK;
        this.opponent = hostSide ? PieceColor.BLACK : PieceColor.RED;
        this.game = new JunqiGame(mode, 20260101L);
    }

    public JunqiGame game() {
        return game;
    }

    /** 本地执子。 */
    public PieceColor localColor() {
        return local;
    }

    @Override
    public String gameKey() {
        return "junqi|" + mode.name();
    }

    @Override
    public void perform(String action) {
        if (hostSide) {
            applyLocal(action);
            broadcast(snapshotFor(opponentSeat()));
        } else {
            send(action);
        }
    }

    @Override
    public String applyRemoteAction(String action) {
        applyLocal(action);
        return snapshotFor(opponentSeat());
    }

    @Override
    public void applySnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return;
        }
        StateCodec.decode(StateCodec.fromTransport(snapshot), game);
    }

    /** 房主是 0 号座位，客人是 1 号。 */
    private int opponentSeat() {
        return hostSide ? 1 : 0;
    }

    /** 按某个座位的视角生成快照：看不见的子换成背面。 */
    private String snapshotFor(int seat) {
        PieceColor viewer = seat == 0 ? PieceColor.RED : PieceColor.BLACK;
        String full = StateCodec.encode(game);
        JunqiGame view = StateCodec.parse(full, JunqiGame.class,
                (path, value) -> redact(path, value, viewer));
        return StateCodec.toTransport(StateCodec.encode(view));
    }

    /** 把不该被看见的棋子换成「背面」：颜色与兵种不落到客人那边。 */
    private Object redact(String path, Object value, PieceColor viewer) {
        if (!(value instanceof JunqiPiece piece) || !path.contains(".grid[")) {
            return value;
        }
        boolean visible = switch (mode) {
            case OPEN -> true;
            case FANQI -> piece.revealed();
            case SETUP -> piece.revealed() || piece.color() == viewer;
        };
        if (visible) {
            return value;
        }
        // 用一枚「未翻开的占位子」代替：客人只知道这里有个背面，别的什么都不知道
        return new JunqiPiece(viewer, JunqiKind.PLATOON, false);
    }

    /** 本地执行一个动作。 */
    private void applyLocal(String action) {
        if (action == null || action.isBlank()) {
            return;
        }
        String[] parts = action.split("\\|");
        try {
            switch (parts[0]) {
                case "flip" -> {
                    if (parts.length >= 3) {
                        game.flip(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                    }
                }
                case "move" -> {
                    if (parts.length >= 5) {
                        game.move(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                                Integer.parseInt(parts[3]), Integer.parseInt(parts[4]));
                    }
                }
                default -> {
                    // 未知动作忽略
                }
            }
        } catch (NumberFormatException ignored) {
            // 动作格式不对就忽略
        }
    }
}
