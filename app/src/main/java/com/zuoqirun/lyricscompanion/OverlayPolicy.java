package com.zuoqirun.lyricscompanion;

final class OverlayPolicy {
    private OverlayPolicy() {}

    static String closeMode(String value) {
        if ("always".equals(value) || "auto_fade".equals(value)) return value;
        return "auto_hide".equals(value) ? "auto_fade" : "fade";
    }

    static boolean visible(String rule, boolean hidden, boolean playing) {
        if ("playing".equals(rule)) return playing;
        if ("always".equals(rule)) return true;
        return !hidden && (!"follow_playing".equals(rule) || playing);
    }
}
