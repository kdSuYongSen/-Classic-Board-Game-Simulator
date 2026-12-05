package com.example.gosim.audio;

/**
 * 一个拨弦声部（Karplus-Strong）：用一段噪声填满延时环，再按周期取平均衰减，
 * 听感接近古筝/琵琶的拨弦，成本极低且不需要采样文件。
 */
final class PluckedString {

    private final float[] ring;
    /** 每个声部自带噪声源，保证同样输入产出同样音频（便于测试与复现）。 */
    private final java.util.Random noise;
    private int length;
    private int pos;
    private boolean active;
    private float damp;
    private float panL;
    private float panR;

    PluckedString(int maxLength, long seed) {
        this.ring = new float[maxLength];
        this.noise = new java.util.Random(seed);
    }

    /**
     * 拨响一个音。
     *
     * @param frequency 频率（Hz）
     * @param velocity  力度 0..1
     * @param sampleRate 采样率
     * @param pan       声像 -1（左）..1（右）
     */
    void pluck(double frequency, float velocity, int sampleRate, float pan) {
        int n = (int) Math.round(sampleRate / Math.max(20.0, frequency));
        length = Math.max(2, Math.min(ring.length - 1, n));
        // 音越低，环越长、衰减越慢；高音自然变短，符合拨弦直觉
        damp = (float) Math.min(0.9985, 0.994 + 0.004 * Math.min(1.0, 220.0 / Math.max(40.0, frequency)));

        float seed = Math.max(0.0001f, velocity);
        for (int i = 0; i < length; i++) {
            ring[i] = (noise.nextFloat() * 2 - 1) * seed;
        }
        // 起音先做一次平滑，去掉白噪声的沙沙感
        for (int i = 1; i < length; i++) {
            ring[i] = (ring[i] + ring[i - 1]) * 0.5f;
        }
        pos = 0;
        active = true;

        double angle = (Math.max(-1f, Math.min(1f, pan)) + 1) * Math.PI / 4;
        panL = (float) Math.cos(angle);
        panR = (float) Math.sin(angle);
    }

    boolean active() {
        return active;
    }

    float left() {
        return panL;
    }

    float right() {
        return panR;
    }

    /** 取下一个采样；声部衰减到听不见时自动停止，供声部池回收。 */
    float next() {
        if (!active) {
            return 0f;
        }
        float a = ring[pos];
        float b = ring[(pos + 1) % length];
        float y = (a + b) * 0.5f * damp;
        ring[pos] = y;
        pos = (pos + 1) % length;
        if (Math.abs(y) < 1.0e-4f && Math.abs(a) < 1.0e-4f) {
            active = false;
        }
        return y;
    }
}
