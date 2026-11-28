package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** issue #200：没有桌面入口的播放器在列表里要能被认出来，也要能和桌面应用区分。 */
public class InstalledAppPickTest {

    @Test
    public void labelsMarkDesktopAndPlayerOnlyEntries() {
        assertEquals("QQ 音乐（桌面）",
                InstalledAppListCache.AppChoice.displayLabel("QQ 音乐", true, false));
        assertEquals("USB 音乐（无桌面入口）",
                InstalledAppListCache.AppChoice.displayLabel("USB 音乐", false, true));
        assertEquals("酷我音乐",
                InstalledAppListCache.AppChoice.displayLabel("酷我音乐", false, false));
    }

    @Test
    public void desktopMarkerWinsWhenBothFlagsAreSet() {
        assertEquals("Foo（桌面）",
                InstalledAppListCache.AppChoice.displayLabel("Foo", true, true));
    }

    @Test
    public void emptyLabelFallsBackToPackageName() {
        assertEquals("com.flyme.auto.localmusic.usb（无桌面入口）",
                new InstalledAppListCache.AppChoice("com.flyme.auto.localmusic.usb", "", false, true)
                        .displayLabel());
    }
}
