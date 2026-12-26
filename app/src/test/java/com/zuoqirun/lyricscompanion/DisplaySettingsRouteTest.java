package com.zuoqirun.lyricscompanion;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class DisplaySettingsRouteTest {
    @Test public void eachDisplayObjectHasOneStableDestination() {
        Set<String> keys = new HashSet<>();
        for (DisplaySettingsRoute.Target target : DisplaySettingsRoute.Target.values()) {
            assertTrue(keys.add(target.key));
            assertSame(target, DisplaySettingsRoute.restore(target.key));
            assertFalse(target.title.isEmpty());
            assertFalse(target.description.isEmpty());
        }
        assertEquals(4, keys.size());
    }

    @Test public void oldOrMissingDestinationSafelyFallsBackToMain() {
        for (String key : new String[]{null, "", "removed", "2", "MAIN"}) {
            assertSame(DisplaySettingsRoute.Target.MAIN, DisplaySettingsRoute.restore(key));
        }
    }

    @Test public void useAvailableContentWidthRatherThanLandscapeFlag() {
        assertFalse(DisplaySettingsRoute.useSideList(0));
        assertFalse(DisplaySettingsRoute.useSideList(360));
        assertFalse(DisplaySettingsRoute.useSideList(759));
        assertTrue(DisplaySettingsRoute.useSideList(760));
        assertTrue(DisplaySettingsRoute.useSideList(1200));
    }
}
