package com.example.gosim.i18n;

// i18n-ignore-file: 语言的自称（简体中文/繁體中文）按惯例始终用母语显示

import java.util.Locale;

/** 支持的界面语言。 */
public enum Lang {
    ZH_CN("简体中文", Locale.SIMPLIFIED_CHINESE),
    ZH_TW("繁體中文", Locale.TRADITIONAL_CHINESE),
    EN("English", Locale.ENGLISH),
    RU("Русский", Locale.of("ru", "RU"));

    private final String nativeName;
    private final Locale locale;

    Lang(String nativeName, Locale locale) {
        this.nativeName = nativeName;
        this.locale = locale;
    }

    /** 语言自己的名字（切换下拉框用，不随当前语言变化）。 */
    public String nativeName() {
        return nativeName;
    }

    public Locale locale() {
        return locale;
    }

    public static Lang parse(String name) {
        if (name != null) {
            for (Lang l : values()) {
                if (l.name().equalsIgnoreCase(name)) {
                    return l;
                }
            }
        }
        return ZH_CN;
    }
}
