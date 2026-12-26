package com.zuoqirun.lyricscompanion;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseFallbackTest {
    private JSONObject release(boolean beta, int code) throws Exception {
        String tag = "apk-" + code + "-abc";
        String path = "https://github.com/zuo-qirun/Lyrics-Companion/releases/download/" + tag + "/";
        JSONArray assets = new JSONArray();
        for (String name : new String[]{"release-update.json", "app.apk"}) {
            assets.put(new JSONObject().put("name", name).put("size", 123)
                    .put("browser_download_url", path + name));
        }
        return new JSONObject().put("tag_name", tag).put("prerelease", beta).put("assets", assets);
    }

    private JSONObject manifest() throws Exception {
        return new JSONObject().put("packageName", "example").put("channel", "stable")
                .put("versionCode", 20).put("assetName", "app.apk").put("size", 123)
                .put("sha256", "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
    }

    private JSONObject read(JSONObject manifest) throws Exception {
        String list = new JSONArray().put(release(true, 21)).put(release(false, 20)).toString();
        return ReleaseFallback.load("stable", "example",
                url -> url.equals(ReleaseFallback.API) ? list : manifest.toString());
    }

    @Test public void attachesApkFromSameStableRelease() throws Exception {
        assertTrue(read(manifest()).getString("apkUrl").endsWith("/apk-20-abc/app.apk"));
    }

    @Test public void mismatchedReleasesAreRejected() throws Exception {
        for (String key : new String[]{"packageName", "channel", "assetName", "sha256", "size", "versionCode"}) {
            JSONObject invalid = manifest().put(key, key.equals("size") || key.equals("versionCode") ? 19 : "wrong");
            assertThrows(java.io.IOException.class, () -> read(invalid));
        }
    }
}
