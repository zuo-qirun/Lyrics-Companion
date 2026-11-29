package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 共用面板开关的取值优先级（issue #197 的重构）。 */
public class PanelSwitchDefaultsTest {
    @Test
    public void sharedValueWinsOverLegacy() {
        assertFalse(PanelSwitchDefaults.resolve(Boolean.FALSE, Boolean.TRUE, true));
        assertTrue(PanelSwitchDefaults.resolve(Boolean.TRUE, Boolean.FALSE, false));
    }

    @Test
    public void legacyValueUsedWhenSharedWasNeverSet() {
        assertFalse(PanelSwitchDefaults.resolve(null, Boolean.FALSE, true));
        assertTrue(PanelSwitchDefaults.resolve(null, Boolean.TRUE, false));
    }

    @Test
    public void fallbackUsedWhenNothingWasEverStored() {
        assertTrue(PanelSwitchDefaults.resolve(null, null, true));
        assertFalse(PanelSwitchDefaults.resolve(null, null, false));
    }

    @Test
    public void metadataFallbackKeepsNewUsersVisible() {
        // 没设过「歌名与歌手」时默认显示，只有老合并开关被关掉过才跟着关。
        assertTrue(PanelSwitchDefaults.metadataFallback(null));
        assertTrue(PanelSwitchDefaults.metadataFallback(Boolean.TRUE));
        assertFalse(PanelSwitchDefaults.metadataFallback(Boolean.FALSE));
    }
}
