package com.zuoqirun.lyricscompanion;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import java.util.Arrays;

/** Explicit, app-owned launcher shortcuts and notification actions. */
public final class QuickOverlayActivity extends Activity {
    static final String SHOW = "com.zuoqirun.lyricscompanion.SHOW_MAIN";
    static final String CYCLE = "com.zuoqirun.lyricscompanion.CYCLE_MAIN";

    static Intent intent(Context context, String action) {
        return new Intent(context, QuickOverlayActivity.class).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
    }

    static void install(Context context) {
        if (Build.VERSION.SDK_INT < 25) return;
        try {
            ShortcutManager manager = context.getSystemService(ShortcutManager.class);
            if (manager == null || manager.isRateLimitingActive()) return;
            if (manager.getDynamicShortcuts().size() == 2) return;
            manager.setDynamicShortcuts(Arrays.asList(
                    shortcut(context, SHOW, "恢复主屏歌词"), shortcut(context, CYCLE, "切换主屏样式")));
        } catch (RuntimeException unavailable) {
            DiagnosticLog.record(context, "Shortcut", "launcher shortcuts unavailable");
        }
    }

    @android.annotation.TargetApi(25)
    private static ShortcutInfo shortcut(Context context, String action, String title) {
        return new ShortcutInfo.Builder(context, action).setShortLabel(title)
                .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher))
                .setIntent(intent(context, action)).build();
    }

    static void cycle(Context context, boolean secondary) {
        String[] styles = AppPreferences.OVERLAY_STYLES;
        String current = AppPreferences.overlayStyle(context, secondary);
        String next = styles[(Arrays.asList(styles).indexOf(current) + 1) % styles.length];
        AppPreferences.setOverlayStyle(context, secondary, next);
        AppPreferences.changed(context);
        SafeToast.show(context, (secondary ? "副屏 · " : "主屏 · ")
                + DisplaySettingsActivity.styleName(next), android.widget.Toast.LENGTH_SHORT);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String action = getIntent().getAction();
        if (state == null && (SHOW.equals(action) || CYCLE.equals(action))) {
            if (Build.VERSION.SDK_INT >= 25) {
                try {
                    ShortcutManager manager = getSystemService(ShortcutManager.class);
                    if (manager != null) manager.reportShortcutUsed(action);
                } catch (RuntimeException ignored) { /* Shortcuts are optional on OEM launchers. */ }
            }
            OverlayStartupReceiver.cancel();
            AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_MAIN_OVERLAY, true).apply();
            AppPreferences.setServiceStoppedByUser(this, false);
            if (CYCLE.equals(action)) cycle(this, false);
            else AppPreferences.changed(this);
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                SafeToast.show(this, "请先授予悬浮窗权限", android.widget.Toast.LENGTH_LONG);
                startActivity(new Intent(this, MainActivity.class));
            }
        }
        finish();
    }
}
