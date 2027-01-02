package com.zuoqirun.lyricscompanion;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import androidx.core.graphics.PathParser;

/** Original 24-unit line icons, rendered at the host row's density. */
final class SettingsIcon extends Drawable {
    enum Symbol {
        HOME("M3 10L12 3L21 10V20H15V14H9V20H3Z"),
        DISPLAY("M3 4H21V17H3ZM12 17V21M7 21H17"),
        LYRICS("M4 5H20M4 10H15M4 15H20M4 20H12"),
        SETTINGS("M3 6H8M12 6H21M3 12H13M17 12H21M3 18H6M10 18H21"
                + "M12 6A2 2 0 1 1 8 6A2 2 0 1 1 12 6M17 12A2 2 0 1 1 13 12A2 2 0 1 1 17 12"
                + "M10 18A2 2 0 1 1 6 18A2 2 0 1 1 10 18"),
        SHIELD("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5ZM8 12L11 15L16 9"),
        POWER("M12 2V12M6 6A9 9 0 1 0 18 6"),
        TYPE("M3 19L9 4L15 19M5 14H13M16 10H22M19 10V19"),
        SPEED("M4 18A9 9 0 1 1 20 18ZM12 14L17 8M8 8L9 9M5 13H6"),
        UPDATE("M20 9A8 8 0 1 0 20 15M20 4V9H15M12 7V16M9 13L12 16L15 13"),
        DATA("M4 6Q12 0 20 6V18Q12 24 4 18ZM4 6Q12 12 20 6M4 12Q12 18 20 12"),
        CHAT("M4 4H20V17H11L5 21V17H3V4ZM8 9H16M8 13H12"),
        INFO("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12M12 11V17M12 7V7.5"),
        MUSIC("M9 17A3 3 0 1 1 3 17A3 3 0 1 1 9 17V6L20 3V14A3 3 0 1 1 14 14A3 3 0 1 1 20 14"),
        FOLDER("M3 5H10L12 8H21V19H3ZM3 10H21"),
        WAVE("M3 10V14M7.5 6V18M12 3V21M16.5 8V16M21 10V14"),
        CLOCK("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12M12 6V12L16 14"),
        CHOICE("M6 9L12 3L18 9M6 15L12 21L18 15"),
        NEXT("M9 5L16 12L9 19"),
        BACK("M15 4L7 12L15 20"),
        SEARCH("M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M15 15L21 21"),
        CLOSE("M6 6L18 18M18 6L6 18");

        final String path;
        Symbol(String path) { this.path = path; }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path;
    private final int size;

    SettingsIcon(Symbol symbol, int color, int size) {
        this.size = size;
        path = PathParser.createPathFromPathData(symbol.path);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
    }

    @Override public void draw(Canvas canvas) {
        canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
}
