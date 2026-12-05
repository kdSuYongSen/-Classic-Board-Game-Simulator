package com.example.gosim.net;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Random;

/** 房间号：6 位，去掉 0/O/1/I 等易混字符，方便口头报给同桌。 */
public final class RoomCode {

    /** 去掉 0/O/1/I/L 之后的 33 个字符。 */
    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int LENGTH = 6;
    private static final Random RANDOM = new SecureRandom();

    private RoomCode() {
    }

    public static String generate() {
        return generate(RANDOM);
    }

    /** 指定随机源，方便测试复现。 */
    public static String generate(Random random) {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** 去掉空格与连字符、转大写；不做合法性判断。 */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[\\s\\-]", "").toUpperCase(Locale.ROOT);
    }

    /** 是否「像」房间号（4-8 位、只含字母数字），用来区分房间号与 IP。 */
    public static boolean looksLikeCode(String raw) {
        String code = normalize(raw);
        if (code.length() < 4 || code.length() > 8) {
            return false;
        }
        if (!code.chars().allMatch(Character::isLetterOrDigit)) {
            return false;
        }
        // 纯数字更像端口/口令，仍按房间号处理即可；带点的走 IP 分支
        return true;
    }

    /** 只保留字母数字，用于校验用户手输内容。 */
    public static boolean valid(String raw) {
        String code = normalize(raw);
        return !code.isEmpty() && code.length() <= 8 && code.chars().allMatch(Character::isLetterOrDigit);
    }
}
