package com.zuoqirun.lyricscompanion;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class AppearancePresetsTest {
    @Test public void islandFitsNarrowDisplaysAndCapsOnWideScreens() {
        assertEquals("island", AppearancePresets.style(4));
        assertEquals(180, AppearancePresets.widthDp(4, 160));
        assertEquals(260, AppearancePresets.widthDp(4, 260));
        assertEquals(360, AppearancePresets.widthDp(4, 1280));
        assertEquals(64, AppearancePresets.heightDp(4, 720));
    }

    @Test public void islandControlPreferenceIsScopedToStyleAndScreen() {
        String key = AppPreferences.KEY_ISLAND_CONTROLS;
        org.junit.Assert.assertTrue(AppPreferences.isStyleScopedKey(key));
        org.junit.Assert.assertNotEquals(AppPreferences.styleScopedKey(key, false, "island"),
                AppPreferences.styleScopedKey(key, true, "island"));
    }

    @Test public void galleryKeepsExistingFullscreenAndHudRecipes() {
        assertEquals("pure", AppearancePresets.style(0));
        assertEquals("refined", AppearancePresets.style(1));
        assertEquals("compact", AppearancePresets.style(2));
        assertEquals("pure", AppearancePresets.style(3));
        assertEquals(1024, AppearancePresets.widthDp(2, 1280));
        assertEquals(144, AppearancePresets.heightDp(2, 720));
        assertEquals(1280, AppearancePresets.widthDp(1, 1280));
        assertEquals(720, AppearancePresets.heightDp(0, 720));
    }
}
