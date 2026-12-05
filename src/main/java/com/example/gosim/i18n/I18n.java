package com.example.gosim.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.prefs.Preferences;

/**
 * 极简国际化入口：ResourceBundle + UTF-8 properties。
 * <p>缺失的键回退到简体中文，保证任何语言下都不会出现空白菜单。</p>
 */
public final class I18n {

    private static final String BASE = "i18n.messages";
    private static final Preferences PREFS = Preferences.userNodeForPackage(I18n.class);
    private static final ResourceBundle FALLBACK =
            ResourceBundle.getBundle(BASE, Locale.SIMPLIFIED_CHINESE);

    private static Lang lang = Lang.parse(readPref());
    private static ResourceBundle bundle = load(lang);

    private I18n() {
    }

    public static Lang lang() {
        return lang;
    }

    /** 切换语言并持久化；界面需要重新构建才能整体生效。 */
    public static void setLang(Lang next) {
        if (next == null || next == lang) {
            return;
        }
        lang = next;
        bundle = load(next);
        try {
            PREFS.put("language", next.name());
        } catch (RuntimeException ignored) {
            // 受限环境无法写入偏好设置时，仅本次运行生效
        }
    }

    /** 仅测试用：强制语言但不写入偏好设置。 */
    public static void forceLangForTests(Lang next) {
        lang = next == null ? Lang.ZH_CN : next;
        bundle = load(lang);
    }

    /** 取文案；args 使用 {@link MessageFormat} 占位 {0} {1}。 */
    public static String t(String key, Object... args) {
        String pattern = get(key);
        if (args == null || args.length == 0) {
            return pattern;
        }
        return MessageFormat.format(pattern, args);
    }

    /** 是否存在该键（用于按语言提供不同长度的帮助内容等）。 */
    public static boolean has(String key) {
        try {
            bundle.getString(key);
            return true;
        } catch (MissingResourceException e) {
            return false;
        }
    }

    private static String get(String key) {
        try {
            return bundle.getString(key);
        } catch (MissingResourceException e) {
            try {
                return FALLBACK.getString(key);
            } catch (MissingResourceException ignored) {
                return key;
            }
        }
    }

    private static ResourceBundle load(Lang l) {
        return ResourceBundle.getBundle(BASE, l.locale());
    }

    private static String readPref() {
        try {
            return PREFS.get("language", Lang.ZH_CN.name());
        } catch (RuntimeException e) {
            return Lang.ZH_CN.name();
        }
    }
}
