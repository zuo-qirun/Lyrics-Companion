package com.zuoqirun.lyricscompanion;

/**
 * 这张图能不能当封面用（issue #199）。
 *
 * <p>车机播放器除了 {@code ALBUM_ART} / {@code ART} 之外，经常顺带给出
 * {@code DISPLAY_ICON}（会话小图标）；酷我车机版（{@code cn.kuwo.kwmusiccar}）在切歌后
 * 有时只更新这个字段，或者换上一张很小的纯黑图。它被当成专辑封面画进圆形封面区就是一个
 * 黑方块，而且此时 {@code albumArt != null}，联网兜底也不会触发——车机用户看到的正是
 * 「第一首正常、之后全是黑方块」。
 *
 * <p>这里只做纯判定，像素采样交给调用方（{@code ModernMediaSessionReader} 会把 Bitmap
 * 缩到 6×6 再取像素），因此可以直接在 JVM 单测里覆盖。
 */
final class AlbumArtQualityRules {
    /** 低于这个边长的图片当图标看，不当封面。 */
    static final int MIN_COVER_EDGE = 96;
    /** 全部采样点亮度都低于这个值就判定为纯黑占位。 */
    static final int DARK_LUMA = 18;
    /** 采样点之间最大通道差小于这个值就判定为纯色块。 */
    static final int FLAT_SPREAD = 12;

    private AlbumArtQualityRules() { }

    static boolean usableSize(int width, int height) {
        return width >= MIN_COVER_EDGE && height >= MIN_COVER_EDGE;
    }

    /**
     * 采样像素是否"像一张真实的封面"：既不是纯黑占位，也不是单色块。
     *
     * @param argbPixels ARGB_8888 采样像素；空数组按不可用处理
     */
    static boolean usablePixels(int[] argbPixels) {
        if (argbPixels == null || argbPixels.length == 0) return false;
        int minLuma = 255;
        int maxLuma = 0;
        int minChannel = 255;
        int maxChannel = 0;
        for (int pixel : argbPixels) {
            int red = (pixel >> 16) & 0xff;
            int green = (pixel >> 8) & 0xff;
            int blue = pixel & 0xff;
            int luma = (red * 299 + green * 587 + blue * 114) / 1000;
            minLuma = Math.min(minLuma, luma);
            maxLuma = Math.max(maxLuma, luma);
            minChannel = Math.min(minChannel, Math.min(red, Math.min(green, blue)));
            maxChannel = Math.max(maxChannel, Math.max(red, Math.max(green, blue)));
        }
        if (maxLuma < DARK_LUMA) return false;
        return maxChannel - minChannel >= FLAT_SPREAD || maxLuma - minLuma >= FLAT_SPREAD;
    }
}
