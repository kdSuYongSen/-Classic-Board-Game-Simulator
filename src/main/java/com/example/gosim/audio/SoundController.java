package com.example.gosim.audio;

import java.util.prefs.Preferences;

/**
 * 音效总控：开关与音量独立于背景音乐，默认开启、音量 65。
 * <p>与 {@link MusicController} 一样把偏好包在 try/catch 里，受限环境读不到就用默认值。</p>
 */
public final class SoundController {

    private static final SoundController INSTANCE = new SoundController();
    private static final String KEY_ENABLED = "sound.enabled";
    private static final String KEY_VOLUME = "sound.volume";

    private static final Preferences PREFS = openPrefs();

    private final SoundPlayer player = new SoundPlayer();
    private boolean enabled = readBoolean(KEY_ENABLED, true);
    private int volume = clampVolume(readInt(KEY_VOLUME, 65));

    private SoundController() {
    }

    public static SoundController get() {
        return INSTANCE;
    }

    /** 播放一个音效；关闭或音量为 0 时直接返回，调用方不必判断。 */
    public void play(SoundEffect effect) {
        if (effect == null || !enabled || volume <= 0) {
            return;
        }
        player.play(SoundBank.clip(effect), gainFor(volume));
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean toggle() {
        setEnabled(!enabled);
        return enabled;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        writeBoolean(KEY_ENABLED, on);
    }

    public int volume() {
        return volume;
    }

    public void setVolume(int percent) {
        volume = clampVolume(percent);
        writeInt(KEY_VOLUME, volume);
    }

    public boolean available() {
        return player.available();
    }

    public String error() {
        return player.error();
    }

    static float gainFor(int percent) {
        double normalized = Math.max(0, Math.min(100, percent)) / 100.0;
        return (float) (Math.pow(normalized, 1.3) * 0.95);
    }

    private static int clampVolume(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private static Preferences openPrefs() {
        try {
            return Preferences.userNodeForPackage(SoundController.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean readBoolean(String key, boolean fallback) {
        try {
            return PREFS == null ? fallback : PREFS.getBoolean(key, fallback);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static int readInt(String key, int fallback) {
        try {
            return PREFS == null ? fallback : PREFS.getInt(key, fallback);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static void writeBoolean(String key, boolean value) {
        try {
            if (PREFS != null) {
                PREFS.putBoolean(key, value);
            }
        } catch (RuntimeException ignored) {
            // 偏好写不进去不影响本次播放
        }
    }

    private static void writeInt(String key, int value) {
        try {
            if (PREFS != null) {
                PREFS.putInt(key, value);
            }
        } catch (RuntimeException ignored) {
            // 同上
        }
    }
}
