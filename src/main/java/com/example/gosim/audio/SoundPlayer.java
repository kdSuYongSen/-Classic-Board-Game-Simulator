package com.example.gosim.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.ArrayList;
import java.util.List;

/**
 * 音效播放器：独立的声卡通道，与背景音乐互不影响（关掉音乐仍能听到落子声）。
 * <p>按需启动线程，声音放完约半秒后自动关闭通道释放设备；没有声卡时静默降级。</p>
 */
public final class SoundPlayer implements AutoCloseable {

    private static final int FRAMES = 512;
    private static final int MAX_VOICES = 12;

    private final AudioFormat format = new AudioFormat(MusicRenderer.SAMPLE_RATE, 16, 2, true, false);
    private final Object lock = new Object();
    private final List<Voice> voices = new ArrayList<>();

    private volatile boolean available = true;
    private volatile String error = "";
    private boolean running;
    private Thread thread;
    private SourceDataLine line;

    /** 叠加播放一个音效（可同时响多个，例如连点时）。 */
    public void play(float[] clip, float gain) {
        if (clip == null || clip.length == 0 || gain <= 0f) {
            return;
        }
        synchronized (lock) {
            if (voices.size() >= MAX_VOICES) {
                voices.remove(0);
            }
            voices.add(new Voice(clip, gain));
            if (!running) {
                running = true;
                thread = new Thread(this::loop, "gosim-sfx");
                thread.setDaemon(true);
                thread.start();
            }
        }
    }

    public boolean available() {
        return available;
    }

    public String error() {
        return error;
    }

    private void loop() {
        SourceDataLine opened;
        try {
            opened = AudioSystem.getSourceDataLine(format);
            opened.open(format, MusicRenderer.SAMPLE_RATE / 8);
            opened.start();
            available = true;
            error = "";
        } catch (Exception e) {
            available = false;
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            synchronized (lock) {
                voices.clear();
                running = false;
            }
            return;
        }
        line = opened;

        float[] mix = new float[FRAMES * 2];
        byte[] bytes = new byte[FRAMES * 4];
        int silentBlocks = 0;

        try {
            while (true) {
                boolean empty;
                synchronized (lock) {
                    empty = voices.isEmpty();
                    if (empty) {
                        silentBlocks++;
                    } else {
                        silentBlocks = 0;
                    }
                    if (empty && silentBlocks > 40) {
                        running = false;
                        break;
                    }
                    mixVoices(mix);
                }
                encode(mix, bytes);
                line.write(bytes, 0, bytes.length);
            }
        } catch (Exception e) {
            if (running) {
                available = false;
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
        } finally {
            synchronized (lock) {
                running = false;
                voices.clear();
            }
            closeLine();
        }
    }

    private void mixVoices(float[] mix) {
        for (int i = 0; i < FRAMES; i++) {
            float sample = 0f;
            for (Voice voice : voices) {
                sample += voice.next();
            }
            sample = (float) Math.tanh(sample);
            mix[i * 2] = sample;
            mix[i * 2 + 1] = sample;
        }
        voices.removeIf(Voice::done);
    }

    private static void encode(float[] mix, byte[] bytes) {
        for (int i = 0; i < mix.length; i++) {
            int value = Math.round(mix[i] * 32767f);
            value = Math.max(-32768, Math.min(32767, value));
            bytes[i * 2] = (byte) (value & 0xFF);
            bytes[i * 2 + 1] = (byte) ((value >> 8) & 0xFF);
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
                // 关闭失败不影响后续（下次会重新开一条）
            }
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            voices.clear();
        }
        closeLine();
    }

    /** 一个正在发声的音效实例。 */
    private static final class Voice {
        private final float[] clip;
        private final float gain;
        private int position;

        Voice(float[] clip, float gain) {
            this.clip = clip;
            this.gain = gain;
        }

        float next() {
            if (position >= clip.length) {
                return 0f;
            }
            return clip[position++] * gain;
        }

        boolean done() {
            return position >= clip.length;
        }
    }
}
