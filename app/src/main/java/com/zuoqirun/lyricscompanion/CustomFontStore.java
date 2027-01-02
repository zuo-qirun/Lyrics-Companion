package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.os.Build;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Button;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.Locale;

/** Stores a user-selected lyric font in private app storage so overlays outlive URI grants. */
final class CustomFontStore {
    private static final String DIRECTORY = "lyrics-fonts";
    private static final long MAX_FONT_BYTES = 64L * 1024L * 1024L;
    private static final String FONT_FILE_NAME = "lyrics-custom-font";
    private static final int SFNT_TRUETYPE = 0x00010000;
    private static final int SFNT_TRUE = 0x74727565;
    private static final int SFNT_TYP1 = 0x74797031;
    private static final int SFNT_OTTO = 0x4F54544F;
    private static final int TTCF = 0x74746366;
    private static String cachedFileName = "";
    private static Typeface cachedTypeface;

    private CustomFontStore() {}

    static String importFont(Context context, Uri uri) throws IOException {
        String displayName = displayName(context, uri);
        String extension = extension(displayName);
        String mime = context.getContentResolver().getType(uri);
        DiagnosticLog.record(context, "Font", "selected mime=" + mime + " extension=" + extension
                + " provider=" + uri.getAuthority());
        if (mime != null && mime.startsWith("image/")) {
            throw new IOException("选择器返回了图片，请改用扫描字体目录或在文件管理器中打开字体");
        }
        if (!isSupportedExtension(extension)) {
            DiagnosticLog.record(context, "Font", "rejected extension=" + extension);
            throw new IOException("请选择 .ttf、.otf 或 .ttc 字体文件");
        }
        File directory = new File(context.getFilesDir(), DIRECTORY);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("无法创建字体存储目录");
        }
        String targetName = FONT_FILE_NAME + "." + extension;
        File temporary = new File(directory, FONT_FILE_NAME + ".pending." + extension);
        File target = new File(directory, targetName);
        try {
            copyWithLimit(context.getContentResolver().openInputStream(uri), temporary);
            if (!isRecognizedFontFile(temporary)) {
                DiagnosticLog.record(context, "Font", "rejected malformed " + extension + " file");
                throw new IOException("该文件不是完整的 TrueType、OpenType 或字体集合文件");
            }
            if (target.exists() && !target.delete()) {
                throw new IOException("无法替换原来的字体文件");
            }
            if (!temporary.renameTo(target)) throw new IOException("无法保存字体文件");
            removeOtherFonts(directory, targetName);
            AppPreferences.setCustomFontFile(context, targetName);
            // Do not retain a Typeface created from a temporary path. Older Android builds may
            // defer native font reads until drawing, after that temporary file has been removed.
            cachedFileName = "";
            cachedTypeface = null;
            if (load(context) == null) {
                clear(context);
                DiagnosticLog.record(context, "Font", "Android loader rejected " + extension + " file");
                throw new IOException("车机无法加载该字体，已恢复系统字体");
            }
            DiagnosticLog.record(context, "Font", "imported " + extension + " file");
            return displayName;
        } catch (RuntimeException error) {
            DiagnosticLog.record(context, "Font", "loader exception=" + error.getClass().getSimpleName());
            throw new IOException("该文件不是可用的 Android 字体", error);
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    static Typeface load(Context context) {
        String storedName = safeFileName(AppPreferences.customFontFile(context));
        if (storedName.isEmpty()) return null;
        if (storedName.equals(cachedFileName) && cachedTypeface != null) return cachedTypeface;
        File file = new File(new File(context.getFilesDir(), DIRECTORY), storedName);
        if (!isSupportedExtension(extension(storedName))
                || !file.isFile() || !isRecognizedFontFile(file)) {
            DiagnosticLog.record(context, "Font", "cleared invalid stored font");
            clearInvalidFont(context, file);
            return null;
        }
        try {
            Typeface typeface = Typeface.createFromFile(file);
            cachedFileName = storedName;
            cachedTypeface = typeface;
            return typeface;
        } catch (RuntimeException ignored) {
            DiagnosticLog.record(context, "Font", "stored loader exception="
                    + ignored.getClass().getSimpleName());
            clearInvalidFont(context, file);
            return null;
        }
    }

    static String selectedFontLabel(Context context) {
        String storedName = safeFileName(AppPreferences.customFontFile(context));
        return storedName.isEmpty() ? "系统默认字体" : storedName;
    }

    static void clear(Context context) {
        String storedName = safeFileName(AppPreferences.customFontFile(context));
        if (!storedName.isEmpty()) {
            File file = new File(new File(context.getFilesDir(), DIRECTORY), storedName);
            if (file.isFile()) file.delete();
        }
        AppPreferences.setCustomFontFile(context, "");
        cachedFileName = "";
        cachedTypeface = null;
    }

    /** Applies the selected typeface to ordinary Android text widgets in each settings screen. */
    static void applyToViewTree(Context context, View view) {
        if (view == null) return;
        applyToViewTree(context, view, load(context), AppPreferences.settingsUiScale(context));
    }

    private static void applyToViewTree(Context context, View view, Typeface typeface, int uiScale) {
        Object applied = view.getTag(R.id.settings_ui_scale_applied);
        int previousScale = applied instanceof Integer ? (Integer) applied : 100;
        float ratio = uiScale / (float) previousScale;
        if (ratio != 1f) {
            ViewGroup.LayoutParams params = view.getLayoutParams();
            if (params != null) {
                if (params.width > 0) params.width = Math.round(params.width * ratio);
                if (params.height > 0) params.height = Math.round(params.height * ratio);
                if (params instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
                    margins.leftMargin = Math.round(margins.leftMargin * ratio);
                    margins.rightMargin = Math.round(margins.rightMargin * ratio);
                    margins.topMargin = Math.round(margins.topMargin * ratio);
                    margins.bottomMargin = Math.round(margins.bottomMargin * ratio);
                }
                view.setLayoutParams(params);
            }
            view.setPadding(Math.round(view.getPaddingLeft() * ratio), Math.round(view.getPaddingTop() * ratio),
                    Math.round(view.getPaddingRight() * ratio), Math.round(view.getPaddingBottom() * ratio));
            view.setMinimumHeight(Math.round(view.getMinimumHeight() * ratio));
            view.setMinimumWidth(Math.round(view.getMinimumWidth() * ratio));
        }
        view.setTag(R.id.settings_ui_scale_applied, uiScale);
        if (view instanceof TextView) {
            TextView textView = (TextView) view;
            if (ratio != 1f) {
                textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, textView.getTextSize() * ratio);
                if (textView.getMinHeight() >= 0) textView.setMinHeight(Math.round(textView.getMinHeight() * ratio));
                if (textView.getMinWidth() >= 0) textView.setMinWidth(Math.round(textView.getMinWidth() * ratio));
            }
            if (uiScale > 100 && textView instanceof Button) {
                textView.setSingleLine(false);
                textView.setEllipsize(null);
                ViewGroup.LayoutParams params = textView.getLayoutParams();
                if (params != null && params.height > 0) {
                    textView.setMinHeight(Math.max(textView.getMinHeight(), params.height));
                    params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    textView.setLayoutParams(params);
                }
            }
            if (typeface != null) {
                Typeface existing = textView.getTypeface();
                int style = existing == null ? Typeface.NORMAL : existing.getStyle();
                Typeface styledTypeface = Typeface.create(typeface, style);
                // A display font can be a valid TTF/OTF while still omitting CJK glyphs. On Android
                // 6.0+ verify the visible text before replacing the system fallback chain.
                if (canRender(textView.getText(), styledTypeface)) textView.setTypeface(styledTypeface);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            if (uiScale > 100 && group instanceof LinearLayout
                    && ((LinearLayout) group).getOrientation() == LinearLayout.HORIZONTAL
                    && group.getId() != R.id.main_navigation && group.getId() != R.id.settings_tabs
                    && group.getChildCount() > 1) {
                boolean buttonsOnly = true;
                for (int i = 0; i < group.getChildCount(); i++) buttonsOnly &= group.getChildAt(i) instanceof Button;
                if (buttonsOnly) {
                    ((LinearLayout) group).setOrientation(LinearLayout.VERTICAL);
                    for (int i = 0; i < group.getChildCount(); i++) {
                        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) group.getChildAt(i).getLayoutParams();
                        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        params.weight = 0;
                    }
                    ViewGroup.LayoutParams params = group.getLayoutParams();
                    if (params != null) params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                }
            }
            for (int i = 0; i < group.getChildCount(); i++) {
                applyToViewTree(context, group.getChildAt(i), typeface, uiScale);
            }
        }
    }

    static boolean canRender(CharSequence text, Typeface typeface) {
        if (text == null || text.length() == 0 || typeface == null || Build.VERSION.SDK_INT < 23) {
            return true;
        }
        Paint paint = new Paint();
        paint.setTypeface(typeface);
        String value = text.toString();
        for (int index = 0; index < value.length();) {
            int codePoint = value.codePointAt(index);
            index += Character.charCount(codePoint);
            if (!Character.isWhitespace(codePoint) && !paint.hasGlyph(new String(Character.toChars(codePoint)))) {
                return false;
            }
        }
        return true;
    }

    private static void copyWithLimit(InputStream input, File destination) throws IOException {
        if (input == null) throw new IOException("无法读取所选字体文件");
        long copied = 0L;
        byte[] buffer = new byte[16 * 1024];
        try (InputStream source = input; OutputStream output = new FileOutputStream(destination)) {
            int count;
            while ((count = source.read(buffer)) != -1) {
                copied += count;
                if (copied > MAX_FONT_BYTES) throw new IOException("字体文件不能超过 64 MB");
                output.write(buffer, 0, count);
            }
        }
    }

    private static String displayName(Context context, Uri uri) {
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (RuntimeException ignored) {
            // Fall through to the last URI segment.
        } finally {
            if (cursor != null) cursor.close();
        }
        String segment = uri.getLastPathSegment();
        return segment == null ? "font.ttf" : segment;
    }

    private static void removeOtherFonts(File directory, String keepName) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (!file.getName().equals(keepName) && file.isFile()) file.delete();
        }
    }

    private static String extension(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean isSupportedExtension(String extension) {
        return "ttf".equals(extension) || "otf".equals(extension) || "ttc".equals(extension);
    }

    /**
     * Filters truncated or falsely named files before they reach Typeface. Android 11 supports
     * TrueType, OpenType/CFF and TrueType collections, including variable fonts.
     */
    static boolean isRecognizedFontFile(File file) {
        if (file == null || !file.isFile() || file.length() < 12 || file.length() > MAX_FONT_BYTES) {
            return false;
        }
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            int signature = input.readInt();
            if (signature != TTCF) return isSaneSfnt(input, 0L, file.length());
            input.readInt(); // TTC version
            long fontCount = input.readInt() & 0xFFFFFFFFL;
            if (fontCount < 1 || fontCount > 64) return false;
            for (int index = 0; index < fontCount; index++) {
                input.seek(12L + index * 4L);
                long offset = input.readInt() & 0xFFFFFFFFL;
                if (!isSaneSfnt(input, offset, file.length())) return false;
            }
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean isSaneSfnt(RandomAccessFile input, long start, long fileLength)
            throws IOException {
        if (start < 0 || start > fileLength - 12) return false;
        input.seek(start);
        int version = input.readInt();
        if (version != SFNT_TRUETYPE && version != SFNT_TRUE
                && version != SFNT_TYP1 && version != SFNT_OTTO) return false;
        int tableCount = input.readUnsignedShort();
        if (tableCount < 1 || tableCount > 256 || start > fileLength - 12L - tableCount * 16L) {
            return false;
        }
        input.skipBytes(6);
        for (int index = 0; index < tableCount; index++) {
            input.readInt(); // tag
            input.readInt(); // checksum
            long offset = input.readInt() & 0xFFFFFFFFL;
            long length = input.readInt() & 0xFFFFFFFFL;
            if (offset > fileLength || length > fileLength - offset) return false;
        }
        return true;
    }

    private static void clearInvalidFont(Context context, File file) {
        if (file.isFile()) file.delete();
        AppPreferences.setCustomFontFile(context, "");
        cachedFileName = "";
        cachedTypeface = null;
    }

    private static String safeFileName(String value) {
        if (value == null || value.isEmpty()) return "";
        return new File(value).getName().equals(value) ? value : "";
    }
}
