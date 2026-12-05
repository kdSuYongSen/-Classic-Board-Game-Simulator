package com.example.gosim.audio;

/**
 * 背景音乐的两个场景：大厅（舒缓）与对局中（稍紧凑）。
 * <p>两段音乐共用五声音阶与同一套合成器，只改速度、密度与音区，
 * 因此切换场景时听感连续，不会突然换风格。</p>
 */
public enum MusicStyle {

    /** 大厅：慢速、留白多。 */
    LOBBY(56, 0.10, 0.95f),

    /** 对局：速度快一些，音符密一些。 */
    GAME(72, 0.04, 1.0f);

    private final double bpm;
    private final double restChance;
    private final float trim;

    MusicStyle(double bpm, double restChance, float trim) {
        this.bpm = bpm;
        this.restChance = restChance;
        this.trim = trim;
    }

    public double bpm() {
        return bpm;
    }

    /** 每个音符被跳过的概率，用来制造呼吸感。 */
    public double restChance() {
        return restChance;
    }

    /** 该场景的整体音量系数。 */
    public float trim() {
        return trim;
    }

    /** 一小节（4 拍）的时长，单位秒。 */
    public double barSeconds() {
        return 4 * 60.0 / bpm;
    }
}
