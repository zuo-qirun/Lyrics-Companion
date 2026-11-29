package com.zuoqirun.lyricscompanion;

/**
 * 面板开关的取值规则：新键优先，其次回退到旧样式留下的键（issue #197 的重构）。
 *
 * <p>新键按「屏」存一份，紧凑 / Refined / AMLL / 自定义布局共用同一个值；旧键只读，
 * 保证升级用户与老分享码继续生效。规则单独拆成纯函数，JVM 单测不需要 Context。
 */
final class PanelSwitchDefaults {
    private PanelSwitchDefaults() { }

    /**
     * @param shared      共用键的值；从未设置时为 {@code null}
     * @param styleLegacy 旧样式键的值；从未设置时为 {@code null}
     * @param fallback    两者都没有时使用的默认值
     */
    static boolean resolve(Boolean shared, Boolean styleLegacy, boolean fallback) {
        if (shared != null) return shared;
        if (styleLegacy != null) return styleLegacy;
        return fallback;
    }

    /**
     * 「显示歌名与歌手」在没单独设过时的默认值。
     *
     * <p>只有老用户把合并开关（{@code compact_show_cover}）关掉过才跟着关：升级后观感不变，新用户
     * 关掉封面只关封面，歌名歌手仍然照常显示（issue #197 的原意）。
     *
     * @param legacyCompactCover 旧合并开关的值；从未设置时为 {@code null}
     */
    static boolean metadataFallback(Boolean legacyCompactCover) {
        return !Boolean.FALSE.equals(legacyCompactCover);
    }
}
