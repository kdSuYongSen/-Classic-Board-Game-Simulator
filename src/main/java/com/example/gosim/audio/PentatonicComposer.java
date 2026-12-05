package com.example.gosim.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * 五声音阶的即兴旋律生成器。
 * <p>用短小的动机（motif）循环拼接，而不是逐音随机，这样听起来有主题；
 * 每个小节的随机种子只由「场景 + 小节序号」决定，所以同一段音乐可复现，也方便测试。</p>
 */
final class PentatonicComposer {

    /** D 宫五声：D E #F A B（相对主音的半音数）。 */
    private static final int[] SCALE = {0, 2, 4, 7, 9};
    private static final int ROOT_MIDI = 62;   // D4

    /** 六个动机，音级以主音为 0，向上递增。 */
    private static final int[][] MOTIFS = {
            {0, 2, 4, 2, 0},
            {4, 2, 0, 2},
            {0, 4, 2, 4, 5},
            {5, 4, 2, 0},
            {2, 4, 5, 4, 2},
            {0, 2, 0, 4}
    };

    /** 与动机一一对应的时值（拍）。 */
    private static final double[][] DURATIONS = {
            {1, 0.5, 0.5, 1, 1},
            {1, 0.5, 0.5, 2},
            {0.5, 0.5, 1, 1, 1},
            {1, 1, 1, 1},
            {0.5, 1, 0.5, 1, 1},
            {1.5, 0.5, 1, 1}
    };

    /** 一个音符。 */
    record Note(int midi, double startBeat, double durationBeats, float velocity, float pan) {
    }

    private final MusicStyle style;
    private final long seed;

    PentatonicComposer(MusicStyle style, long seed) {
        this.style = style;
        this.seed = seed;
    }

    /** 生成第 barIndex 小节（4 拍）的音符，时间从 0 拍起算。 */
    List<Note> bar(int barIndex) {
        SplittableRandom random = new SplittableRandom(seed + barIndex * 0x9E3779B97F4A7C15L);
        List<Note> notes = new ArrayList<>(8);

        int motif = random.nextInt(MOTIFS.length);
        int[] degrees = MOTIFS[motif];
        double[] lengths = DURATIONS[motif];

        double beat = 0;
        int step = 0;
        boolean rested = false;
        while (beat < 3.999) {
            int i = step % degrees.length;
            double length = lengths[i];
            if (length > 4 - beat) {
                length = 4 - beat;
            }
            // 不允许连续留白：第一拍一定出声，句子才不会断成碎片
            boolean rest = step > 0 && !rested && random.nextDouble() < style.restChance();
            rested = rest;
            if (!rest) {
                int degree = degrees[i] + (random.nextDouble() < 0.18 ? 5 : 0);  // 偶尔翻高八度
                float velocity = (float) (0.72 + random.nextDouble() * 0.26);
                float pan = (float) (((degree % 5) - 2) * 0.12);
                notes.add(new Note(midiOf(degree), beat, Math.max(0.25, length * 0.92), velocity, pan));
            }
            beat += length;
            step++;
        }

        // 低音：每小节一次，主音与属音交替，撑住和声也填补高频之间的空隙
        int bassDegree = barIndex % 2 == 0 ? -5 : -3;
        notes.add(new Note(midiOf(bassDegree), 0, 4, 0.34f, 0f));

        // 高音点缀：句尾偶尔加一颗泛音
        if (random.nextDouble() < 0.30) {
            int degree = 5 + random.nextInt(3);
            notes.add(new Note(midiOf(degree), 2.5 + random.nextDouble(), 1.5, 0.26f, 0.25f));
        }
        return notes;
    }

    /** 音级换算成 MIDI：每 5 级进一个八度，负数也正确降八度。 */
    static int midiOf(int degree) {
        int octave = Math.floorDiv(degree, SCALE.length);
        int index = Math.floorMod(degree, SCALE.length);
        return ROOT_MIDI + octave * 12 + SCALE[index];
    }
}
