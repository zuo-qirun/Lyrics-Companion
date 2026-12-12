package com.zuoqirun.lyricscompanion;

import android.app.Activity;
import android.content.Context;
import android.graphics.Point;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Explicit full appearance recipes. Runtime performance profiles never call this code. */
final class AppearancePresets {
    static final String[] NAMES = {"全屏大字", "封面沉浸", "简洁单行", "夜间低调", "灵动胶囊"};
    private static final String[] DESCRIPTIONS = {"纯歌词 · 三行大字", "Refined · 封面虚化",
            "HUD · 单行无封面", "纯歌词 · 柔和灰蓝", "灵动岛 · 顶部居中"};
    private AppearancePresets() { }

    static String style(int preset) { return preset == 4 ? "island" : preset == 1 ? "refined" : preset == 2 ? "compact" : "pure"; }

    static void show(Activity activity, boolean secondary, Point screenDp, Runnable applied) {
        float density = activity.getResources().getDisplayMetrics().density;
        int gap = Math.round(8 * density);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(2 * gap, gap, 2 * gap, gap);
        scroll.addView(list);
        androidx.appcompat.app.AlertDialog gallery = new MaterialAlertDialogBuilder(activity)
                .setTitle("样式库 · " + (secondary ? "当前副屏" : "主屏"))
                .setView(scroll).setNegativeButton("取消", null).create();
        for (int i = 0; i < NAMES.length; i++) {
            int preset = i;
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(gap, gap, gap, gap);
            GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(2 * gap);
            background.setColor(0xFF122238);
            row.setBackground(background);
            row.addView(new Thumbnail(activity, preset), new LinearLayout.LayoutParams(11 * gap, 7 * gap));
            TextView title = new TextView(activity);
            title.setText(String.format(java.util.Locale.ROOT, "%s%n%s", NAMES[i], DESCRIPTIONS[i]));
            title.setTextColor(0xFFE2EDFC);
            title.setTextSize(14);
            title.setLineSpacing(gap / 2f, 1f);
            title.setPadding(gap, 0, 0, 0);
            row.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setContentDescription("查看预设 " + NAMES[i] + "，" + DESCRIPTIONS[i]);
            row.setOnClickListener(v -> new MaterialAlertDialogBuilder(activity)
                    .setTitle(NAMES[preset]).setMessage((preset == 4 ? "灵动岛将隐藏播放按钮，可在位置与交互中重新开启。\n" : "")
                            + "将替换本屏的样式、尺寸、字号、配色、动效和位置。"
                            + "部分选项（如封面）由本屏多个样式共用。其它屏幕保持不变。")
                    .setNegativeButton("返回", null).setPositiveButton("套用", (dialog, which) -> {
                        gallery.dismiss();
                        apply(activity, secondary, preset, screenDp.x, screenDp.y);
                        applied.run();
                    }).show());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = gap;
            list.addView(row, params);
        }
        gallery.show();
    }

    /** Schematic thumbnails do not write temporary preferences or start extra renderers. */
    private static final class Thumbnail extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int preset;

        Thumbnail(Context context, int preset) {
            super(context);
            this.preset = preset;
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.scale(getWidth() / 88f, getHeight() / 56f);
            block(canvas, 0, 0, 88, 56, 10, preset == 1 ? 0xFF584A74 : 0xFF07111F);
            if (preset == 4 || preset == 2) {
                block(canvas, 4, 16, 84, 40, 12, preset == 4 ? 0xFF000000 : 0xFF243F56);
                if (preset == 4) block(canvas, 8, 20, 24, 36, 8, 0xFF64CFD5);
                block(canvas, preset == 4 ? 29 : 14, 26, 74, 30, 2, 0xFFE8F8FF);
                return;
            }
            if (preset == 1) {
                block(canvas, 7, 15, 33, 41, 5, 0xFFFFB995);
                block(canvas, 13, 21, 27, 35, 7, 0xFFAF647E);
            }
            int start = preset == 1 ? 39 : 13;
            block(canvas, start + 6, 14, 69, 17, 2, 0xFF69788B);
            block(canvas, start, 25, 77, 31, 3, preset == 3 ? 0xFFABB8C9 : 0xFFF6F8FF);
            block(canvas, start + 9, 39, 66, 42, 2, 0xFF69788B);
        }

        private void block(Canvas canvas, int x, int y, int right, int bottom, int radius, int color) {
            rect.set(x, y, right, bottom);
            paint.setColor(color);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }

    static int widthDp(int preset, int screenWidth) {
        if (preset == 4) return Math.max(180, Math.min(360, screenWidth));
        return Math.max(120, preset == 2 ? Math.round(screenWidth * .8f) : screenWidth);
    }

    static int heightDp(int preset, int screenHeight) {
        if (preset == 4) return 64;
        return Math.max(70, preset == 2 ? Math.round(screenHeight * .2f) : screenHeight);
    }

    static void apply(Context context, boolean secondary, int preset, int screenWidth, int screenHeight) {
        String style = style(preset);
        AppPreferences.setOverlayStyle(context, secondary, style);
        boolean hud = preset == 2, night = preset == 3, island = preset == 4;
        int width = widthDp(preset, screenWidth);
        int height = heightDp(preset, screenHeight);
        AppPreferences.setPanelWidthDp(context, secondary, width);
        AppPreferences.setPanelHeightDp(context, secondary, height);
        AppPreferences.putDisplayInt(context, secondary, AppPreferences.KEY_TEXT_SCALE, hud || island ? 100 : 150);
        AppPreferences.putDisplayInt(context, secondary, AppPreferences.KEY_OPACITY, hud ? 35 : 100);
        AppPreferences.putDisplayInt(context, secondary, AppPreferences.KEY_STYLE_LYRIC_LINES, hud || island ? 1 : 3);
        if (island) {
            AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_ISLAND_SECOND_ROW, "none");
            AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_ISLAND_CONTROLS, false);
            AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_ISLAND_SHOW_COVER, true);
            AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_ISLAND_BACKGROUND, "solid");
        } else if (hud) {
            // 封面开关现在按屏共用（issue #197），关掉会连带影响同一屏的其它样式，这里按预设意图显式写。
            AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_SHOW_COVER, false);
            AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_COMPACT_SHOW_NEXT_LINE, false);
            AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_COMPACT_SHOW_BARS, false);
        } else if (preset == 1) {
            // 「封面沉浸」必须让封面可见：套用过 HUD 预设的屏幕切到 refined 时不该只剩空位。
            AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_SHOW_COVER, true);
        }
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_REFINED_BACKGROUND_TYPE,
                preset == 1 ? "blur" : "solid");
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_CONTENT_ALIGN, "center");
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_LYRIC_ALIGN, "center");
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_LONG_LINE_MODE, "ellipsize");
        AppPreferences.putDisplayString(context, secondary, AudioVisualRenderer.MODE, "off");
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_LYRIC_EFFECT, "none");
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_CURRENT_LYRIC_COLOR_MODE, "fixed");
        AppPreferences.putDisplayString(context, secondary, AppPreferences.KEY_INACTIVE_LYRIC_COLOR_MODE, "fixed");
        AppPreferences.setLyricColor(context, secondary, night ? 0xFFABB8C9 : 0xFFF6F8FF);
        AppPreferences.setCurrentLyricColor(context, secondary, night ? 0xFFABB8C9 : 0xFFF6F8FF);
        AppPreferences.setInactiveLyricColor(context, secondary, night ? 0xFF69788B : 0xFF9BAFC8);
        AppPreferences.setCurrentLyricLightColor(context, secondary, 0);
        AppPreferences.setCurrentLyricDarkColor(context, secondary, 0);
        AppPreferences.setInactiveLyricLightColor(context, secondary, 0);
        AppPreferences.setInactiveLyricDarkColor(context, secondary, 0);
        AppPreferences.setBackgroundColor(context, secondary, true, preset == 1 ? 0 : 0xFF07111F);
        AppPreferences.setBackgroundColor(context, secondary, false, preset == 1 ? 0 : 0xFF07111F);
        AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_CURRENT_LYRIC_OUTLINE, true);
        AppPreferences.putDisplayBoolean(context, secondary, AppPreferences.KEY_INACTIVE_LYRIC_OUTLINE, true);
        float density = context.getResources().getDisplayMetrics().density;
        AppPreferences.putOverlayPosition(context, secondary, AppPreferences.overlayPositionKey(secondary, style, true),
                hud || island ? Math.round(Math.max(0, screenWidth - width) * density * .5f) : 0);
        AppPreferences.putOverlayPosition(context, secondary, AppPreferences.overlayPositionKey(secondary, style, false),
                hud ? Math.round(screenHeight * density * .1f) : 0);
        AppPreferences.changed(context);
    }
}
