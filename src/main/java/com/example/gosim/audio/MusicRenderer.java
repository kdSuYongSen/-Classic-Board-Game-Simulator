package com.example.gosim.audio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * 背景音乐渲染器：把 {@link PentatonicComposer} 生成的小节排成时间线，
 * 用拨弦声部池发声，再叠一层短混响。
 * <p>纯计算、不碰音频设备，因此可以直接在测试里渲染几秒音频做断言。
 * 输出为 44.1kHz 双声道交错浮点（-1..1）。</p>
 */
public final class MusicRenderer {

    public static final int SAMPLE_RATE = 44100;
    private static final int VOICE_COUNT = 24;
    private static final int MAX_RING = 2048;

    private record Scheduled(long frame, int midi, float velocity, float pan) {
    }

    private final long seed;
    private final PluckedString[] voices = new PluckedString[VOICE_COUNT];
    private final PriorityQueue<Scheduled> queue = new PriorityQueue<>(Comparator.comparingLong(Scheduled::frame));
    private final List<Scheduled> ready = new ArrayList<>();
    private final float[] reverbL;
    private final float[] reverbR;
    private int reverbPosL;
    private int reverbPosR;
    private float lowpassL;
    private float lowpassR;
    private int stealIndex;

    private MusicStyle style;
    private PentatonicComposer composer;
    private long frame;
    private double nextBarFrame;
    private int barIndex;

    public MusicRenderer(MusicStyle style, long seed) {
        this.style = style;
        this.seed = seed;
        this.composer = new PentatonicComposer(style, seed);
        for (int i = 0; i < VOICE_COUNT; i++) {
            voices[i] = new PluckedString(MAX_RING, seed * 131 + i * 17L + 7);
        }
        // 左右用不同延迟长度，混响才有宽度
        this.reverbL = new float[(int) (SAMPLE_RATE * 0.171)];
        this.reverbR = new float[(int) (SAMPLE_RATE * 0.223)];
        this.nextBarFrame = SAMPLE_RATE * 0.08;
    }

    public MusicStyle style() {
        return style;
    }

    /** 切换场景：不打断正在衰减的音，下一句用新速度重新开始。 */
    public void setStyle(MusicStyle next) {
        if (next == null || next == style) {
            return;
        }
        style = next;
        composer = new PentatonicComposer(next, seed);
        queue.clear();
        ready.clear();
        barIndex = 0;
        nextBarFrame = frame + SAMPLE_RATE * 0.12;
    }

    /**
     * 渲染一块双声道音频。
     *
     * @param out    长度至少 frames*2 的缓冲
     * @param frames 帧数
     */
    public void render(float[] out, int frames) {
        if (out.length < frames * 2) {
            throw new IllegalArgumentException("buffer too small");
        }
        for (int i = 0; i < frames * 2; i++) {
            out[i] = 0f;
        }
        long blockEnd = frame + frames;

        scheduleUntil(blockEnd);

        int readyIndex = 0;
        for (int i = 0; i < frames; i++) {
            long now = frame + i;
            while (readyIndex < ready.size() && ready.get(readyIndex).frame() <= now) {
                trigger(ready.get(readyIndex));
                readyIndex++;
            }

            float dryL = 0f;
            float dryR = 0f;
            for (PluckedString voice : voices) {
                if (!voice.active()) {
                    continue;
                }
                float sample = voice.next();
                dryL += sample * voice.left();
                dryR += sample * voice.right();
            }

            // 一阶低通把拨弦的毛刺磨掉一点，听感更接近木质乐器
            lowpassL += 0.55f * (dryL - lowpassL);
            lowpassR += 0.55f * (dryR - lowpassR);
            dryL = lowpassL;
            dryR = lowpassR;

            // 两条梳状延时当作简易混响，让声音不干瘪
            float wetL = reverbL[reverbPosL];
            float wetR = reverbR[reverbPosR];
            reverbL[reverbPosL] = dryL + wetL * 0.30f;
            reverbR[reverbPosR] = dryR + wetR * 0.30f;
            reverbPosL = (reverbPosL + 1) % reverbL.length;
            reverbPosR = (reverbPosR + 1) % reverbR.length;

            float master = 1.0f * style.trim();
            out[i * 2] = softClip((dryL * 0.86f + wetL * 0.26f) * master);
            out[i * 2 + 1] = softClip((dryR * 0.86f + wetR * 0.26f) * master);
        }
        frame = blockEnd;
    }

    /** 把覆盖到 blockEnd 的小节排进队列。 */
    private void scheduleUntil(long blockEnd) {
        double beatFrames = SAMPLE_RATE * 60.0 / style.bpm();
        while (nextBarFrame < blockEnd) {
            double barStart = nextBarFrame;
            for (PentatonicComposer.Note note : composer.bar(barIndex++)) {
                long start = Math.round(barStart + note.startBeat() * beatFrames);
                if (start >= frame) {
                    queue.add(new Scheduled(start, note.midi(), note.velocity(), note.pan()));
                }
            }
            nextBarFrame = barStart + style.barSeconds() * SAMPLE_RATE;
        }
        ready.clear();
        while (!queue.isEmpty() && queue.peek().frame() < blockEnd) {
            Scheduled note = queue.poll();
            if (note.frame() >= frame) {
                ready.add(note);
            }
        }
    }

    private void trigger(Scheduled note) {
        PluckedString voice = null;
        for (PluckedString candidate : voices) {
            if (!candidate.active()) {
                voice = candidate;
                break;
            }
        }
        if (voice == null) {
            voice = voices[stealIndex % VOICE_COUNT];
            stealIndex++;
        }
        voice.pluck(midiToFrequency(note.midi()), note.velocity(), SAMPLE_RATE, note.pan());
    }

    static double midiToFrequency(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
    }

    private static float softClip(float value) {
        if (value > 0.999f) {
            return 0.999f;
        }
        if (value < -0.999f) {
            return -0.999f;
        }
        return (float) Math.tanh(value);
    }
}
