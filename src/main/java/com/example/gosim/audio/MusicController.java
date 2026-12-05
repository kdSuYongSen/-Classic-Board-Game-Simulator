package com.example.gosim.audio;

import java.util.prefs.Preferences;

/**
 * 背景音乐总控：保存开关与音量，按界面场景切换曲风。
 * <p>整个程序共用一个实例；默认开启、音量 45。设置写入用户偏好，下次启动沿用。</p>
 */
public final class MusicController {

    private static final MusicController INSTANCE = new MusicController();
    private static final String KEY_ENABLED = "music.enabled";
    private static final String KEY_VOLUME = "music.volume";

    /** 某些受限环境（无注册表权限、沙箱）拿不到偏好节点，此时退回默认值而不是让界面起不来。 */
    private static final Preferences PREFS = openPrefs();

    private final MusicPlayer player = new MusicPlayer();
    private boolean enabled = readBoolean(KEY_ENABLED, true);
    private int volume = clampVolume(readInt(KEY_VOLUME, 45));
    private MusicStyle style = MusicStyle.LOBBY;

    private MusicController() {
    }

    public static MusicController get() {
        return INSTANCE;
    }

    /** 切到某个场景；未开启时不启动播放线程，但记住场景，开启后立即接着放。 */
    public synchronized void play(MusicStyle next) {
        if (next != null) {
            style = next;
        }
        if (enabled) {
            player.play(style, gain());
        }
    }

    public synchronized void stop() {
        player.stop();
    }

    public synchronized boolean enabled() {
        return enabled;
    }

    /** 返回切换后的状态。 */
    public synchronized boolean toggle() {
        setEnabled(!enabled);
        return enabled;
    }

    public synchronized void setEnabled(boolean on) {
        enabled = on;
        writeBoolean(KEY_ENABLED, on);
        if (on) {
            player.play(style, gain());
        } else {
            player.stop();
        }
    }

    /** 当前场景（大厅/对局），便于界面与测试确认切歌是否生效。 */
    public synchronized MusicStyle style() {
        return style;
    }

    public synchronized int volume() {
        return volume;
    }

    public synchronized void setVolume(int percent) {
        volume = clampVolume(percent);
        writeInt(KEY_VOLUME, volume);
        player.setVolume(gain());
    }

    /** 音量百分比换算成线性增益：低音量区更平缓，夜里不会突然变响。 */
    float gain() {
        return gainFor(volume);
    }

    static float gainFor(int percent) {
        double normalized = Math.max(0, Math.min(100, percent)) / 100.0;
        return (float) (Math.pow(normalized, 1.4) * 0.85);
    }

    public boolean available() {
        return player.available();
    }

    public String error() {
        return player.error();
    }

    private static int clampVolume(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private static Preferences openPrefs() {
        try {
            return Preferences.userNodeForPackage(MusicController.class);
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
