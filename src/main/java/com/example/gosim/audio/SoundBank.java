package com.example.gosim.audio;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * 音效合成器：每种音效现场算出 44.1kHz 单声道浮点采样，首次使用时缓存。
 * <p>不依赖任何 wav 资源；用噪声爆发 + 衰减正弦模拟木头、石子、纸张。
 * 同一音效每次生成结果一致（固定种子），方便测试。</p>
 */
public final class SoundBank {

    private static final int RATE = MusicRenderer.SAMPLE_RATE;
    private static final Map<SoundEffect, float[]> CACHE = new EnumMap<>(SoundEffect.class);

    private SoundBank() {
    }

    /** 取得（并缓存）某个音效的采样。 */
    public static synchronized float[] clip(SoundEffect effect) {
        return CACHE.computeIfAbsent(effect, SoundBank::render);
    }

    /** 清空缓存，仅供测试。 */
    static synchronized void clearCache() {
        CACHE.clear();
    }

    static float[] render(SoundEffect effect) {
        return switch (effect) {
            case STONE -> stone(0.14, 1.0);
            case CAPTURE -> capture();
            case DEAL -> deal();
            case CLICK -> click();
            case DICE -> dice();
            case SHUFFLE -> shuffle();
            case TICK -> tick();
            case TIMEOUT -> timeout();
        };
    }

    /** 一次木石相击：极短噪声爆发 + 两个共振峰 + 低频闷响。 */
    private static float[] stone(double seconds, double pitch) {
        int total = (int) (RATE * seconds);
        float[] out = new float[total];
        Random random = new Random((long) (pitch * 1000) + 17);
        double body = 520 * pitch;
        double ring = 1180 * pitch;
        for (int i = 0; i < total; i++) {
            double t = i / (double) RATE;
            // 起音噪声：只保留最初几毫秒，负责“啪”的冲击
            double noise = (random.nextDouble() * 2 - 1) * Math.exp(-t / 0.0045);
            double low = Math.sin(2 * Math.PI * body * t) * Math.exp(-t / 0.045) * 0.55;
            double high = Math.sin(2 * Math.PI * ring * t) * Math.exp(-t / 0.022) * 0.35;
            double thud = Math.sin(2 * Math.PI * 165 * t) * Math.exp(-t / 0.055) * 0.30;
            out[i] = (float) (noise * 0.55 + low + high + thud);
        }
        return finish(out, effectPeak(SoundEffect.STONE));
    }

    /** 吃子：第二击稍慢、稍低，再加一层拖尾，听感比落子更“重”。 */
    private static float[] capture() {
        float[] first = stone(0.30, 1.0);
        float[] second = stone(0.24, 0.82);
        int offset = (int) (RATE * 0.055);
        int total = Math.max(first.length, offset + second.length);
        float[] out = new float[total];
        for (int i = 0; i < first.length; i++) {
            out[i] += first[i] * 0.9f;
        }
        for (int i = 0; i < second.length; i++) {
            out[offset + i] += second[i] * 0.8f;
        }
        // 低频余韵
        for (int i = 0; i < total; i++) {
            double t = i / (double) RATE;
            out[i] += (float) (Math.sin(2 * Math.PI * 98 * t) * Math.exp(-t / 0.09) * 0.12);
        }
        return finish(out, effectPeak(SoundEffect.CAPTURE));
    }

    /** 发牌：高通噪声 + 快速衰减，像纸牌从牌堆滑出。 */
    private static float[] deal() {
        int total = (int) (RATE * 0.16);
        float[] out = new float[total];
        Random random = new Random(4242L);
        double previous = 0;
        for (int i = 0; i < total; i++) {
            double t = i / (double) RATE;
            double white = random.nextDouble() * 2 - 1;
            // 一阶高通，去掉低沉部分，留下纸张的“沙”
            double high = white - previous * 0.86;
            previous = white;
            double envelope = (1 - Math.exp(-t / 0.0015)) * Math.exp(-t / 0.032);
            double flutter = 0.65 + 0.35 * Math.sin(2 * Math.PI * 42 * t);
            out[i] = (float) (high * envelope * flutter * 0.55);
        }
        return finish(out, effectPeak(SoundEffect.DEAL));
    }

    /** 按钮：两个高频短音，轻而不刺耳。 */
    private static float[] click() {
        int total = (int) (RATE * 0.075);
        float[] out = new float[total];
        for (int i = 0; i < total; i++) {
            double t = i / (double) RATE;
            double attack = 1 - Math.exp(-t / 0.0012);
            double a = Math.sin(2 * Math.PI * 880 * t) * Math.exp(-t / 0.016) * 0.5;
            double b = Math.sin(2 * Math.PI * 1560 * t) * Math.exp(-t / 0.010) * 0.25;
            out[i] = (float) ((a + b) * attack);
        }
        return finish(out, effectPeak(SoundEffect.CLICK));
    }

    /** 掷骰：五次轻重不一、音高略变的撞击，像骰子在桌面上弹跳后停住。 */
    private static float[] dice() {
        double[] at = {0.00, 0.062, 0.135, 0.205, 0.292};
        double[] pitch = {1.10, 0.94, 1.04, 0.88, 0.78};
        double[] force = {0.70, 0.95, 0.65, 0.80, 1.00};
        float[] out = new float[(int) (RATE * 0.40)];
        for (int k = 0; k < at.length; k++) {
            float[] hit = stone(0.14, pitch[k]);
            int start = (int) (at[k] * RATE);
            for (int i = 0; i < hit.length && start + i < out.length; i++) {
                out[start + i] += hit[i] * (float) force[k];
            }
        }
        return finish(out, effectPeak(SoundEffect.DICE));
    }

    /** 洗牌：许多极短的噪声颗粒随机排布，模拟牌与牌快速摩擦。 */
    private static float[] shuffle() {
        int total = (int) (RATE * 0.46);
        float[] out = new float[total];
        Random random = new Random(987654321L);
        double cursor = 0.004;
        while (cursor < 0.44) {
            int start = (int) (cursor * RATE);
            int grain = (int) (RATE * (0.004 + random.nextDouble() * 0.006));
            double amplitude = 0.35 + random.nextDouble() * 0.65;
            double brightness = 0.55 + random.nextDouble() * 0.4;
            double previous = 0;
            for (int i = 0; i < grain && start + i < total; i++) {
                double white = random.nextDouble() * 2 - 1;
                double high = white - previous * brightness;
                previous = white;
                double shape = Math.sin(Math.PI * i / grain);
                out[start + i] += (float) (high * shape * amplitude);
            }
            cursor += 0.0035 + random.nextDouble() * 0.006;
        }
        return finish(out, effectPeak(SoundEffect.SHUFFLE));
    }

    /** 读秒：很短的金属滴答，音高固定、音量克制。 */
    private static float[] tick() {
        int total = (int) (RATE * 0.055);
        float[] out = new float[total];
        Random random = new Random(31L);
        for (int i = 0; i < total; i++) {
            double t = i / (double) RATE;
            double attack = 1 - Math.exp(-t / 0.0008);
            double tone = Math.sin(2 * Math.PI * 1320 * t) * Math.exp(-t / 0.009) * 0.6;
            double click = (random.nextDouble() * 2 - 1) * Math.exp(-t / 0.0015) * 0.35;
            out[i] = (float) ((tone + click) * attack);
        }
        return finish(out, effectPeak(SoundEffect.TICK));
    }

    /** 超时：两声下行提示，比读秒更明显但不刺耳。 */
    private static float[] timeout() {
        int total = (int) (RATE * 0.34);
        float[] out = new float[total];
        double[] freqs = {520, 392};
        double[] starts = {0.0, 0.15};
        for (int k = 0; k < freqs.length; k++) {
            int start = (int) (starts[k] * RATE);
            int length = (int) (RATE * 0.17);
            for (int i = 0; i < length && start + i < total; i++) {
                double t = i / (double) RATE;
                double attack = 1 - Math.exp(-t / 0.006);
                double wave = Math.sin(2 * Math.PI * freqs[k] * t)
                        + 0.25 * Math.sin(4 * Math.PI * freqs[k] * t);
                out[start + i] += (float) (wave * attack * Math.exp(-t / 0.10) * 0.5);
            }
        }
        return finish(out, effectPeak(SoundEffect.TIMEOUT));
    }

    private static float effectPeak(SoundEffect effect) {
        return 0.9f * effect.trim();
    }

    /** 归一化到目标峰值，并在结尾做 6ms 淡出，避免爆音。 */
    private static float[] finish(float[] samples, float targetPeak) {
        float peak = 0f;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        if (peak < 1.0e-6f) {
            return samples;
        }
        float scale = targetPeak / peak;
        int fade = Math.min(samples.length, (int) (RATE * 0.006));
        for (int i = 0; i < samples.length; i++) {
            float value = samples[i] * scale;
            int remaining = samples.length - i;
            if (remaining < fade) {
                value *= remaining / (float) fade;
            }
            samples[i] = value;
        }
        return samples;
    }
}
