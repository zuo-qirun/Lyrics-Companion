package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LocalPhotos {
    static final String TREE = "local_photo_tree";
    static final String BACKGROUND = "local_photo_background";
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile Map<String, List<ArtistPortraitRepository.Photo>> index;
    private static boolean loading;
    private static int generation;

    static String artist(String filename) {
        if (filename == null || !filename.matches("(?i).+[.](jpg|png|jpeg|webp)")) return "";
        String base = filename.substring(0, filename.lastIndexOf('.')).replaceFirst("[-_][0-9]+$", "");
        return UserPortraitStore.normalize(base);
    }

    static void selectTree(Context context, String tree) {
        String previous = AppPreferences.get(context).getString(TREE, "");
        AppPreferences.get(context).edit().putString(TREE, tree).apply();
        reset();
        if (!previous.isEmpty() && !previous.equals(tree)
                && !AppPreferences.localLyricDirectoryUris(context).contains(previous)) {
            try {
                context.getContentResolver().releasePersistableUriPermission(Uri.parse(previous),
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (RuntimeException ignored) { /* Permission was already revoked. */ }
        }
    }

    private static synchronized void reset() {
        index = null;
        generation++;
        loading = false;
    }

    // A single, bounded index for the shared photo library. No provider calls on the UI thread.
    static synchronized List<ArtistPortraitRepository.Photo> find(Context context, String artist) {
        if (Build.VERSION.SDK_INT < 21) return null;
        String tree = AppPreferences.get(context).getString(TREE, "");
        if (tree.isEmpty()) return null;
        if (index != null) return index.get(UserPortraitStore.normalize(artist));
        if (!loading) {
            loading = true;
            int expected = generation;
            Context app = context.getApplicationContext();
            IO.execute(() -> {
                Map<String, List<ArtistPortraitRepository.Photo>> result;
                try {
                    result = scan(app, tree);
                } catch (RuntimeException failed) {
                    result = Collections.emptyMap();
                    DiagnosticLog.record(app, "Portrait", "local directory unavailable");
                }
                synchronized (LocalPhotos.class) {
                    if (expected != generation) return;
                    index = result;
                    loading = false;
                }
            });
        }
        return Collections.emptyList();
    }

    @android.annotation.TargetApi(21)
    private static Map<String, List<ArtistPortraitRepository.Photo>> scan(Context app, String address) {
        Uri root = Uri.parse(address);
        Uri listing = DocumentsContract.buildChildDocumentsUriUsingTree(root, DocumentsContract.getTreeDocumentId(root));
        Map<String, List<ArtistPortraitRepository.Photo>> result = new HashMap<>();
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE};
        try (Cursor rows = app.getContentResolver().query(listing, columns, null, null, null)) {
            if (rows == null) throw new IllegalStateException("目录不可用");
            int count = 0;
            while (count++ < 3000 && rows.moveToNext()) {
                String name = rows.getString(1);
                String artist = artist(name);
                if (artist.isEmpty() || rows.getLong(2) > UserPortraitStore.MAX_BYTES) continue;
                List<ArtistPortraitRepository.Photo> photos = result.get(artist);
                if (photos == null) result.put(artist, photos = new ArrayList<>());
                if (photos.size() < 32) {
                    Uri uri = DocumentsContract.buildDocumentUriUsingTree(root, rows.getString(0));
                    photos.add(new ArtistPortraitRepository.Photo(uri.toString(), "", name));
                }
            }
        }
        for (List<ArtistPortraitRepository.Photo> photos : result.values()) {
            Collections.sort(photos, (first, second) -> first.credit.compareToIgnoreCase(second.credit));
        }
        return result;
    }

    static File background(Context context, int slot) {
        return new File(context.getFilesDir(), "panel-background-" + slot + ".img");
    }

    static boolean saveBackground(Context context, int slot, Uri source) {
        File target = background(context, slot);
        File temp = new File(target.getPath() + ".tmp");
        try {
            try (InputStream input = context.getContentResolver().openInputStream(source);
                 FileOutputStream output = new FileOutputStream(temp)) {
                if (input == null) return false;
                byte[] buffer = new byte[8192];
                int total = 0;
                int size;
                while ((size = input.read(buffer)) != -1) {
                    total += size;
                    if (total > UserPortraitStore.MAX_BYTES) return false;
                    output.write(buffer, 0, size);
                }
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(temp.getPath(), bounds);
            return bounds.outWidth > 0 && bounds.outHeight > 0 && temp.renameTo(target);
        } catch (Exception failed) {
            return false;
        } finally {
            if (temp.exists()) temp.delete();
        }
    }
}
