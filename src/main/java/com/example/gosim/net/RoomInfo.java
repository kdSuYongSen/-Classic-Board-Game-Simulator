package com.example.gosim.net;

/**
 * 局域网发现到的房间。
 *
 * @param code     房间号
 * @param gameKey  玩法标识（如 board|GOMOKU|9、chess|XIANGQI）
 * @param host     主机地址
 * @param port     TCP 端口
 * @param players  当前人数（含房主）
 * @param maxSeats 座位上限
 * @param locked   是否设了密码
 */
public record RoomInfo(String code, String gameKey, String host, int port,
                       int players, int maxSeats, boolean locked) {

    @Override
    public String toString() {
        return code + "@" + host + ":" + port + (locked ? " *" : "");
    }
}
