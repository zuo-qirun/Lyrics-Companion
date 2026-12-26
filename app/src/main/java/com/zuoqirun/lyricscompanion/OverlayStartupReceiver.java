package com.zuoqirun.lyricscompanion;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/** Restores only explicitly remembered overlays after Android has completed a boot. */
public final class OverlayStartupReceiver extends BroadcastReceiver {
    // Keep the foreground service alive during the delay. A delayed broadcast alone may
    // lose the boot-time foreground-service start exemption on newer Android versions.
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static Runnable pending;

    static int delaySeconds(Context context) {
        return Math.max(0, Math.min(300, AppPreferences.get(context).getInt("startup_delay", 0)));
    }

    static boolean waiting() { return pending != null; }

    static void cancel() {
        if (pending != null) handler.removeCallbacks(pending);
        pending = null;
    }

    static void restore(Context context, String reason) {
        if (!AppPreferences.autoStartOverlays(context) || pending != null) return;
        int delay = delaySeconds(context);
        if (delay == 0) {
            LyricsDisplayService.startRememberedFromSystem(context, reason);
            return;
        }
        Context app = context.getApplicationContext();
        pending = () -> {
            pending = null;
            LyricsDisplayService.startRememberedFromSystem(app, reason);
        };
        handler.postDelayed(pending, delay * 1000L);
        LyricsDisplayService.startOrRefresh(app);
    }

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent == null ? "" : intent.getAction();
        // Preferences live in credential-protected storage. A direct-boot broadcast arrives
        // before that storage can be read; BOOT_COMPLETED / USER_UNLOCKED will retry later.
        if (Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) return;
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || "com.htc.intent.action.QUICKBOOT_POWERON".equals(action)) {
            restore(context, "boot");
        }
    }
}
