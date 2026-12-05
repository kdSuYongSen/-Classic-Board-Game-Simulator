package com.example.gosim.net;

import java.io.IOException;

/** 联机失败：带可本地化的原因码，界面按原因显示对应文案。 */
public class RoomException extends IOException {

    public enum Reason {
        /** 房间号在局域网里找不到。 */
        NOT_FOUND,
        /** 密码不对。 */
        BAD_PASSWORD,
        /** 房间已满。 */
        FULL,
        /** 房主已关闭房间 / 主动断开。 */
        CLOSED,
        /** 连接超时。 */
        TIMEOUT,
        /** 对方拒绝或协议不符。 */
        REJECTED,
        /** 其它 IO 问题。 */
        IO
    }

    private final Reason reason;
    private final String detail;

    public RoomException(Reason reason, String detail, Throwable cause) {
        super(detail == null ? reason.name() : detail, cause);
        this.reason = reason;
        this.detail = detail == null ? "" : detail;
    }

    public RoomException(Reason reason, String detail) {
        this(reason, detail, null);
    }

    public Reason reason() {
        return reason;
    }

    public String detail() {
        return detail;
    }
}
