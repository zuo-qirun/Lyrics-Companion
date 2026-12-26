package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.content.ContextWrapper;
import java.util.Arrays;

final class SceneRules {
    static final String PREFIX = "foreground_scene_";

    static final class Screen extends ContextWrapper {
        final LyricsDisplayService service;
        Screen(Context base, LyricsDisplayService service) {
            super(base);
            this.service = service;
        }
    }

    static String memory(boolean secondary, String style, boolean landscape, int slot) {
        return (secondary ? "secondary_" : "main_") + style
                + (landscape ? "_land_" : "_port_") + (slot == 2 ? "2_" : "1_");
    }

    static String key(boolean secondary, String app) {
        return PREFIX + (secondary ? "secondary_" : "main_") + app;
    }

    static String resolve(Context context, boolean secondary, String app) {
        if (app == null || app.isEmpty() || app.equals(context.getPackageName())) return "";
        String style = AppPreferences.get(context).getString(key(secondary, app), "");
        return Arrays.asList(AppPreferences.OVERLAY_STYLES).contains(style) ? style : "";
    }
}
