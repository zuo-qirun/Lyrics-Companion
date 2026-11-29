package com.zuoqirun.lyricscompanion;

/**
 * 紧凑样式「只显示歌名 / 歌手」时那一块文字的纯几何计算（issue #197）。
 *
 * <p>封面与歌名 / 歌手拆成两个开关后，出现了一种新版面：没有封面、但歌名与歌手仍在。
 * 这块文字改排在歌词上方，歌词区要从文字块下面开始，不再给封面预留右边那一列。
 * 这里只算高度与顶边，不读偏好、不碰 Canvas，便于用 JVM 单测钉住「关封面时版面内收、
 * 歌名歌手不被歌词盖住」这条规则。
 */
final class CompactMetadataLayout {
    private CompactMetadataLayout() { }

    /** 歌名 + 间隔 + 歌手占的高度（从内容顶边算到歌手文字底边）。 */
    static float blockHeight(float titleSize, float titleToArtistGap, float artistSize) {
        return Math.max(0f, titleSize) + Math.max(0f, titleToArtistGap) + Math.max(0f, artistSize);
    }

    /** 只显示歌名 / 歌手时歌词区的顶边：文字块下沿再留一点间距，免得歌词贴着歌手那一行。 */
    static float lyricTop(float pad, float blockHeight, float gap) {
        return pad + Math.max(0f, blockHeight) + Math.max(0f, gap);
    }
}
