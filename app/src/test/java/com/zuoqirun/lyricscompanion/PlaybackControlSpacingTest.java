package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** issue #194：播放按钮间距按百分比缩放，上下限与面板共用同一套夹取规则。 */
public class PlaybackControlSpacingTest {

    @Test
    public void appliesPercentWithinRange() {
        assertEquals(100f, LyricsPanelView.scaledSpacing(100f, 100), 0.0001f);
        assertEquals(150f, LyricsPanelView.scaledSpacing(100f, 150), 0.0001f);
        assertEquals("上限 180%", 180f, LyricsPanelView.scaledSpacing(100f, 900), 0.0001f);
        assertEquals("下限 60%", 60f, LyricsPanelView.scaledSpacing(100f, 1), 0.0001f);
    }

    @Test
    public void keepsStyleSpacingWhenPercentIsDefault() {
        float spacing = 14f * 3.1f;
        assertEquals(spacing, LyricsPanelView.scaledSpacing(spacing, 100), 0.0001f);
    }
}
