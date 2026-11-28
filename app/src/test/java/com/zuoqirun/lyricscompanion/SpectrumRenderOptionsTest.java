package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** issue #191：把 32 段分析结果重采样到用户选的段数。 */
public class SpectrumRenderOptionsTest {

    @Test
    public void resampleKeepsPeaksWhenBandsAreReduced() {
        float[] levels = new float[SpectrumMath.BAND_COUNT];
        for (int i = 0; i < levels.length; i++) levels[i] = i / (float) (levels.length - 1);
        float[] out = new float[16];
        SpectrumMath.resample(levels, out);
        for (int i = 0; i < out.length; i++) {
            assertEquals((2 * i + 1) / (float) (levels.length - 1), out[i], 0.0001f);
        }
    }

    @Test
    public void resampleInterpolatesWhenBandsAreIncreased() {
        float[] levels = new float[16];
        for (int i = 0; i < levels.length; i++) levels[i] = i / (float) (levels.length - 1);
        float[] out = new float[SpectrumMath.BAND_COUNT];
        SpectrumMath.resample(levels, out);
        assertEquals(0f, out[0], 0.0001f);
        assertEquals(1f, out[out.length - 1], 0.0001f);
        assertEquals(1f / 31f, out[1], 0.0001f);
        for (float value : out) {
            assertTrue(value >= 0f && value <= 1f);
        }
    }

    @Test
    public void resampleCopiesWhenBandCountMatches() {
        float[] levels = {0.1f, 0.7f, 0.3f};
        float[] out = new float[levels.length];
        SpectrumMath.resample(levels, out);
        assertEquals(levels[0], out[0], 0f);
        assertEquals(levels[1], out[1], 0f);
        assertEquals(levels[2], out[2], 0f);
    }
}
