package com.zuoqirun.lyricscompanion;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** Loaded only for idle settings previews. Never published to the music store. */
final class PreviewTrack {
    private static final LrcTimeline LINES = LrcTimeline.parse(
            "[00:00.00]天边还有一点微光\n[00:04.00]风穿过城市的街道\n"
                    + "[00:08.00]一路听见星光\n[00:12.00]下一站是清晨\n[00:16.00]天色渐亮", "");
    static final MusicSnapshot SAMPLE = new MusicSnapshot(true, false, "示例歌词", "沿途", "歌词伴侣",
            cover(), 20000L, 9600L, true, true, "示例", LINES.at(9600L), LINES.renderLines());

    private static Bitmap cover() {
        Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 0, 218, new int[] {
                0xFF152A55, 0xFF665492, 0xFFF69A83}, null, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        paint.setShader(null);
        paint.setColor(0xFFFFE0B9);
        canvas.drawCircle(164, 117, 36, paint);
        for (int layer = 0; layer < 3; layer++) {
            Path hills = new Path();
            hills.moveTo(0, 256);
            for (int x = 0; x <= 256; x += 4) {
                hills.lineTo(x, 144 + 34 * layer + (float) Math.sin(x * .021 + 2 * layer) * 23);
            }
            hills.lineTo(256, 256);
            hills.close();
            paint.setColor(layer == 0 ? 0xFF695583 : layer == 1 ? 0xFF3A3D6D : 0xFF192C51);
            canvas.drawPath(hills, paint);
        }
        return bitmap;
    }

    private PreviewTrack() { }
}
