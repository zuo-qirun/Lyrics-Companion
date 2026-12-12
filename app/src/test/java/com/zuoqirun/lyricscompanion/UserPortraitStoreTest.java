package com.zuoqirun.lyricscompanion;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class UserPortraitStoreTest {
    @Test public void matchingIgnoresCaseAndPadding() {
        assertEquals(UserPortraitStore.key("  Jay Chou  "), UserPortraitStore.key("jay chou"));
        assertEquals(UserPortraitStore.key("周杰伦"), UserPortraitStore.key(" 周杰伦 "));
    }

    @Test public void differentArtistsGetDifferentFiles() {
        assertNotEquals(UserPortraitStore.key("周杰伦"), UserPortraitStore.key("费玉清"));
        assertNotEquals(UserPortraitStore.key("Jay Chou"), UserPortraitStore.key("Jay"));
    }

    @Test public void keyIsStableAndPathFree() {
        String key = UserPortraitStore.key("周杰伦");
        assertEquals(32, key.length());
        assertTrue(key.matches("[0-9a-f]+"));
        assertEquals(key, UserPortraitStore.key("周杰伦"));
    }

    @Test public void blankArtistOwnsNoFile() {
        assertEquals("", UserPortraitStore.key(""));
        assertEquals("", UserPortraitStore.key("   "));
        assertEquals("", UserPortraitStore.key(null));
        assertEquals("", UserPortraitStore.normalize(null));
    }
}
