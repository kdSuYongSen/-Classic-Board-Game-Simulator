package com.example.gosim.audio;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 背景音乐是纯计算渲染，可以直接对采样与小节做断言，不需要声卡。 */
class MusicRendererTest {

    private static final int FRAMES = 1024;

    private static float[] renderSeconds(MusicRenderer renderer, int seconds) {
        int total = MusicRenderer.SAMPLE_RATE * seconds;
        float[] out = new float[total * 2];
        float[] block = new float[FRAMES * 2];
        for (int pos = 0; pos < total; pos += FRAMES) {
            int frames = Math.min(FRAMES, total - pos);
            float[] tmp = new float[frames * 2];
            renderer.render(tmp, frames);
            System.arraycopy(tmp, 0, out, pos * 2, frames * 2);
        }
        return out;
    }

    @Test
    void rendersAudibleButNotClippingAudio() {
        float[] samples = renderSeconds(new MusicRenderer(MusicStyle.LOBBY, 7L), 4);

        double peak = 0;
        double energy = 0;
        for (float sample : samples) {
            assertTrue(Float.isFinite(sample), "sample must be finite");
            peak = Math.max(peak, Math.abs(sample));
            energy += sample * sample;
        }
        double rms = Math.sqrt(energy / samples.length);

        assertTrue(peak > 0.2, "music should be audible, peak=" + peak);
        assertTrue(peak <= 0.999, "output must stay within range, peak=" + peak);
        assertTrue(rms > 0.02, "music should not be near-silent, rms=" + rms);
    }

    @Test
    void sameSeedRendersIdenticalAudio() {
        MusicRenderer a = new MusicRenderer(MusicStyle.GAME, 12345L);
        MusicRenderer b = new MusicRenderer(MusicStyle.GAME, 12345L);

        float[] first = new float[FRAMES * 2];
        float[] second = new float[FRAMES * 2];
        for (int i = 0; i < 40; i++) {
            a.render(first, FRAMES);
            b.render(second, FRAMES);
            for (int j = 0; j < first.length; j++) {
                assertEquals(first[j], second[j], 1.0e-6f, "block " + i + " sample " + j);
            }
        }
    }

    @Test
    void switchingStyleKeepsRenderingSmoothly() {
        MusicRenderer renderer = new MusicRenderer(MusicStyle.LOBBY, 99L);
        renderSeconds(renderer, 1);
        renderer.setStyle(MusicStyle.GAME);
        float[] samples = renderSeconds(renderer, 2);

        double peak = 0;
        for (float sample : samples) {
            assertTrue(Float.isFinite(sample));
            peak = Math.max(peak, Math.abs(sample));
        }
        assertTrue(peak <= 0.999);
    }

    @Test
    void composerStaysInsideThePentatonicScale() {
        // D 宫五声相对 C 的音级：2 4 6 9 11
        List<Integer> allowed = List.of(2, 4, 6, 9, 11);
        for (MusicStyle style : MusicStyle.values()) {
            PentatonicComposer composer = new PentatonicComposer(style, 2026L);
            for (int bar = 0; bar < 40; bar++) {
                for (PentatonicComposer.Note note : composer.bar(bar)) {
                    assertTrue(allowed.contains(Math.floorMod(note.midi(), 12)),
                            "note " + note.midi() + " is outside the scale");
                    assertTrue(note.midi() >= 40 && note.midi() <= 90, "note out of range: " + note.midi());
                    assertTrue(note.velocity() > 0f && note.velocity() <= 1f);
                    assertTrue(note.startBeat() >= 0 && note.startBeat() < 4);
                }
            }
        }
    }

    @Test
    void eachBarAlwaysStartsWithANote() {
        for (MusicStyle style : MusicStyle.values()) {
            PentatonicComposer composer = new PentatonicComposer(style, 5L);
            for (int bar = 0; bar < 30; bar++) {
                boolean hasDownbeat = composer.bar(bar).stream()
                        .anyMatch(note -> note.startBeat() == 0.0);
                assertTrue(hasDownbeat, "bar " + bar + " of " + style + " should have a downbeat");
            }
        }
    }

    @Test
    void volumeMappingIsMonotonicAndSilentAtZero() {
        assertEquals(0f, MusicController.gainFor(0), 1.0e-6);
        float previous = -1f;
        for (int volume = 0; volume <= 100; volume += 10) {
            float gain = MusicController.gainFor(volume);
            assertTrue(gain > previous, "gain should grow with volume at " + volume);
            assertTrue(gain <= 1f);
            previous = gain;
        }
        assertEquals(MusicController.gainFor(100), MusicController.gainFor(140), 1.0e-6, "clamped above 100");
    }

    @Test
    void stylesHaveSensibleTempo() {
        for (MusicStyle style : MusicStyle.values()) {
            assertTrue(style.bpm() >= 40 && style.bpm() <= 120);
            assertTrue(style.barSeconds() > 1.5 && style.barSeconds() < 7);
            assertTrue(style.trim() > 0 && style.trim() <= 1.2f);
        }
        assertTrue(MusicStyle.GAME.bpm() > MusicStyle.LOBBY.bpm());
    }
}
