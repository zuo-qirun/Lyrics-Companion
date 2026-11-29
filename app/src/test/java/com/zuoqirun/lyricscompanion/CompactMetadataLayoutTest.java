package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** issue #197：紧凑样式关掉封面后，歌名 / 歌手占的那一块版面该怎么算。 */
public class CompactMetadataLayoutTest {

    private static final float EPS = 0.001f;

    @Test
    public void blockHeightAddsTitleGapAndArtist() {
        assertEquals(22f, CompactMetadataLayout.blockHeight(10.5f, 3f, 8.5f), EPS);
    }

    @Test
    public void blockHeightIgnoresNegativeParts() {
        assertEquals(0f, CompactMetadataLayout.blockHeight(-10f, -3f, -8f), EPS);
        assertEquals(12f, CompactMetadataLayout.blockHeight(9f, -5f, 3f), EPS);
    }

    @Test
    public void lyricTopSitsBelowTheMetadataBlock() {
        float block = CompactMetadataLayout.blockHeight(10.5f, 3f, 8.5f);
        assertEquals(12f + 22f + 3f, CompactMetadataLayout.lyricTop(12f, block, 3f), EPS);
    }

    @Test
    public void lyricTopFallsBackToPaddingOnNegativeInput() {
        assertEquals(12f, CompactMetadataLayout.lyricTop(12f, -4f, -6f), EPS);
    }
}
