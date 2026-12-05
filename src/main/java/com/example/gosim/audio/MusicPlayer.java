package com.example.gosim.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

/**
 * 背景音乐播放线程：把 {@link MusicRenderer} 的浮点采样转成 16bit 立体声写入声卡。
 * <p>没有声卡、被独占或系统禁用音频时不会抛给界面，只是标记不可用并安静退出。</p>
 */
public final class MusicPlayer implements AutoCloseable {

    private static final int FRAMES = 1024;
    private static final long SEED = 20261201L;

    private final AudioFormat format = new AudioFormat(MusicRenderer.SAMPLE_RATE, 16, 2, true, false);

    private volatile boolean running;
    private volatile boolean available = true;
    private volatile String error = "";
    private volatile MusicStyle style = MusicStyle.LOBBY;
    private volatile float gain = 0f;
    private volatile float targetGain = 0f;

    private Thread thread;
    private SourceDataLine line;

    /** 开始（或切到）某个场景；已在播放时只换曲风与音量，不重启线程。 */
    public synchronized void play(MusicStyle next, float volume) {
        this.style = next;
        this.targetGain = clamp(volume);
        if (running) {
            return;
        }
        running = true;
        thread = new Thread(this::loop, "gosim-music");
        thread.setDaemon(true);
        thread.start();
    }

    /** 立即停止（内部会先做一小段淡出，避免咔哒声）。 */
    public synchronized void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(900);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
        closeLine();
    }

    public void setVolume(float volume) {
        targetGain = clamp(volume);
    }

    public boolean running() {
        return running;
    }

    public boolean available() {
        return available;
    }

    public String error() {
        return error;
    }

    private void loop() {
        try {
            SourceDataLine opened = AudioSystem.getSourceDataLine(format);
            opened.open(format, MusicRenderer.SAMPLE_RATE / 4);
            opened.start();
            line = opened;
            available = true;
            error = "";
        } catch (Exception e) {
            available = false;
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            running = false;
            return;
        }

        MusicRenderer renderer = new MusicRenderer(style, SEED);
        float[] samples = new float[FRAMES * 2];
        byte[] bytes = new byte[FRAMES * 4];
        float current = 0f;

        try {
            while (running) {
                if (renderer.style() != style) {
                    renderer.setStyle(style);
                }
                current += (targetGain - current) * 0.06f;
                if (Math.abs(targetGain - current) < 1.0e-4f) {
                    current = targetGain;
                }
                renderer.render(samples, FRAMES);
                encode(samples, bytes, current);
                line.write(bytes, 0, bytes.length);
            }
            // 退出前淡出约 300ms
            for (int step = 0; step < 12 && line != null; step++) {
                current *= 0.72f;
                renderer.render(samples, FRAMES);
                encode(samples, bytes, current);
                line.write(bytes, 0, bytes.length);
            }
        } catch (Exception e) {
            if (running) {
                available = false;
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
        } finally {
            closeLine();
        }
    }

    private static void encode(float[] samples, byte[] bytes, float gain) {
        for (int i = 0; i < samples.length; i++) {
            int value = Math.round(samples[i] * gain * 32767f);
            value = Math.max(-32768, Math.min(32767, value));
            int index = i * 2;
            bytes[index] = (byte) (value & 0xFF);
            bytes[index + 1] = (byte) ((value >> 8) & 0xFF);
        }
    }

    private void closeLine() {
        SourceDataLine current = line;
        line = null;
        if (current != null) {
            try {
                current.stop();
                current.flush();
                current.close();
            } catch (RuntimeException ignored) {
                // 关闭失败无所谓，进程退出时系统会回收
            }
        }
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    @Override
    public void close() {
        stop();
    }
}
