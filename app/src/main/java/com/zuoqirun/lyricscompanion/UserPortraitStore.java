package com.zuoqirun.lyricscompanion;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * User-supplied artist portraits.
 *
 * <p>Each artist owns exactly one file, named by a hash of the normalised artist name so the
 * mapping survives renames of the display text and cannot escape the app directory. Files live in
 * {@code filesDir} instead of the cache directory on purpose: the periodic portrait cache trim
 * must never delete a picture the user picked by hand.
 *
 * <p>Only one portrait per artist: the point of uploading is "show this person", so a second
 * upload replaces the first instead of joining the Wikimedia carousel.
 */
final class UserPortraitStore {
    /** A car photo is rarely larger; refusing bigger files keeps the copy quick on a head unit. */
    static final long MAX_BYTES = 8L * 1024 * 1024;
    private static final String DIRECTORY = "user-portraits";

    private UserPortraitStore() { }

    /** Normalised identity used for matching: uploads are case- and padding-insensitive. */
    static String normalize(String artist) {
        return artist == null ? "" : artist.trim().toLowerCase(Locale.ROOT);
    }

    /** Stable file stem for an artist, or "" when the artist name carries no information. */
    static String key(String artist) {
        String normalized = normalize(artist);
        if (normalized.isEmpty()) return "";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(normalized.getBytes("UTF-8"));
            StringBuilder result = new StringBuilder(32);
            for (int i = 0; i < 16; i++) result.append(String.format(Locale.ROOT, "%02x", digest[i] & 255));
            return result.toString();
        } catch (Exception error) {
            // SHA-256 is mandatory on every Android release; the fallback only keeps the app usable.
            return Integer.toHexString(normalized.hashCode());
        }
    }

    /** The picture for this artist, or null when the name cannot own one yet. */
    static File fileFor(Context context, String artist) {
        String key = key(artist);
        if (key.isEmpty()) return null;
        File directory = new File(context.getApplicationContext().getFilesDir(), DIRECTORY);
        if (!directory.isDirectory() && !directory.mkdirs()) return null;
        return new File(directory, key + ".img");
    }

    static boolean has(Context context, String artist) {
        File file = fileFor(context, artist);
        return file != null && file.isFile() && file.length() > 0;
    }

    /**
     * Streams the picked picture into place. Call from a background thread: providers can be slow
     * and {@link #MAX_BYTES} is enough to stall the UI for a noticeable moment.
     *
     * @return true when the file was replaced; false on oversize, empty, or I/O failure
     */
    static boolean save(Context context, String artist, InputStream input) {
        File file = fileFor(context, artist);
        if (file == null || input == null) return false;
        File temp = new File(file.getPath() + ".tmp");
        long total = 0;
        boolean copied = false;
        try (OutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_BYTES) return false;
                output.write(buffer, 0, count);
            }
            copied = total > 0;
        } catch (Exception error) {
            copied = false;
        } finally {
            if (!copied) temp.delete();
        }
        if (!copied) return false;
        // renameTo replaces on POSIX, but the platform documentation does not promise it.
        if (file.exists() && !file.delete()) { temp.delete(); return false; }
        if (!temp.renameTo(file)) { temp.delete(); return false; }
        ArtistPortraitRepository.invalidate(artist);
        return true;
    }

    /** Removes the uploaded picture, so the Wikimedia fallback takes over again. */
    static boolean clear(Context context, String artist) {
        File file = fileFor(context, artist);
        File temp = file == null ? null : new File(file.getPath() + ".tmp");
        boolean removed = false;
        if (temp != null && temp.isFile()) removed |= temp.delete();
        if (file != null && file.isFile()) removed |= file.delete();
        ArtistPortraitRepository.invalidate(artist);
        return removed;
    }
}
