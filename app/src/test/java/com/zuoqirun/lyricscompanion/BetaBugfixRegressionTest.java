package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Paint;

import org.junit.Test;

/**
 * 2026-11-28 三个 beta bug 的回归测试：#199 封面失败后不再重试、#201 复合歌手在规范元数据上误伤、
 * #207 换行块每行写死左对齐。
 */
public class BetaBugfixRegressionTest {

    @Test public void albumArtRetryBacksOffAndStopsGrowing() {
        assertEquals(15_000L, MusicStateStore.albumArtRetryDelayMs(0));
        assertEquals(15_000L, MusicStateStore.albumArtRetryDelayMs(1));
        assertEquals(30_000L, MusicStateStore.albumArtRetryDelayMs(2));
        assertEquals(60_000L, MusicStateStore.albumArtRetryDelayMs(3));
        assertEquals(240_000L, MusicStateStore.albumArtRetryDelayMs(5));
        assertEquals(300_000L, MusicStateStore.albumArtRetryDelayMs(8));
        assertEquals(300_000L, MusicStateStore.albumArtRetryDelayMs(99));
    }

    @Test public void compositeIdentityOnlyTrustsStrongSeparatorsInTheGenericBucket() {
        assertTrue(MusicStateStore.compositeArtistUsesStrongSeparator("稻香 - 周杰伦"));
        assertTrue(MusicStateStore.compositeArtistUsesStrongSeparator("稻香 — 周杰伦"));
        assertTrue(MusicStateStore.compositeArtistUsesStrongSeparator("稻香·周杰伦"));
        assertTrue(MusicStateStore.compositeArtistUsesStrongSeparator("稻香 | 周杰伦"));
        assertTrue(MusicStateStore.compositeArtistUsesStrongSeparator("稻香：周杰伦"));
        // 裸 - / | 可能只是多位歌手或名字本身，不足以说明歌手栏塞的是「歌名 - 歌手」。
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("周杰伦/费玉清"));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("周杰伦-费玉清"));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("A-Lin"));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("AC/DC"));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("周杰伦"));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator(""));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator(null));
        // 解析函数本身保持原样：既有强分隔符也有裸分隔符（历史行为，单独测试见 MusicAppRegistryTest）。
        assertEquals("稻香", MusicStateStore.titleFromCompositeArtist("稻香/周杰伦"));
    }

    @Test public void onlyKnownLiveTitleChannelsKeepTheRawTitleAsLyric() {
        assertTrue(MusicStateStore.sourceKeepsLyricInTitle("soda"));
        assertTrue(MusicStateStore.sourceKeepsLyricInTitle("bluetooth"));
        assertTrue(MusicStateStore.sourceKeepsLyricInTitle("dftc_media"));
        assertFalse(MusicStateStore.sourceKeepsLyricInTitle("media"));
        assertFalse(MusicStateStore.sourceKeepsLyricInTitle(""));
        assertFalse(MusicStateStore.sourceKeepsLyricInTitle(null));
    }

    @Test public void wrappedLinesFollowTheChosenAlignment() {
        assertEquals(0f, LyricsPanelView.wrappedLineOffset(120f, Paint.Align.LEFT), 0.001f);
        assertEquals(60f, LyricsPanelView.wrappedLineOffset(120f, Paint.Align.CENTER), 0.001f);
        assertEquals(120f, LyricsPanelView.wrappedLineOffset(120f, Paint.Align.RIGHT), 0.001f);
        assertEquals(0f, LyricsPanelView.wrappedLineOffset(120f, null), 0.001f);
        assertEquals(0f, LyricsPanelView.wrappedLineOffset(0f, Paint.Align.CENTER), 0.001f);
    }
}
