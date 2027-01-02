package com.zuoqirun.lyricscompanion;

/** Stable display destinations, independent of mode, orientation and enum ordering. */
final class DisplaySettingsRoute {
    enum Target {
        MAIN("main", "主屏悬浮窗", "样式、尺寸、颜色与交互"),
        SECONDARY("secondary", "副屏 / 投屏", "选择屏幕、独立外观与位置"),
        TOP("top", "顶部歌词条", "屏幕顶部的透明歌词叠层"),
        SPECTRUM("spectrum", "底部频谱", "高度、显示条件与频谱样式");

        final String key;
        final String title;
        final String description;

        Target(String key, String title, String description) {
            this.key = key;
            this.title = title;
            this.description = description;
        }
    }

    private DisplaySettingsRoute() { }

    static Target restore(String key) {
        for (Target target : Target.values()) {
            if (target.key.equals(key)) return target;
        }
        return Target.MAIN;
    }

    /** Use the actual content width after navigation rails and manual insets. */
    static boolean useSideList(int availableWidthDp) {
        return availableWidthDp >= 760;
    }
}
