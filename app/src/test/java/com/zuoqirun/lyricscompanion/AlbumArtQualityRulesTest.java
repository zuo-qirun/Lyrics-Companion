package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Covers the "is this bitmap a usable cover" decisions for issue #199. */
public final class AlbumArtQualityRulesTest {

    @Test
    public void rejectsIconsBelowCoverSize() {
        assertFalse(AlbumArtQualityRules.usableSize(48, 48));
        assertFalse(AlbumArtQualityRules.usableSize(512, 96 - 1));
        assertTrue(AlbumArtQualityRules.usableSize(96, 96));
        assertTrue(AlbumArtQualityRules.usableSize(500, 500));
    }

    @Test
    public void rejectsBlackPlaceholder() {
        int[] black = new int[36];
        for (int i = 0; i < black.length; i++) black[i] = 0xff000000;
        assertFalse(AlbumArtQualityRules.usablePixels(black));
    }

    @Test
    public void rejectsSingleColourBlock() {
        int[] grey = new int[36];
        for (int i = 0; i < grey.length; i++) grey[i] = 0xff5a5a5a;
        assertFalse(AlbumArtQualityRules.usablePixels(grey));
    }

    @Test
    public void acceptsRealLookingCover() {
        int[] cover = new int[36];
        for (int i = 0; i < cover.length; i++) {
            cover[i] = (i % 2 == 0) ? 0xffef8b2c : 0xff2b3f8c;
        }
        assertTrue(AlbumArtQualityRules.usablePixels(cover));
    }

    @Test
    public void treatsEmptySamplesAsUnusable() {
        assertFalse(AlbumArtQualityRules.usablePixels(null));
        assertFalse(AlbumArtQualityRules.usablePixels(new int[0]));
    }
}
