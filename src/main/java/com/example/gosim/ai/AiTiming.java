package com.example.gosim.ai;

import java.util.EnumMap;
import java.util.Map;
import java.util.prefs.Preferences;

/**
 * 看门狗时限：每一档「最多让 AI 想多久」，超出就降档并走保底棋。
 *
 * <p>默认值来自 {@link Difficulty#budgetMs()}，玩家可以在设置里按档位改。
 * 改动写进用户偏好，下次开程序仍生效；偏好不可用（受限环境）时退回默认值，
 * 不影响对局。读取带缓存——每步棋都要问一次，不宜每次都走一遍偏好存储。</p>
 */
public final class AiTiming {

    /** 下限：再短就没有「想」的意义了，只会永远走保底棋。 */
    public static final int MIN_MS = 200;
    /** 上限：留够慢机器 + 外部引擎冷启动的余量，同时避免手滑设成十分钟。 */
    public static final int MAX_MS = 30_000;

    private static final String KEY_PREFIX = "ai.timeout.";
    private static final Preferences PREFS = openPrefs();
    private static final Map<Difficulty, Integer> CACHE = new EnumMap<>(Difficulty.class);
    private static volatile Integer overrideForTests;

    private AiTiming() {
    }

    /** 该档当前生效的时限（毫秒）。 */
    public static int budgetMs(Difficulty difficulty) {
        Integer override = overrideForTests;
        if (override != null) {
            return override;
        }
        Difficulty level = difficulty == null ? Difficulty.NORMAL : difficulty;
        synchronized (CACHE) {
            Integer cached = CACHE.get(level);
            if (cached != null) {
                return cached;
            }
            int value = clamp(readInt(KEY_PREFIX + level.name(), level.budgetMs()));
            CACHE.put(level, value);
            return value;
        }
    }

    /** 各档的出厂值，供「恢复默认」与提示文字使用。 */
    public static int defaultMs(Difficulty difficulty) {
        return difficulty.budgetMs();
    }

    /**
     * 批量保存五档时限。
     *
     * <p>顺手做一次单调性修正：高档的时限不该比低档还短，否则「降档」会把 AI 变得更慢，
     * 与这个功能的初衷相反。传入值会被就地抬高成不减序列。</p>
     *
     * @param millis 按 {@link Difficulty#values()} 顺序排列的毫秒数，缺项传 0 表示沿用
     */
    public static void saveBudgets(int[] millis) {
        if (millis == null) {
            resetToDefaults();
            return;
        }
        synchronized (CACHE) {
            Difficulty[] levels = Difficulty.values();
            int floor = MIN_MS;
            for (int i = 0; i < levels.length; i++) {
                Difficulty level = levels[i];
                int wanted = i < millis.length && millis[i] > 0 ? millis[i] : budgetMs(level);
                int value = clamp(Math.max(floor, wanted));
                floor = value;   // 保持「档位越高、允许想越久」
                CACHE.put(level, value);
                writeInt(KEY_PREFIX + level.name(), value);
            }
        }
    }

    /** 恢复出厂值（设置里的「恢复默认」）。 */
    public static void resetToDefaults() {
        synchronized (CACHE) {
            for (Difficulty level : Difficulty.values()) {
                int value = level.budgetMs();
                CACHE.put(level, value);
                writeInt(KEY_PREFIX + level.name(), value);
            }
        }
    }

    /** 测试钩子：强制所有档位的时限；传 null 恢复按配置读取。 */
    public static void setBudgetOverrideForTests(Integer millis) {
        overrideForTests = millis;
    }

    /** 把秒数换成毫秒，顺手夹到合法区间（设置界面直接拿来用）。 */
    public static int toMillis(double seconds) {
        return clamp((int) Math.round(seconds * 1000));
    }

    /** 毫秒换成设置界面显示的秒数。 */
    public static double toSeconds(int millis) {
        return Math.round(millis / 100.0) / 10.0;
    }

    private static int clamp(int millis) {
        return Math.max(MIN_MS, Math.min(MAX_MS, millis));
    }

    private static Preferences openPrefs() {
        try {
            return Preferences.userNodeForPackage(AiTiming.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int readInt(String key, int fallback) {
        try {
            return PREFS == null ? fallback : PREFS.getInt(key, fallback);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static void writeInt(String key, int value) {
        try {
            if (PREFS != null) {
                PREFS.putInt(key, value);
            }
        } catch (RuntimeException ignored) {
            // 受限环境写不进去：本次会话仍然按内存里的值走
        }
    }
}
