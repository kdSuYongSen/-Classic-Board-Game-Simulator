package com.example.gosim.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 联机协议的一条消息：类型 + 若干参数，用制表符分隔、以换行结束。
 * <p>协议刻意做成纯文本：便于抓包排查，也不依赖任何序列化库。
 * 参数里不允许出现制表符与换行，编码时会替换成空格。</p>
 */
public record NetMessage(String type, List<String> args) {

    public static NetMessage of(String type, String... args) {
        return new NetMessage(type, List.copyOf(Arrays.asList(args)));
    }

    public static NetMessage of(String type, List<String> args) {
        return new NetMessage(type, List.copyOf(args));
    }

    public String arg(int index) {
        return index >= 0 && index < args.size() ? args.get(index) : "";
    }

    public int intArg(int index, int fallback) {
        try {
            return Integer.parseInt(arg(index).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public String encode() {
        StringBuilder sb = new StringBuilder(type);
        for (String a : args) {
            sb.append('\t').append(clean(a));
        }
        return sb.toString();
    }

    /** 解析一行；格式非法返回 null。 */
    public static NetMessage decode(String line) {
        if (line == null) {
            return null;
        }
        String s = line.strip();
        if (s.isEmpty()) {
            return null;
        }
        String[] parts = s.split("\t", -1);
        String type = parts[0].trim().toUpperCase();
        if (type.isEmpty()) {
            return null;
        }
        List<String> rest = new ArrayList<>(Math.max(0, parts.length - 1));
        for (int i = 1; i < parts.length; i++) {
            rest.add(parts[i]);
        }
        return new NetMessage(type, List.copyOf(rest));
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    @Override
    public String toString() {
        return encode();
    }
}
