package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

/** Update client compatible with the release manifest used by AMap Companion. */
final class AppUpdater {
    interface Listener { void onStatus(String message); }

    private static final String TAG = "AppUpdater";
    private static final int CONNECT_TIMEOUT_MS = 12_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final String APK_MIME = "application/vnd.android.package-archive";
    private static final String UPDATE_APK_NAME = "lyrics_companion_update.apk";
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final String[] INSTALLERX_PACKAGES = {
            "com.rosan.installer.x.revived",
            "com.rosan.installer.x",
            "com.rosan.installer"
    };

    private AppUpdater() {}

    static UpdateInfo check(Context context, String manifestUrl) throws Exception {
        JSONObject manifest;
        try {
            manifest = new JSONObject(readText(manifestUrl));
        } catch (java.io.IOException | org.json.JSONException | IllegalStateException unavailable) {
            String channel = manifestUrl.endsWith("/update-beta.json") ? "beta" : "stable";
            try {
                manifest = ReleaseFallback.load(channel, context.getPackageName(), AppUpdater::readText);
            } catch (Exception fallbackError) {
                throw new java.io.IOException("官网与 GitHub 均不可用，请到 GitHub 发布页查看版本", fallbackError);
            }
        }
        String packageName = manifest.optString("packageName", context.getPackageName());
        if (!context.getPackageName().equals(packageName)) {
            throw new IllegalStateException("更新包名不匹配: " + packageName);
        }
        int localVersionCode = localVersionCode(context);
        int remoteVersionCode = manifest.optInt("versionCode", -1);
        String apkUrl = resolveUrl(manifestUrl, manifest.optString("apkUrl", ""));
        String changelog = changelogText(manifest);
        String changelogUrl = resolveUrl(manifestUrl,
                manifest.optString("changelogUrl", ""));
        // The manifest is the version-specific release note.  The hosted Markdown file is the
        // full archive and must only be a fallback, otherwise a long archive hides this version.
        if (TextUtils.isEmpty(changelog) && !TextUtils.isEmpty(changelogUrl)) {
            try {
                String remote = readText(changelogUrl).trim();
                if (!remote.isEmpty()) changelog = remote;
            } catch (Throwable ignored) { }
        }
        String historyUrl = resolveUrl(manifestUrl, manifest.optString("historyUrl", ""));
        int releasesBehind = -1;
        if (!TextUtils.isEmpty(historyUrl)) {
            try {
                JSONObject history = new JSONObject(readText(historyUrl));
                org.json.JSONArray versions = history.optJSONArray("versions");
                if (versions != null) {
                    java.util.Set<Integer> codes = new java.util.HashSet<>();
                    for (int index = 0; index < versions.length(); index++) {
                        JSONObject entry = versions.optJSONObject(index);
                        if (entry == null) continue;
                        int code = entry.optInt("versionCode", 0);
                        if (code != remoteVersionCode && !UpdateChannelRules.normalize(
                                entry.optString("channel", "stable")).equals(UpdateChannelRules.normalize(
                                manifest.optString("channel", "stable")))) continue;
                        if (code > localVersionCode && code <= remoteVersionCode) codes.add(code);
                    }
                    releasesBehind = codes.size();
                }
                changelog = changelogBetween(localVersionCode, remoteVersionCode,
                        history.optJSONArray("versions"), changelog);
            } catch (Throwable ignored) { }
        }
        VersionStatus.remember(context, manifest.optString("channel", "stable"),
                UpdateChannelRules.hasUsableVersion(manifest.optBoolean("available", true),
                        manifest.optBoolean("betaAvailable", true), remoteVersionCode),
                remoteVersionCode, manifest.optString("versionName", ""), releasesBehind);
        return new UpdateInfo(localVersionCode, localVersionName(context),
                remoteVersionCode, manifest.optString("versionName", ""),
                apkUrl, manifest.optString("sha256", ""), manifest.optLong("size", -1L),
                manifest.optBoolean("force", false), changelog,
                UpdateChannelRules.normalize(manifest.optString("channel", "")),
                UpdateChannelRules.hasUsableVersion(
                        manifest.optBoolean("available", true),
                        manifest.optBoolean("betaAvailable", true), remoteVersionCode));
    }

    static void downloadAndInstall(Context context, UpdateInfo info, Listener listener) {
        try {
            if (!info.hasUpdate()) {
                notify(listener, "已是最新版本");
                return;
            }
            if (TextUtils.isEmpty(info.apkUrl)) {
                throw new IllegalStateException("更新接口未提供 APK 地址");
            }
            File apk = new File(context.getCacheDir(), UPDATE_APK_NAME);
            download(info.apkUrl, apk, listener);
            verify(context, apk, info);
            notify(listener, "下载和 SHA-256 校验完成，正在选择单一安装器");
            Context appContext = context.getApplicationContext();
            // 反馈里「只能下载不能安装」分不清是权限、安装器还是系统拦截，先把判定结果写进诊断。
            DiagnosticLog.record(appContext, TAG, "update downloaded: version="
                    + info.remoteVersionName + " code=" + info.remoteVersionCode
                    + " bytes=" + apk.length()
                    + " canRequestInstalls=" + InstallPermission.canInstallUpdates(appContext));
            if (Build.VERSION.SDK_INT >= 26 && !InstallPermission.canInstallUpdates(appContext)) {
                notify(listener, "系统未授予「安装未知应用」权限，已打开授权页；"
                        + "授权后回来点「打开已下载的安装包」即可");
                openInstallPermissionSettings(appContext);
            }
            if (isPackageInstalled(appContext, SHIZUKU_PACKAGE)
                    && tryPreferredInstallerX(appContext, apk, listener)) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 21) {
                ModernPackageInstaller.install(appContext, apk, listener);
            } else {
                notify(listener, "Android 4.4 使用系统 APK 安装器");
                tryFallbackInstallers(appContext, apk, listener, "正在打开系统安装器");
            }
        } catch (Throwable error) {
            notify(listener, "更新失败: " + safeMessage(error));
        }
    }

    private static void download(String address, File destination, Listener listener)
            throws Exception {
        HttpURLConnection connection = connect(address);
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalStateException("APK HTTP " + code);
            long total = connection.getContentLength();
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 OutputStream output = new FileOutputStream(destination)) {
                byte[] buffer = new byte[64 * 1024];
                long done = 0L;
                int lastPercent = -10;
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    if (read == 0) continue;
                    output.write(buffer, 0, read);
                    done += read;
                    if (total > 0) {
                        int percent = (int) (done * 100L / total);
                        if (percent >= lastPercent + 10) {
                            lastPercent = percent;
                            notify(listener, "正在下载更新: " + percent + "%");
                        }
                    }
                }
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void verify(Context context, File apk, UpdateInfo info) throws Exception {
        if (info.size > 0L && apk.length() != info.size) {
            throw new IllegalStateException("APK 大小校验失败");
        }
        if (!TextUtils.isEmpty(info.sha256)
                && !info.sha256.equalsIgnoreCase(sha256(apk))) {
            throw new IllegalStateException("APK SHA-256 校验失败");
        }
        PackageInfo archive = context.getPackageManager().getPackageArchiveInfo(
                apk.getAbsolutePath(), 0);
        if (archive == null || !context.getPackageName().equals(archive.packageName)) {
            throw new IllegalStateException("APK 包名校验失败");
        }
    }

    static void tryFallbackInstallers(Context context, File apk,
                                      Listener listener, String prefix) {
        notify(listener, prefix);
        if (isPackageInstalled(context, SHIZUKU_PACKAGE)) {
            notify(listener, "检测到 Shizuku，将优先交给支持 Shizuku 的 InstallerX");
        }
        for (String packageName : INSTALLERX_PACKAGES) {
            if (startExternalInstaller(context, apk, packageName, "InstallerX", listener)) {
                return;
            }
        }
        if (startExternalInstaller(context, apk, null, "系统默认安装器", listener)) {
            return;
        }
        notify(listener, "未找到可用安装器；可安装 InstallerX 并启用 Shizuku 后重试");
    }

    private static boolean tryPreferredInstallerX(Context context, File apk,
                                                  Listener listener) {
        for (String packageName : INSTALLERX_PACKAGES) {
            if (!isPackageInstalled(context, packageName)) continue;
            notify(listener, "检测到 Shizuku 与 InstallerX，直接交给 InstallerX，"
                    + "避免和系统安装器冲突");
            if (startExternalInstaller(context, apk, packageName,
                    "InstallerX", listener)) {
                return true;
            }
        }
        return false;
    }

    private static boolean startExternalInstaller(Context context, File apk,
                                                  String packageName, String label,
                                                  Listener listener) {
        try {
            Uri uri = FileProvider.getUriForFile(context,
                    context.getPackageName() + ".updatefiles", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, APK_MIME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
            intent.putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, context.getPackageName());
            if (!TextUtils.isEmpty(packageName)) intent.setPackage(packageName);
            if (!canHandleIntent(context, intent)) {
                // 部分车机 ROM 的安装器没有声明 CATEGORY_DEFAULT，查询查不到但直接发得出去，
                // 别在「能不能查到」这一步就把安装放弃掉。
                DiagnosticLog.record(context, TAG,
                        "installer not queryable, trying anyway: " + label
                                + " package=" + (packageName == null ? "<default>" : packageName));
            }
            grantReadPermission(context, uri, intent);
            context.startActivity(intent);
            notify(listener, "已通过 " + label + " 打开安装器");
            return true;
        } catch (Throwable error) {
            DiagnosticLog.record(context, TAG, label + " 启动失败: " + error);
            notify(listener, label + " 启动失败: " + safeMessage(error));
            return false;
        }
    }

    /** 已下载、已校验的安装包；手动安装入口和诊断信息都用它。 */
    static File downloadedApk(Context context) {
        return new File(context.getCacheDir(), UPDATE_APK_NAME);
    }

    /** 更新没弹安装界面时的兜底入口：直接把手里的安装包交给系统安装器。 */
    static void openDownloadedApk(Context context, Listener listener) {
        File apk = downloadedApk(context);
        if (!apk.isFile() || apk.length() <= 0L) {
            notify(listener, "还没有下载过安装包，请先点「检查 / 立即更新」");
            return;
        }
        DiagnosticLog.record(context, TAG, "manual install: " + apk.getAbsolutePath()
                + " bytes=" + apk.length());
        if (startExternalInstaller(context, apk, null, "系统默认安装器", listener)) return;
        notify(listener, "系统没有可用的安装器；安装包保存在 "
                + apk.getAbsolutePath() + "，可用文件管理器打开");
    }

    /** 「安装未知应用」授权页；车机上这一项常常藏在应用详情里，所以逐级回退。 */
    static void openInstallPermissionSettings(Context context) {
        try {
            // 用字面量而不是 Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES：那个常量是 API 26 的，
            // 直接引用会在 minSdk 19 的工程里留下 InlinedApi 告警（值本身在编译期内联）。
            context.startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES",
                    Uri.parse("package:" + context.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        } catch (Throwable ignored) { }
        try {
            context.startActivity(new Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable error) {
            DiagnosticLog.record(context, TAG, "打开安装权限设置失败: " + error);
        }
    }

    private static boolean canHandleIntent(Context context, Intent intent) {
        List<ResolveInfo> activities = context.getPackageManager()
                .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
        return activities != null && !activities.isEmpty();
    }

    private static void grantReadPermission(Context context, Uri uri, Intent intent) {
        List<ResolveInfo> activities = context.getPackageManager()
                .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (activities == null) return;
        for (ResolveInfo info : activities) {
            ActivityInfo activity = info.activityInfo;
            if (activity == null || TextUtils.isEmpty(activity.packageName)) continue;
            context.grantUriPermission(activity.packageName, uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
    }

    private static boolean isPackageInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    private static String readText(String address) throws Exception {
        HttpURLConnection connection = connect(address);
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code);
            StringBuilder value = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (value.length() + line.length() > 4 * 1024 * 1024) throw new java.io.IOException("更新清单过大");
                    value.append(line).append('\n');
                }
            }
            return value.toString();
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection connect(String address) throws Exception {
        for (int redirects = 0; redirects < 5; redirects++) {
            HttpURLConnection connection = HttpCompat.open(address);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/json,*/*");
            connection.setRequestProperty("User-Agent", "LyricsCompanionUpdater/1.0");
            int code = connection.getResponseCode();
            if (code < 300 || code >= 400) return connection;
            String location = connection.getHeaderField("Location");
            connection.disconnect();
            if (TextUtils.isEmpty(location)) throw new IllegalStateException("重定向缺少地址");
            address = new URL(new URL(address), location).toString();
        }
        throw new IllegalStateException("更新地址重定向次数过多");
    }

    private static String resolveUrl(String base, String value) {
        if (TextUtils.isEmpty(value)) return "";
        try { return new URL(new URL(base), value).toString(); }
        catch (Exception ignored) { return value; }
    }

    static int localVersionCode(Context context) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        return Build.VERSION.SDK_INT >= 28 ? (int) info.getLongVersionCode() : info.versionCode;
    }

    static String localVersionName(Context context) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        return info.versionName == null ? "" : info.versionName;
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) digest.update(buffer, 0, read);
            }
        }
        StringBuilder value = new StringBuilder();
        for (byte part : digest.digest()) {
            value.append(String.format(Locale.US, "%02x", part & 0xff));
        }
        return value.toString();
    }

    private static String changelogText(JSONObject manifest) {
        String direct = manifest.optString("changelogText", "");
        if (!TextUtils.isEmpty(direct)) return direct;
        JSONArray entries = manifest.optJSONArray("changelog");
        if (entries == null) return manifest.optString("changelog", "");
        StringBuilder value = new StringBuilder();
        for (int index = 0; index < entries.length(); index++) {
            String entry = entries.optString(index, "").trim();
            if (!entry.isEmpty()) value.append("- ").append(entry).append('\n');
        }
        return value.toString().trim();
    }

    static String changelogBetween(int localVersionCode, int remoteVersionCode,
                                   JSONArray versions, String fallback) {
        if (versions == null || versions.length() == 0) return fallback == null ? "" : fallback;
        StringBuilder value = new StringBuilder("# 更新日志\n\n");
        int included = 0;
        for (int index = 0; index < versions.length(); index++) {
            JSONObject version = versions.optJSONObject(index);
            if (version == null) continue;
            int versionCode = version.optInt("versionCode", -1);
            if (versionCode <= localVersionCode || versionCode > remoteVersionCode) continue;
            String versionName = version.optString("versionName", "").trim();
            String label = versionName.isEmpty() ? "版本" : versionName;
            // 测试版的版本号通常比正式版高，混在同一份历史里必须标出来。
            if (UpdateChannelRules.isBeta(version.optString("channel", ""))) {
                label = label + "（测试版）";
            }
            value.append("## ").append(label)
                    .append(" (").append(versionCode).append(")\n\n");
            appendChangelogEntries(value, version.opt("changelog"));
            value.append('\n');
            included++;
        }
        return included == 0 ? (fallback == null ? "" : fallback) : value.toString().trim();
    }

    private static void appendChangelogEntries(StringBuilder target, Object raw) {
        if (raw instanceof JSONArray) {
            JSONArray entries = (JSONArray) raw;
            for (int index = 0; index < entries.length(); index++) {
                appendChangelogEntry(target, entries.optString(index, ""));
            }
        } else if (raw != null) {
            appendChangelogEntry(target, String.valueOf(raw));
        }
    }

    private static void appendChangelogEntry(StringBuilder target, String entry) {
        String text = entry == null ? "" : entry.trim();
        if (text.isEmpty()) return;
        if (text.startsWith("#") || text.startsWith("-") || text.startsWith("*")
                || text.startsWith("`")) target.append(text).append('\n');
        else target.append("- ").append(text).append('\n');
    }

    static String safeMessage(Throwable error) {
        return TextUtils.isEmpty(error.getMessage())
                ? error.getClass().getSimpleName() : error.getMessage();
    }

    static void notify(Listener listener, String message) {
        if (listener != null) listener.onStatus(message);
    }

    static final class UpdateInfo {
        final int localVersionCode;
        final String localVersionName;
        final int remoteVersionCode;
        final String remoteVersionName;
        final String apkUrl;
        final String sha256;
        final long size;
        final boolean force;
        final String changelog;
        /** 清单自称的通道：stable 或 beta（老清单没有该字段时按正式版处理）。 */
        final String channel;
        /** 清单是否带可用版本；false 表示该通道当前没有包（占位清单）。 */
        final boolean available;

        UpdateInfo(int localVersionCode, String localVersionName, int remoteVersionCode,
                   String remoteVersionName, String apkUrl, String sha256, long size,
                   boolean force, String changelog, String channel, boolean available) {
            this.localVersionCode = localVersionCode;
            this.localVersionName = localVersionName;
            this.remoteVersionCode = remoteVersionCode;
            this.remoteVersionName = remoteVersionName;
            this.apkUrl = apkUrl;
            this.sha256 = sha256;
            this.size = size;
            this.force = force;
            this.changelog = changelog;
            this.channel = UpdateChannelRules.normalize(channel);
            this.available = available;
        }

        boolean hasUpdate() { return remoteVersionCode > localVersionCode; }

        boolean isBeta() { return UpdateChannelRules.isBeta(channel); }

        String detailText() {
            StringBuilder value = new StringBuilder();
            value.append("当前版本：").append(localVersionName).append(" (")
                    .append(localVersionCode).append(")\n")
                    .append("最新版本：").append(remoteVersionName).append(" (")
                    .append(remoteVersionCode).append(")");
            if (isBeta()) value.append("\n更新通道：测试版");
            if (size > 0L) value.append("\nAPK 大小：").append(size / 1024L).append(" KB");
            if (force) value.append("\n强制更新：是");
            if (!TextUtils.isEmpty(changelog)) value.append("\n\n更新日志：\n").append(changelog);
            return value.toString();
        }
    }
}
