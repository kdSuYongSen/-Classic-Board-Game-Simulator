package com.example.gosim.net;

/**
 * 聊天文本的清洗规则：两端与服务端共用一套，避免「我发出去 300 字、对面只收到 200 字」。
 * <p>制表符/换行会破坏纯文本协议（{@link NetMessage} 用它们分隔字段），
 * 控制字符在 Swing 文本框里也会显示成方框，全部压成空格。</p>
 */
public final class ChatText {

    /** 单条消息上限：够说一句话，也不至于把侧栏撑爆。 */
    public static final int MAX_LENGTH = 200;

    private ChatText() {
    }

    /** 清洗后的文本；全是空白时返回空串，调用方据此丢弃。 */
    public static String sanitize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(Math.min(text.length(), MAX_LENGTH));
        boolean lastWasSpace = false;
        for (int i = 0; i < text.length() && sb.length() < MAX_LENGTH; i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || c == '\t' || c == '\n' || c == '\r') {
                // 换行/制表符会被拆成协议分隔符，统一压成一个空格；
                // 连续空白也合并，避免「hi\r\nthere」变成中间两个空格
                if (!lastWasSpace && sb.length() > 0) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
            } else if (Character.isISOControl(c)) {
                continue;
            } else {
                sb.append(c);
                lastWasSpace = false;
            }
        }
        return sb.toString().strip();
    }

    /** 是否是可发送的内容。 */
    public static boolean isSendable(String text) {
        return !sanitize(text).isEmpty();
    }
}
