package com.zuoqirun.lyricscompanion;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class SettingsCatalogTest {
    private static final class Values implements SettingsCatalog.Values {
        final Map<String, String> entries = new HashMap<>();
        boolean secondary;
        @Override public boolean secondary() { return secondary; }
        @Override public boolean enabled(String key) { return "true".equals(entries.get(key)); }
        @Override public String choice(String key) { return entries.get(key); }
    }

    @Test public void searchAcceptsUserVocabularyAndMultipleTerms() {
        assertTrue(SettingsCatalog.matches("背景不透明度", "常用调整", "透明度"));
        assertTrue(SettingsCatalog.matches("长句显示方式（换行）", "文字与排版", "回车"));
        assertTrue(SettingsCatalog.matches("字号", "常用调整", "字体大小"));
        assertTrue(SettingsCatalog.matches("封面背景柔化", "背景与封面", "封面 背景"));
        assertTrue(SettingsCatalog.matches("Folia 帧率", "动效", "FOLIA"));
        assertFalse(SettingsCatalog.matches("背景不透明度", "常用调整", "封面 透明度"));
    }

    @Test public void scopeLabelsSeparateGlobalScreenAndStyleSettings() {
        assertEquals("所有屏幕", SettingsCatalog.scope(AppPreferences.KEY_PLAYBACK_FADE));
        assertEquals("所有屏幕", SettingsCatalog.scope(AppPreferences.KEY_LYRIC_CACHE_LIMIT_MB));
        assertEquals("本屏 · 所有样式", SettingsCatalog.scope(AppPreferences.KEY_LYRIC_OFFSET));
        assertEquals("本屏 · 当前样式", SettingsCatalog.scope(AppPreferences.KEY_TEXT_SCALE));
        assertEquals("本屏 · 紧凑样式", SettingsCatalog.scope(AppPreferences.KEY_COMPACT_PANEL_WIDTH_DP));
        assertEquals("当前歌曲 · 所有屏幕", SettingsCatalog.scope(SettingsCatalog.TRACK_OFFSET));
    }

    @Test public void customRowCountIsOnlyOfferedToRenderersThatUseIt() {
        assertEquals("", SettingsCatalog.unsupportedReason(AppPreferences.KEY_STYLE_LYRIC_LINES, "default"));
        assertEquals("", SettingsCatalog.unsupportedReason(AppPreferences.KEY_STYLE_LYRIC_LINES, "pure"));
        for (String style : new String[]{"compact", "refined", "amll", "pip", "island", "custom", "folia"}) {
            assertFalse(style, SettingsCatalog.unsupportedReason(AppPreferences.KEY_STYLE_LYRIC_LINES, style).isEmpty());
        }
    }

    @Test public void previousLineScaleAndOpacityFollowSeparateRendererCapabilities() {
        assertFalse(SettingsCatalog.unsupportedReason(AppPreferences.KEY_PREVIOUS_LYRIC_SCALE, "pure").isEmpty());
        assertEquals("", SettingsCatalog.unsupportedReason(AppPreferences.KEY_PREVIOUS_LYRIC_OPACITY, "pure"));
        assertEquals("", SettingsCatalog.unsupportedReason(AppPreferences.KEY_PREVIOUS_LYRIC_OPACITY, "amll"));
        assertFalse(SettingsCatalog.unsupportedReason(AppPreferences.KEY_PREVIOUS_LYRIC_OPACITY, "compact").isEmpty());
    }

    @Test public void changingBackgroundRevealsOnlyItsOwnParameters() {
        Values values = new Values();
        values.entries.put(AppPreferences.KEY_REFINED_BACKGROUND_TYPE, "solid");
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_STARFIELD_FPS, "compact", values).isEmpty());
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_COVER_FADE_LENGTH, "compact", values).isEmpty());
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_STYLE_BLUR, "compact", values).isEmpty());
        values.entries.put(AppPreferences.KEY_REFINED_BACKGROUND_TYPE, "starfield");
        assertEquals("", SettingsCatalog.unavailableReason(AppPreferences.KEY_STARFIELD_FPS, "compact", values));
        values.entries.put(AppPreferences.KEY_REFINED_BACKGROUND_TYPE, "cover_fade");
        assertEquals("", SettingsCatalog.unavailableReason(AppPreferences.KEY_COVER_FADE_LENGTH, "compact", values));
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_COVER_FADE_LENGTH, "island", values).isEmpty());
    }

    @Test public void disabledFeaturesHideParametersWithoutAlteringValues() {
        Values values = new Values();
        String key = AppPreferences.KEY_LIVE_LYRIC_ANIMATION_DURATION;
        assertFalse(SettingsCatalog.unavailableReason(key, "compact", values).isEmpty());
        values.entries.put(AppPreferences.KEY_LIVE_LYRIC_ANIMATION, "true");
        assertEquals("", SettingsCatalog.unavailableReason(key, "compact", values));
        values.entries.put(AppPreferences.KEY_MATCHING_ANIMATION, "true");
        assertEquals("", SettingsCatalog.unavailableReason(AppPreferences.KEY_MATCHING_ANIMATION_DELAY, "compact", values));
        values.entries.put(AppPreferences.KEY_HIDE_MATCHING_PLACEHOLDER, "true");
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_MATCHING_ANIMATION_DELAY, "compact", values).isEmpty());
        assertEquals(3, values.entries.size());
    }

    @Test public void cacheLimitFollowsTheActualEvictionPolicy() {
        Values values = new Values();
        for (String policy : new String[]{"30d", "forever", "capacity"}) {
            values.entries.put(AppPreferences.KEY_LYRIC_CACHE_POLICY, policy);
            assertEquals("capacity".equals(policy), SettingsCatalog.unavailableReason(
                    AppPreferences.KEY_LYRIC_CACHE_LIMIT_MB, "pure", values).isEmpty());
        }
    }

    @Test public void blankMatchingOverridesLabelsAndMotionButKeepsValuesForLater() {
        Values values = new Values();
        values.entries.put(AppPreferences.KEY_MATCHING_ANIMATION, "true");
        values.entries.put(AppPreferences.KEY_HIDE_MATCHING_PLACEHOLDER, "true");
        for (String key : new String[]{"label_matching", AppPreferences.KEY_MATCHING_ANIMATION,
                AppPreferences.KEY_MATCHING_ANIMATION_DELAY}) {
            assertFalse(SettingsCatalog.unavailableReason(key, "refined", values).isEmpty());
        }
        assertEquals("", SettingsCatalog.unavailableReason("label_missing", "refined", values));
        values.entries.put(AppPreferences.KEY_HIDE_NO_LYRIC_PLACEHOLDER, "true");
        values.entries.remove(AppPreferences.KEY_HIDE_MATCHING_PLACEHOLDER);
        assertFalse(SettingsCatalog.unavailableReason("label_missing", "refined", values).isEmpty());
        assertEquals("", SettingsCatalog.unavailableReason("label_matching", "refined", values));
        assertEquals("", SettingsCatalog.unavailableReason(AppPreferences.KEY_MATCHING_ANIMATION_DELAY,
                "refined", values));
    }

    @Test public void secondaryPlaybackMasterDoesNotHideMainOrSharedControls() {
        Values values = new Values();
        for (String key : new String[]{AppPreferences.KEY_SHOW_PREVIOUS_BUTTON,
                AppPreferences.KEY_SHOW_PLAY_PAUSE_BUTTON, AppPreferences.KEY_SHOW_NEXT_BUTTON,
                AppPreferences.KEY_PLAYBACK_CONTROL_X, AppPreferences.KEY_PLAYBACK_CONTROL_Y}) {
            values.secondary = false;
            assertEquals("", SettingsCatalog.unavailableReason(key, "refined", values));
            values.secondary = true;
            assertFalse(SettingsCatalog.unavailableReason(key, "refined", values).isEmpty());
            values.entries.put(AppPreferences.KEY_SECONDARY_PLAYBACK_CONTROLS, "true");
            assertEquals("", SettingsCatalog.unavailableReason(key, "refined", values));
            values.entries.clear();
        }
        assertEquals("", SettingsCatalog.unavailableReason(AppPreferences.KEY_PLAYBACK_CONTROL_SCALE,
                "refined", values));
    }

    @Test public void bottomSpectrumCanUseMainParametersWithoutEnablingPanelSpectrum() {
        Values values = new Values();
        String key = AppPreferences.KEY_SPECTRUM_BANDS;
        assertFalse(SettingsCatalog.unavailableReason(key, "compact", values).isEmpty());
        values.entries.put(AppPreferences.KEY_BOTTOM_SPECTRUM, "true");
        assertEquals("", SettingsCatalog.unavailableReason(key, "compact", values));
        assertEquals("", SettingsCatalog.unavailableReason(key, "folia", values));
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_SPECTRUM_HEIGHT_PERCENT,
                "compact", values).isEmpty());
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_SPECTRUM_GAP_DP,
                "compact", values).isEmpty());
        values.secondary = true;
        assertFalse(SettingsCatalog.unavailableReason(key, "compact", values).isEmpty());
        values.entries.put(AppPreferences.KEY_SPECTRUM_ENABLED, "true");
        assertEquals("", SettingsCatalog.unavailableReason(key, "compact", values));
    }

    @Test public void onlyVisibleRoundCoversOfferRotationAndOnlyWhileEnabledOfferPeriod() {
        Values values = new Values();
        String spin = AppPreferences.KEY_COVER_ROTATION;
        String seconds = AppPreferences.KEY_COVER_ROTATION_PERIOD_SECONDS;
        values.entries.put(AppPreferences.KEY_SHOW_COVER, "true");
        values.entries.put(AppPreferences.KEY_REFINED_RECTANGLE_COVER, "true");
        assertFalse(SettingsCatalog.unavailableReason(spin, "refined", values).isEmpty());
        values.entries.put(AppPreferences.KEY_REFINED_RECTANGLE_COVER, "false");
        assertEquals("", SettingsCatalog.unavailableReason(spin, "refined", values));
        assertFalse(SettingsCatalog.unavailableReason(spin, "compact", values).isEmpty());
        values.entries.put(AppPreferences.KEY_ROUND_COVER, "true");
        assertEquals("", SettingsCatalog.unavailableReason(spin, "compact", values));
        assertFalse(SettingsCatalog.unavailableReason(seconds, "compact", values).isEmpty());
        values.entries.put(spin, "true");
        assertEquals("", SettingsCatalog.unavailableReason(seconds, "compact", values));
        assertFalse(SettingsCatalog.unavailableReason(seconds, "pure", values).isEmpty());
        values.entries.put(AppPreferences.KEY_SHOW_COVER, "false");
        assertFalse(SettingsCatalog.unavailableReason(seconds, "amll", values).isEmpty());
    }

    @Test public void capsuleCoverIsIndependentOfPanelCover() {
        Values values = new Values();
        values.entries.put(AppPreferences.KEY_SHOW_COVER, "true");
        String key = AppPreferences.KEY_COVER_MISSING_MODE;
        assertFalse(SettingsCatalog.unavailableReason(key, "island", values).isEmpty());
        assertTrue(SettingsCatalog.unavailableReason(key, "compact", values).isEmpty());
        values.entries.put(AppPreferences.KEY_ISLAND_SHOW_COVER, "true");
        values.entries.put(AppPreferences.KEY_SHOW_COVER, "false");
        assertTrue(SettingsCatalog.unavailableReason(key, "island", values).isEmpty());
        assertFalse(SettingsCatalog.unavailableReason(key, "compact", values).isEmpty());
    }

    @Test public void artworkAndAnimationOptionsFollowTheirOwnParent() {
        Values values = new Values();
        String style = "refined";
        assertFalse(SettingsCatalog.unavailableReason(AudioVisualRenderer.COLORS, style, values).isEmpty());
        assertFalse(SettingsCatalog.unavailableReason(ArtistPortraitRepository.FIT, style, values).isEmpty());
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_REFINED_ROTATE_CURVATURE,
                style, values).isEmpty());
        values.entries.put(AudioVisualRenderer.MODE, "particles");
        values.entries.put(ArtistPortraitRepository.SOURCE, "portrait");
        values.entries.put(AppPreferences.KEY_REFINED_LYRIC_ROTATE, "true");
        assertEquals("", SettingsCatalog.unavailableReason(AudioVisualRenderer.COLORS, style, values));
        assertEquals("", SettingsCatalog.unavailableReason(ArtistPortraitRepository.FIT, style, values));
        assertEquals("", SettingsCatalog.unavailableReason(AppPreferences.KEY_REFINED_ROTATE_CURVATURE,
                style, values));
        values.entries.put(AppPreferences.KEY_STYLE_MASK_MODE, ArtworkBackgroundMath.MODE_OFF);
        assertFalse(SettingsCatalog.unavailableReason(AppPreferences.KEY_STYLE_DIM, style, values).isEmpty());
    }

    @Test public void splitDirectoryReservesRoomForLargeTextAndManualInsets() {
        assertFalse(SettingsNavLayout.useSplitTopics(609, 1f, 100));
        assertTrue(SettingsNavLayout.useSplitTopics(610, 1f, 100));
        assertFalse(SettingsNavLayout.useSplitTopics(700, 1.3f, 100));
        assertFalse(SettingsNavLayout.useSplitTopics(850, 1f, 150));
        assertTrue(SettingsNavLayout.useSplitTopics(960, 1f, 150));
    }
}
