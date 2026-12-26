package com.zuoqirun.lyricscompanion;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;

/** Only accept a paired release manifest and APK from the requested channel. */
final class ReleaseFallback {
    static final String API = "https://api.github.com/repos/zuo-qirun/Lyrics-Companion/releases?per_page=30";
    private static final String PREFIX = "https://github.com/zuo-qirun/Lyrics-Companion/releases/download/";

    interface Reader { String read(String url) throws Exception; }

    static JSONObject load(String channel, String packageName, Reader reader) throws Exception {
        JSONArray releases = new JSONArray(reader.read(API));
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.getJSONObject(i);
            if (release.optBoolean("draft") || release.getBoolean("prerelease")
                    != UpdateChannelRules.isBeta(channel)) continue;
            String tag = release.getString("tag_name");
            if (!tag.matches("apk-[0-9]+-[a-fA-F0-9]+")) continue;
            JSONArray assets = release.getJSONArray("assets");
            JSONObject file = asset(assets, "release-update.json");
            if (file == null) continue;
            String root = PREFIX + tag + "/";
            if (!(root + "release-update.json").equals(file.getString("browser_download_url"))) continue;
            JSONObject manifest = new JSONObject(reader.read(root + "release-update.json"));
            String name = manifest.getString("assetName");
            JSONObject apk = asset(assets, name);
            if (!name.matches("[A-Za-z0-9._-]+[.]apk") || apk == null
                    || !(root + name).equals(apk.getString("browser_download_url"))
                    || !packageName.equals(manifest.getString("packageName"))
                    || !channel.equals(manifest.getString("channel"))
                    || manifest.getInt("versionCode") <= 0
                    || !tag.startsWith("apk-" + manifest.getInt("versionCode") + "-")
                    || !manifest.getString("sha256").matches("[a-fA-F0-9]{64}")
                    || apk.getLong("size") <= 0 || apk.getLong("size") != manifest.getLong("size")) {
                throw new IOException("GitHub 发布信息与安装包不一致");
            }
            return manifest.put("apkUrl", root + name);
        }
        throw new IOException("GitHub 暂无对应通道的发布清单");
    }

    private static JSONObject asset(JSONArray assets, String name) throws Exception {
        for (int j = 0; j < assets.length(); j++) {
            JSONObject item = assets.getJSONObject(j);
            if (name.equals(item.optString("name"))) return item;
        }
        return null;
    }
}
