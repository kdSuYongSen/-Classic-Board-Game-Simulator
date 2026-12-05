package com.example.gosim.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 音效是现场合成的，直接对采样做断言：长度、峰值、淡出、可复现。 */
class SoundBankTest {

    @Test
    void everyEffectHasReasonableLengthAndPeak() {
        for (SoundEffect effect : SoundEffect.values()) {
            float[] clip = SoundBank.clip(effect);
            double seconds = clip.length / (double) MusicRenderer.SAMPLE_RATE;
            assertTrue(seconds > 0.05 && seconds < 0.5, effect + " length " + seconds);

            double peak = 0;
            for (float sample : clip) {
                assertTrue(Float.isFinite(sample), effect + " has non-finite sample");
                assertTrue(Math.abs(sample) <= 1f, effect + " sample out of range");
                peak = Math.max(peak, Math.abs(sample));
            }
            assertEquals(0.9 * effect.trim(), peak, 0.03, effect + " peak");
            assertTrue(peak > 0.4, effect + " should be clearly audible");
        }
    }

    @Test
    void clipsFadeOutToSilence() {
        for (SoundEffect effect : SoundEffect.values()) {
            float[] clip = SoundBank.clip(effect);
            assertTrue(Math.abs(clip[clip.length - 1]) < 0.02, effect + " should fade out");
        }
    }

    @Test
    void renderingIsDeterministicAndCached() {
        SoundBank.clearCache();
        float[] first = SoundBank.render(SoundEffect.STONE);
        float[] second = SoundBank.render(SoundEffect.STONE);
        assertEquals(first.length, second.length);
        for (int i = 0; i < first.length; i++) {
            assertEquals(first[i], second[i], 1.0e-7f, "sample " + i);
        }
        assertSame(SoundBank.clip(SoundEffect.STONE), SoundBank.clip(SoundEffect.STONE),
                "cache should return the same array");
    }

    @Test
    void captureIsLongerAndHeavierThanASingleStone() {
        assertTrue(SoundBank.clip(SoundEffect.CAPTURE).length > SoundBank.clip(SoundEffect.STONE).length);
    }

    @Test
    void gainMappingIsMonotonic() {
        assertEquals(0f, SoundController.gainFor(0), 1.0e-6);
        float previous = -1f;
        for (int volume = 0; volume <= 100; volume += 10) {
            float gain = SoundController.gainFor(volume);
            assertTrue(gain > previous, "gain should grow at " + volume);
            assertTrue(gain <= 1f);
            previous = gain;
        }
        assertEquals(SoundController.gainFor(100), SoundController.gainFor(150), 1.0e-6);
    }
}
