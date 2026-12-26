package com.zuoqirun.lyricscompanion;

import org.junit.Test;
import static org.junit.Assert.*;

public class DisplayChangesTest {
    @Test public void hiddenLegacyValuesAlwaysLeaveAnExit() {
        assertEquals("fade", OverlayPolicy.closeMode("hidden"));
        assertEquals("auto_fade", OverlayPolicy.closeMode("auto_hide"));
        assertEquals("always", OverlayPolicy.closeMode("always"));
        assertEquals("fade", OverlayPolicy.closeMode(null));
    }

    @Test public void stripCanFollowOrIgnoreMainVisibility() {
        assertFalse(OverlayPolicy.visible("follow", true, true));
        assertTrue(OverlayPolicy.visible("playing", true, true));
        assertFalse(OverlayPolicy.visible("playing", false, false));
        assertFalse(OverlayPolicy.visible("follow_playing", true, true));
        assertFalse(OverlayPolicy.visible("follow_playing", false, false));
        assertTrue(OverlayPolicy.visible("always", true, false));
        assertFalse(OverlayPolicy.visible("unknown", true, false));
    }

    @Test public void timesRetainMinutesAcrossMidnight() {
        assertEquals("18:30", DayNightSchedule.format(1110));
        assertEquals("06:30", DayNightSchedule.format(390));
        assertFalse(DayNightSchedule.isDarkMinute(1109, 1110, 390));
        assertTrue(DayNightSchedule.isDarkMinute(1110, 1110, 390));
        assertTrue(DayNightSchedule.isDarkMinute(389, 1110, 390));
        assertFalse(DayNightSchedule.isDarkMinute(390, 1110, 390));
        assertFalse(DayNightSchedule.isDarkMinute(389, 390, 390));
    }

    @Test public void mediaDoesNotSplitArtistPunctuation() {
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("羽·泉"));
        assertFalse(MusicStateStore.compositeArtistUsesStrongSeparator("羽 • 泉"));
        assertTrue(MusicStateStore.compositeArtistUsesStrongSeparator("稻香·周杰伦"));
        assertTrue(MusicStateStore.titleIncludesArtist("最美 - 羽·泉", "羽·泉"));
        assertFalse(MusicStateStore.titleIncludesArtist("最美", "羽·泉"));
    }

    @Test public void pureLayoutReservesWrappedArtistAndTitleBeforeLyrics() {
        float weight = PureLyricLayout.headingWeight(2, 2, 0.8f);
        float size = PureLyricLayout.fitWithHeading(50, 120, 1, 0, false, 1f, weight);
        assertEquals(120f, size * (weight + 1f), 0.001f);
        assertEquals(0f, PureLyricLayout.headingWeight(0, 0, 1f), 0f);
        assertTrue(weight > PureLyricLayout.headingWeight(2, 0, 0f));
    }

    @Test public void artistCanBeShownWithoutATitle() {
        assertEquals("歌手", LyricPlaceholderRules.heading("", "歌手", true));
        assertEquals("歌名 · 歌手", LyricPlaceholderRules.heading("歌名", "歌手", true));
        assertEquals("歌名", LyricPlaceholderRules.heading("歌名", "歌手", false));
    }

    @Test public void privateFoldersAndAppSelectionStayLocal() {
        assertFalse(ConfigurationCodec.shareableKey(LocalPhotos.TREE));
        assertFalse(ConfigurationCodec.shareableKey(SceneRules.key(true, "app.package")));
        assertFalse(ConfigurationCodec.shareableKey("label_matching_secondary"));
        assertNotEquals(SceneRules.key(true, "app"), SceneRules.key(false, "app"));
    }

    @Test public void memoryHasIndependentScreenStyleDirectionAndSlot() {
        String key = SceneRules.memory(false, "pure", true, 1);
        assertNotEquals(key, SceneRules.memory(true, "pure", true, 1));
        assertNotEquals(key, SceneRules.memory(false, "amll", true, 1));
        assertNotEquals(key, SceneRules.memory(false, "pure", false, 1));
        assertNotEquals(key, SceneRules.memory(false, "pure", true, 2));
    }

    @Test public void directoryUsesExactArtistNameWithOptionalNumericSuffix() {
        assertEquals("a-lin", LocalPhotos.artist("A-Lin-01.JPG"));
        assertEquals("羽·泉", LocalPhotos.artist("羽·泉_02.webp"));
        assertEquals("artist", LocalPhotos.artist("Artist.png"));
        assertEquals("", LocalPhotos.artist("Artist.mov"));
    }
}
