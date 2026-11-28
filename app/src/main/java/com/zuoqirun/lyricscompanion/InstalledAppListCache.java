package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Process-wide, short-lived cache for the common launchable-app picker. */
final class InstalledAppListCache {
    private static final long CACHE_TTL_MS = 5 * 60_000L;
    private static final Object LOCK = new Object();
    private static List<AppChoice> cachedApps = Collections.emptyList();
    private static long cachedAtElapsedMs;

    private InstalledAppListCache() {}

    static List<AppChoice> load(Context context, Set<String> retainedPackages) {
        return load(context, retainedPackages, false, false);
    }

    static List<AppChoice> load(Context context, Set<String> retainedPackages,
                                boolean includeDesktop) {
        return load(context, retainedPackages, includeDesktop, false);
    }

    /**
     * @param includeDesktop also list the system home screens.  A launcher declares
     *                       {@code CATEGORY_HOME} rather than {@code CATEGORY_LAUNCHER}, so it is
     *                       invisible to the regular query — but hiding the overlay on the desktop
     *                       needs exactly that package.
     * @param includePlayers also list players without a launcher entry (head-unit USB music, built-in
     *                       providers).  They only declare a media browser service or a media button
     *                       receiver, so the launcher query never sees them (issue #200).
     */
    static List<AppChoice> load(Context context, Set<String> retainedPackages,
                                boolean includeDesktop, boolean includePlayers) {
        List<AppChoice> base;
        long now = SystemClock.elapsedRealtime();
        synchronized (LOCK) {
            if (cachedApps.isEmpty() || now - cachedAtElapsedMs >= CACHE_TTL_MS) {
                cachedApps = queryLaunchableApps(context.getApplicationContext());
                cachedAtElapsedMs = now;
            }
            base = new ArrayList<>(cachedApps);
        }
        if (includePlayers) {
            // The player query walks the package manager, so it is not cached: it only runs when a
            // picker that can actually show those entries is opened.
            List<AppChoice> players = queryPlayerApps(context.getApplicationContext());
            if (!players.isEmpty()) {
                List<AppChoice> withPlayers = new ArrayList<>(base.size() + players.size());
                withPlayers.addAll(base);
                withPlayers.addAll(players);
                base = withPlayers;
            }
        }
        Map<String, AppChoice> merged = new LinkedHashMap<>();
        for (AppChoice app : base) {
            if (app.desktop && !includeDesktop) continue;
            if (app.nonLauncher && !includePlayers) continue;
            // A launcher entry always wins over the player-only one: it already proves the package is
            // reachable from the desktop, and its label is the one users recognize.
            if (!merged.containsKey(app.packageName)) merged.put(app.packageName, app);
        }
        if (retainedPackages != null) {
            for (String packageName : retainedPackages) {
                if (packageName != null && !packageName.trim().isEmpty()
                        && !merged.containsKey(packageName)) {
                    merged.put(packageName, new AppChoice(packageName, packageName));
                }
            }
        }
        List<AppChoice> result = new ArrayList<>(merged.values());
        Collections.sort(result, (left, right) -> String.CASE_INSENSITIVE_ORDER.compare(
                left.label, right.label));
        return result;
    }

    private static List<AppChoice> queryLaunchableApps(Context context) {
        Map<String, AppChoice> unique = new LinkedHashMap<>();
        for (ResolveInfo info : resolveActivities(context, Intent.CATEGORY_LAUNCHER)) {
            addChoice(context, unique, info, false);
        }
        for (ResolveInfo info : resolveActivities(context, Intent.CATEGORY_HOME)) {
            addChoice(context, unique, info, true);
        }
        return new ArrayList<>(unique.values());
    }

    private static List<ResolveInfo> resolveActivities(Context context, String category) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
        try {
            return context.getPackageManager().queryIntentActivities(intent, 0);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    /**
     * Players that never show up in the launcher: the head-unit USB/built-in providers only expose a
     * media browser service or a media button receiver (issue #200).  Querying both intents is cheap
     * enough to run per picker open, and unlike the launcher list it must not be cached too long —
     * a USB provider can be installed or updated between two opens.
     */
    private static List<AppChoice> queryPlayerApps(Context context) {
        Map<String, AppChoice> unique = new LinkedHashMap<>();
        for (ResolveInfo info : resolveServices(context, "android.media.browse.MediaBrowserService")) {
            if (info == null || info.serviceInfo == null) continue;
            addPlayerChoice(context, unique, info.serviceInfo.packageName,
                    info.serviceInfo.applicationInfo);
        }
        for (ResolveInfo info : resolveReceivers(context, Intent.ACTION_MEDIA_BUTTON)) {
            if (info == null || info.activityInfo == null) continue;
            addPlayerChoice(context, unique, info.activityInfo.packageName,
                    info.activityInfo.applicationInfo);
        }
        return new ArrayList<>(unique.values());
    }

    private static List<ResolveInfo> resolveServices(Context context, String action) {
        try {
            return context.getPackageManager().queryIntentServices(new Intent(action), 0);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static List<ResolveInfo> resolveReceivers(Context context, String action) {
        try {
            return context.getPackageManager()
                    .queryBroadcastReceivers(new Intent(action), 0);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static void addPlayerChoice(Context context, Map<String, AppChoice> unique,
                                        String packageName,
                                        android.content.pm.ApplicationInfo applicationInfo) {
        if (packageName == null || packageName.equals(context.getPackageName())) return;
        if (unique.containsKey(packageName)) return;
        CharSequence label = null;
        if (applicationInfo != null) {
            label = applicationInfo.loadLabel(context.getPackageManager());
        }
        unique.put(packageName, new AppChoice(packageName,
                label == null ? packageName : label.toString().trim(), false, true));
    }

    private static void addChoice(Context context, Map<String, AppChoice> unique, ResolveInfo info,
                                  boolean desktop) {
        if (info == null || info.activityInfo == null) return;
        String packageName = info.activityInfo.packageName;
        if (packageName == null || packageName.equals(context.getPackageName())) return;
        AppChoice existing = unique.get(packageName);
        if (existing != null) {
            // A home screen can also expose a normal launcher entry; keep the first label and just
            // remember that this package is the desktop.
            if (desktop && !existing.desktop) {
                unique.put(packageName, new AppChoice(packageName, existing.label, true));
            }
            return;
        }
        CharSequence label = info.loadLabel(context.getPackageManager());
        unique.put(packageName, new AppChoice(packageName,
                label == null ? packageName : label.toString().trim(), desktop));
    }

    static AppChoice resolveInstalledPackage(Context context, String entered) {
        String name = entered == null ? "" : entered.trim();
        if (name.isEmpty() || name.equals(context.getPackageName())) return null;
        try {
            android.content.pm.ApplicationInfo info = context.getPackageManager().getApplicationInfo(name, 0);
            CharSequence label = info.loadLabel(context.getPackageManager());
            return new AppChoice(name, label == null ? name : label.toString());
        } catch (android.content.pm.PackageManager.NameNotFoundException | SecurityException unavailable) {
            return null;
        }
    }

    static final class AppChoice {
        final String packageName;
        final String label;
        final boolean desktop;
        /** Player without a launcher entry: only reachable through the media-browse query. */
        final boolean nonLauncher;

        AppChoice(String packageName, String label) {
            this(packageName, label, false, false);
        }

        AppChoice(String packageName, String label, boolean desktop) {
            this(packageName, label, desktop, false);
        }

        AppChoice(String packageName, String label, boolean desktop, boolean nonLauncher) {
            this.packageName = packageName;
            this.label = label == null || label.isEmpty() ? packageName : label;
            this.desktop = desktop;
            this.nonLauncher = nonLauncher;
        }

        /** The label with the desktop marker the picker rows and the search box both work on. */
        String displayLabel() {
            return displayLabel(label, desktop, nonLauncher);
        }

        static String displayLabel(String label, boolean desktop, boolean nonLauncher) {
            String base = label == null ? "" : label;
            if (desktop) return base + "（桌面）";
            if (nonLauncher) return base + "（无桌面入口）";
            return base;
        }
    }
}
