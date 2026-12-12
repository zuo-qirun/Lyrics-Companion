package com.zuoqirun.lyricscompanion;

/** Geometry for a clear upper cover fading into the day/night background. */
final class CoverFadeLayout {
    private CoverFadeLayout() { }

    static float coverBottom(float height, int percent) {
        return Math.max(1f, height) * Math.max(40, Math.min(70, percent)) / 100f;
    }

    static float fadeStart(float height, int coverPercent, int fadePercent) {
        return Math.max(0f, coverBottom(height, coverPercent)
                - Math.max(1f, height) * Math.max(0, Math.min(40, fadePercent)) / 100f);
    }

    /**
     * 未配置背景色时胶囊底的 alpha：不透明度 100% 必须真的不透明（issue #220）。
     *
     * <p>旧的实现把上限写成 {@code active ? 217 : 166}，用户把滑杆拉满也只到 85%，看上去永远"半透明"；
     * 217 本来只是「默认不透明度 88%」对应的大致值，不该当上限。现在按 0–100% 线性映射到 0–255。
     */
    static int capsuleAlpha(int opacity) {
        return Math.round(Math.max(0, Math.min(100, opacity)) * 2.55f);
    }
}
