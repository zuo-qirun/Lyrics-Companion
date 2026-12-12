package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Covers issue #211: the lyric-match identity must follow the metadata after the live-lyric
 * protections rewrote it, and a user-confirmed match correction must be applied on top without
 * wiping a field the user did not touch.
 */
public class MatchIdentityTest {
    @Test public void displayedKeepsProtectionRewrittenValues() {
        MatchIdentity identity = MatchIdentity.displayed("地下铁", "萧亚轩");
        assertEquals("地下铁", identity.title);
        assertEquals("萧亚轩", identity.artist);
    }

    @Test public void displayedTreatsNullAsEmpty() {
        MatchIdentity identity = MatchIdentity.displayed(null, null);
        assertEquals("", identity.title);
        assertEquals("", identity.artist);
    }

    @Test public void correctedOverridesBothFields() {
        MatchIdentity identity = MatchIdentity.displayed("地下铁", "萧亚轩")
                .corrected("地下铁 (Live)", "萧亚轩 / 某某");
        assertEquals("地下铁 (Live)", identity.title);
        assertEquals("萧亚轩 / 某某", identity.artist);
    }

    @Test public void correctedKeepsOriginalWhenAFieldIsBlank() {
        MatchIdentity base = MatchIdentity.displayed("地下铁", "萧亚轩");
        assertEquals("萧亚轩", base.corrected("地下铁 (Live)", null).artist);
        assertEquals("地下铁 (Live)", base.corrected("地下铁 (Live)", "  ").title);
        assertEquals("地下铁", base.corrected("", "小虎队").title);
        assertEquals("小虎队", base.corrected("", "小虎队").artist);
    }

    @Test public void correctedDoesNotMutateTheDisplayedIdentity() {
        MatchIdentity base = MatchIdentity.displayed("地下铁", "萧亚轩");
        MatchIdentity corrected = base.corrected("another", "someone");
        assertEquals("地下铁", base.title);
        assertEquals("萧亚轩", base.artist);
        assertEquals("another", corrected.title);
        assertEquals("someone", corrected.artist);
    }
}
