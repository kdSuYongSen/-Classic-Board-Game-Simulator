package com.example.gosim.ui;

/**
 * 专用面板接入联机时需要的几条最小约定。
 * <p>面板本身不碰网络：它只需知道「现在轮不轮到我」「我这步要发什么」「谁有资格开新局」，
 * 其余（房间、重连、历史棋盘回放）都留给 {@link MainFrame} 与 net 层。</p>
 */
public interface RemoteLink {

    /** 现在是否轮到本地这一方操作。 */
    boolean myTurn();

    /** 把本地这一手发出去（payload 由 {@code GamePayload} 编码）。 */
    void sendMove(String payload);

    /**
     * 房主重开一局时广播重置，保证两端同时清盘。
     *
     * @param prefix 该玩法的消息前缀（{@code ttt} / {@code cc} / {@code ic}），
     *               面板最清楚自己是什么棋，不让调用方去猜
     */
    void sendReset(String prefix);

    /** 本地是否是房主（只有房主可以重开一局，避免两边各自清盘）。 */
    boolean isHost();
}
