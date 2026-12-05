package com.example.gosim.i18n;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 四语资源包：键集必须完全对称，帮助页必须是完整的一行（多行会把后面截掉）。
 */
class I18nBundleTest {

    @AfterAll
    static void restore() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static Set<String> keys(Lang lang) {
        ResourceBundle bundle = ResourceBundle.getBundle("i18n.messages", lang.locale());
        return new TreeSet<>(bundle.keySet());
    }

    @Test
    void allBundlesHaveTheSameKeys() {
        Set<String> base = keys(Lang.ZH_CN);
        for (Lang lang : Lang.values()) {
            assertEquals(base, keys(lang), lang + " 的键集与简体中文不一致");
        }
    }

    @Test
    void mahjongHelpIsLoadedInFull() {
        for (Lang lang : Lang.values()) {
            I18n.forceLangForTests(lang);
            String help = I18n.t("help.mahjong");
            assertTrue(help.contains("<h2>"), lang + " 帮助页缺少标题");
            assertTrue(help.contains("</div>"), lang + " 帮助页被截断了");
            assertTrue(help.length() > 800, lang + " 帮助页内容过短：" + help.length());
            assertTrue(help.contains("1.2") || help.contains("1,2"),
                    lang + " 帮助页应说明 1.2 秒的判定窗口");
        }
    }

    @Test
    void mahjongKeysExistInEveryLanguage() {
        for (Lang lang : Lang.values()) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.messages", lang.locale());
            for (String key : new String[]{"mahjong.speed.title", "mahjong.table",
                    "mahjong.watch.god", "room.players", "room.spectators",
                    "join.host.players"}) {
                assertTrue(bundle.containsKey(key), lang + " 缺少 " + key);
            }
        }
        assertEquals(Locale.SIMPLIFIED_CHINESE, Lang.ZH_CN.locale());
    }
}
