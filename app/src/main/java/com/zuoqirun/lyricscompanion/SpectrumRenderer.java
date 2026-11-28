package com.zuoqirun.lyricscompanion;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/** Shared, stateless spectrum painter used by every lyric surface. */
final class SpectrumRenderer {
    private static final int[] RAINBOW_COLORS =
            {0xFFFF5E7D, 0xFFFFC857, 0xFF55EFC4, 0xFF54A0FF, 0xFFB76DFF};
    /** Canvas drawing happens on a UI thread; keep its temporary geometry off the GC path. */
    private static final ThreadLocal<DrawScratch> SCRATCH = new ThreadLocal<DrawScratch>() {
        @Override protected DrawScratch initialValue() { return new DrawScratch(); }
    };
    private SpectrumRenderer() { }

    /** 默认柱宽系数：原来写死的 {@code slot * 0.58}。 */
    static final float DEFAULT_BAR_WIDTH = 0.58f;
    /** 波点样式相对柱状的宽度比例：原来 0.34 / 0.58。 */
    private static final float DOT_WIDTH_RATIO = 0.34f / 0.58f;

    /**
     * @param bandCount   渲染段数；与 {@code levels} 不同时先重采样（issue #191）。0/负数表示原样。
     * @param widthFactor 柱宽系数，0.58 即原来的固定值。
     */
    static void draw(Canvas canvas, Paint paint, RectF bounds, float[] levels, String style,
                     String colorMode, int baseColor, int customColor, int[] artworkPalette,
                     int bandCount, float widthFactor) {
        if (bounds.width() <= 1f || bounds.height() <= 1f || levels == null || levels.length == 0) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(null);
        DrawScratch scratch = SCRATCH.get();
        float[] source = levels;
        int requested = bandCount <= 0 ? levels.length : bandCount;
        if (requested != levels.length) {
            if (scratch.resampled == null || scratch.resampled.length != requested) {
                scratch.resampled = new float[requested];
            }
            SpectrumMath.resample(levels, scratch.resampled);
            source = scratch.resampled;
        }
        int count = source.length;
        float slot = bounds.width() / count;
        float factor = widthFactor <= 0f ? DEFAULT_BAR_WIDTH
                : Math.max(0.05f, Math.min(1f, widthFactor));
        if ("dots".equals(style)) factor *= DOT_WIDTH_RATIO;
        float itemWidth = Math.max(1f, slot * factor);
        Path wave = "wave".equals(style) ? scratch.wave : null;
        if (wave != null) wave.reset();
        RectF item = scratch.item;
        for (int i = 0; i < count; i++) {
            float level = clamp(source[i]);
            int color = colorAt(i, count, colorMode, baseColor, customColor, artworkPalette);
            paint.setColor(withAlpha(color, 220));
            float centerX = bounds.left + slot * (i + 0.5f);
            float height = Math.max(itemWidth, bounds.height() * (0.10f + level * 0.90f));
            if (wave != null) {
                float y = bounds.bottom - height;
                if (i == 0) wave.moveTo(centerX, y); else wave.lineTo(centerX, y);
            } else if ("mirror".equals(style)) {
                float half = height * 0.5f;
                item.set(centerX - itemWidth / 2f, bounds.centerY() - half,
                        centerX + itemWidth / 2f, bounds.centerY() + half);
                canvas.drawRoundRect(item, itemWidth / 2f, itemWidth / 2f, paint);
            } else if ("dots".equals(style)) {
                float radius = itemWidth * 0.5f;
                canvas.drawCircle(centerX, bounds.bottom - height + radius, radius, paint);
            } else {
                float radius = "capsule".equals(style) ? itemWidth / 2f : itemWidth * 0.24f;
                item.set(centerX - itemWidth / 2f, bounds.bottom - height,
                        centerX + itemWidth / 2f, bounds.bottom);
                canvas.drawRoundRect(item, radius, radius, paint);
            }
        }
        if (wave != null) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, bounds.height() * 0.055f));
            if ("rainbow".equals(colorMode)) {
                paint.setShader(new LinearGradient(bounds.left, 0f, bounds.right, 0f,
                        RAINBOW_COLORS, null, Shader.TileMode.CLAMP));
            } else if ("artwork".equals(colorMode) && artworkPalette != null
                    && artworkPalette.length > 1) {
                paint.setShader(new LinearGradient(bounds.left, 0f, bounds.right, 0f,
                        artworkPalette, null, Shader.TileMode.CLAMP));
            } else {
                paint.setColor(withAlpha("custom".equals(colorMode) ? customColor : baseColor, 225));
            }
            canvas.drawPath(wave, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    static int colorAt(int index, int count, String mode, int baseColor, int customColor,
                       int[] artworkPalette) {
        if ("rainbow".equals(mode)) {
            return hslColor((index * 360f / Math.max(1, count)) % 360f, 0.82f, 0.62f);
        }
        if ("artwork".equals(mode) && artworkPalette != null && artworkPalette.length > 0) {
            return artworkPalette[Math.min(artworkPalette.length - 1,
                    index * artworkPalette.length / Math.max(1, count))];
        }
        if ("custom".equals(mode) && customColor != 0) return customColor;
        return baseColor;
    }

    private static final class DrawScratch {
        final Path wave = new Path();
        final RectF item = new RectF();
        /** 重采样缓冲：只在渲染段数变化时重建。 */
        float[] resampled;
    }

    private static int hslColor(float hue, float saturation, float lightness) {
        float chroma = (1f - Math.abs(2f * lightness - 1f)) * saturation;
        float section = hue / 60f;
        float x = chroma * (1f - Math.abs(section % 2f - 1f));
        float red = 0f;
        float green = 0f;
        float blue = 0f;
        if (section < 1f) { red = chroma; green = x; }
        else if (section < 2f) { red = x; green = chroma; }
        else if (section < 3f) { green = chroma; blue = x; }
        else if (section < 4f) { green = x; blue = chroma; }
        else if (section < 5f) { red = x; blue = chroma; }
        else { red = chroma; blue = x; }
        float match = lightness - chroma / 2f;
        int r = Math.round((red + match) * 255f);
        int g = Math.round((green + match) * 255f);
        int b = Math.round((blue + match) * 255f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    private static float clamp(float value) { return Math.max(0f, Math.min(1f, value)); }
}
