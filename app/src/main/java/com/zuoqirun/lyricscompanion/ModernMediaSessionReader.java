package com.zuoqirun.lyricscompanion;

import android.annotation.TargetApi;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Bundle;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Android 5.0+ implementation of the native active-MediaSession path. */
@TargetApi(21)
final class ModernMediaSessionReader implements MusicSessionReader {
    private final Context context;
    private final ComponentName listenerComponent;
    private final Handler handler;
    private final Callback callback;
    private final Map<MediaSession.Token, MediaController> observedControllers = new HashMap<>();
    private final Map<MediaSession.Token, KuwoSessionLyrics> kuwoLyrics = new HashMap<>();
    private MediaSessionManager sessionManager;
    private MediaController selectedController;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged =
            this::handleSessions;
    private final MediaController.Callback sessionCallback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { refresh(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { refresh(); }
        @Override public void onSessionDestroyed() { refresh(); }
        @Override public void onExtrasChanged(Bundle extras) { refresh(); }
    };

    ModernMediaSessionReader(Context context, ComponentName listenerComponent, Handler handler,
                             Callback callback) {
        this.context = context;
        this.listenerComponent = listenerComponent;
        this.handler = handler;
        this.callback = callback;
    }

    @Override public void start() {
        sessionManager = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (sessionManager == null) {
            callback.onReadError("MediaSessionManager 不可用", null);
            return;
        }
        try {
            sessionManager.addOnActiveSessionsChangedListener(
                    sessionsChanged, listenerComponent, handler);
        } catch (Throwable error) {
            callback.onReadError("监听会话变化失败", error);
        }
        refresh();
    }

    @Override public void refresh() {
        try {
            if (sessionManager == null) throw new IllegalStateException("MediaSessionManager 不可用");
            List<MediaController> sessions = sessionManager.getActiveSessions(listenerComponent);
            if (sessions == null) sessions = Collections.emptyList();
            callback.onReadSuccess(sessions.size());
            handleSessions(sessions);
        } catch (Throwable error) {
            callback.onReadError("读取 MediaSession 失败", error);
        }
    }

    @Override public boolean dispatchControl(MediaControlAction action) {
        if (action == null) return false;
        if (selectedController == null) refresh();
        MediaController controller = selectedController;
        if (controller == null) return false;
        try {
            MediaController.TransportControls controls = controller.getTransportControls();
            if (controls == null) return false;
            switch (action) {
                case PREVIOUS:
                    controls.skipToPrevious();
                    break;
                case NEXT:
                    controls.skipToNext();
                    break;
                case TOGGLE_PLAY_PAUSE:
                    PlaybackState state = controller.getPlaybackState();
                    if (state != null && playbackRank(state) >= 10_000) controls.pause();
                    else controls.play();
                    break;
            }
            return true;
        } catch (Throwable error) {
            callback.onReadError("发送播放器控制命令失败", error);
            return false;
        }
    }

    @Override public void stop() {
        try {
            if (sessionManager != null) {
                sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged);
            }
        } catch (Throwable ignored) { }
        for (MediaController observed : observedControllers.values()) {
            try { observed.unregisterCallback(sessionCallback); }
            catch (Throwable ignored) { }
        }
        observedControllers.clear();
        kuwoLyrics.clear();
        selectedController = null;
        sessionManager = null;
    }

    private void handleSessions(List<MediaController> sessions) {
        syncObservedSessions(sessions);
        MediaController best = null;
        MediaController retained = null;
        boolean serviceOnlyTitle = false;
        int bestScore = Integer.MIN_VALUE;
        if (sessions != null) {
            for (MediaController candidate : sessions) {
                if (candidate == null || context.getPackageName().equals(candidate.getPackageName())) {
                    continue;
                }
                MediaMetadata metadata = candidate.getMetadata();
                PlaybackState state = candidate.getPlaybackState();
                String label = applicationLabel(candidate.getPackageName());
                String title = firstNonEmpty(metadata, MediaMetadata.METADATA_KEY_TITLE,
                        MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                boolean serviceTitle = SessionMetadataRules.isServiceTitle(title, label)
                        || SessionMetadataRules.isConnectionPlaceholder(title);
                serviceOnlyTitle |= serviceTitle;
                if (!SessionMetadataRules.usableTitle(title, label)) {
                    if (!serviceTitle && SessionMetadataRules.retainMissingTitle(
                            sameSession(selectedController, candidate), selectedController != null,
                            title.trim().isEmpty(),
                            state == null ? MusicPlaybackData.STATE_NONE : state.getState())) {
                        retained = candidate;
                    }
                    continue;
                }
                if (!isUsableSession(candidate)) continue;
                MusicAppRegistry.App app = MusicAppRegistry.resolve(candidate.getPackageName(),
                        applicationLabel(candidate.getPackageName()));
                int score = MusicAppRegistry.selectionScore(playbackRank(state),
                        hasMetadata(metadata), supportsControls(state), app.known,
                        sameSession(selectedController, candidate));
                if (score > bestScore) {
                    best = candidate;
                    bestScore = score;
                }
            }
        }
        callback.onServiceOnlyTitle(best == null && retained == null && serviceOnlyTitle);
        if (best == null && retained != null) {
            selectedController = retained;
            callback.onIncompleteSession(retained.getPackageName(),
                    playbackData(retained, retained.getMetadata(), retained.getPlaybackState()));
            return;
        }
        selectedController = best;
        if (best == null) {
            callback.onNoSession();
            return;
        }
        callback.onSession(best.getPackageName(), applicationLabel(best.getPackageName()),
                playbackData(best, best.getMetadata(), best.getPlaybackState()));
    }

    private void syncObservedSessions(List<MediaController> sessions) {
        Map<MediaSession.Token, MediaController> next = new HashMap<>();
        if (sessions != null) {
            for (MediaController candidate : sessions) {
                if (candidate == null || context.getPackageName().equals(candidate.getPackageName())) {
                    continue;
                }
                MediaSession.Token token = candidate.getSessionToken();
                next.put(token, candidate);
                if (!observedControllers.containsKey(token)) {
                    candidate.registerCallback(sessionCallback, handler);
                }
            }
        }
        for (Map.Entry<MediaSession.Token, MediaController> entry
                : observedControllers.entrySet()) {
            if (!next.containsKey(entry.getKey())) {
                try { entry.getValue().unregisterCallback(sessionCallback); }
                catch (Throwable ignored) { }
            }
        }
        observedControllers.clear();
        observedControllers.putAll(next);
        kuwoLyrics.keySet().retainAll(next.keySet());
    }

    private MusicPlaybackData playbackData(MediaController controller, MediaMetadata metadata,
                                           PlaybackState state) {
        String title = firstNonEmpty(metadata,
                MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        String artist = firstNonEmpty(metadata,
                MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        String album = firstNonEmpty(metadata, MediaMetadata.METADATA_KEY_ALBUM);
        String mediaId = firstNonEmpty(metadata, MediaMetadata.METADATA_KEY_MEDIA_ID);
        Bitmap art = coverBitmap(metadata);
        String artUri = firstNonEmpty(metadata, MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
                MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
        String mediaUri = firstNonEmpty(metadata, MediaMetadata.METADATA_KEY_MEDIA_URI);
        long duration = metadata == null ? -1L
                : metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
        LrcTimeline sessionTimeline = LrcTimeline.EMPTY;
        if ("cn.kuwo.kwmusiccar".equals(controller.getPackageName())) {
            KuwoSessionLyrics reader = kuwoLyrics.get(controller.getSessionToken());
            if (reader == null) {
                reader = new KuwoSessionLyrics();
                kuwoLyrics.put(controller.getSessionToken(), reader);
            }
            String raw = "";
            try {
                Bundle extras = controller.getExtras();
                if (extras != null) raw = extras.getString("AUDIO_LYRIC", "");
            } catch (RuntimeException ignored) { }
            sessionTimeline = reader.read(mediaId, title, artist, raw);
        }
        return new MusicPlaybackData(mediaId, title, artist, album, art, artUri, mediaUri, duration,
                state != null,
                state == null ? MusicPlaybackData.STATE_NONE : state.getState(),
                state == null ? 0L : Math.max(0L, state.getPosition()),
                state == null ? 0L : state.getLastPositionUpdateTime(),
                state == null ? 0f : state.getPlaybackSpeed(), false, "", sessionTimeline);
    }

    private String applicationLabel(String packageName) {
        try {
            PackageManager manager = context.getPackageManager();
            ApplicationInfo info = manager.getApplicationInfo(packageName, 0);
            CharSequence label = manager.getApplicationLabel(info);
            return label == null ? "" : label.toString().trim();
        } catch (PackageManager.NameNotFoundException | SecurityException ignored) {
            return "";
        }
    }

    private static String firstNonEmpty(MediaMetadata metadata, String... keys) {
        if (metadata == null) return "";
        for (String key : keys) {
            String value = metadata.getString(key);
            if (value != null && !value.trim().isEmpty()) return value.trim();
        }
        return "";
    }

    private static Bitmap firstBitmap(MediaMetadata metadata, String... keys) {
        if (metadata == null) return null;
        for (String key : keys) {
            Bitmap bitmap = metadata.getBitmap(key);
            if (bitmap != null) return bitmap;
        }
        return null;
    }

    /**
     * 取出可以当专辑封面用的图（issue #199）。
     *
     * <p>{@code DISPLAY_ICON} 是会话小图标：不少车机播放器（酷我车机版）切歌后只更新它，
     * 尺寸很小、内容还是纯黑。它被画进圆形封面区就是黑方块，而且 {@code albumArt != null}
     * 会让联网兜底不再触发。所以：{@code ALBUM_ART}/{@code ART} 只要不是纯色块就收下；
     * {@code DISPLAY_ICON} 额外要求边长足够，否则当作没有封面。
     */
    private static Bitmap coverBitmap(MediaMetadata metadata) {
        Bitmap primary = firstBitmap(metadata, MediaMetadata.METADATA_KEY_ALBUM_ART,
                MediaMetadata.METADATA_KEY_ART);
        if (primary != null && !isPlaceholderArt(primary)) return primary;
        Bitmap icon = firstBitmap(metadata, MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (icon != null
                && AlbumArtQualityRules.usableSize(icon.getWidth(), icon.getHeight())
                && !isPlaceholderArt(icon)) {
            return icon;
        }
        return null;
    }

    /** 缩到 6×6 采样，判它是不是纯黑/单色块。取不到像素时按"可用"处理，避免误伤。 */
    private static boolean isPlaceholderArt(Bitmap bitmap) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(bitmap, 6, 6, true);
            int[] pixels = new int[36];
            small.getPixels(pixels, 0, 6, 0, 0, 6, 6);
            if (small != bitmap) small.recycle();
            return !AlbumArtQualityRules.usablePixels(pixels);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean sameSession(MediaController left, MediaController right) {
        return left == right || left != null && right != null
                && left.getSessionToken().equals(right.getSessionToken());
    }

    private static int playbackRank(PlaybackState state) {
        if (state == null) return 0;
        switch (state.getState()) {
            case PlaybackState.STATE_PLAYING:
            case PlaybackState.STATE_FAST_FORWARDING:
            case PlaybackState.STATE_REWINDING:
                return 10_000;
            case PlaybackState.STATE_BUFFERING: return 9_000;
            case PlaybackState.STATE_CONNECTING: return 8_000;
            case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
            case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
                return 7_000;
            case PlaybackState.STATE_PAUSED: return 5_000;
            default: return 0;
        }
    }

    private static boolean isUsableSession(MediaController candidate) {
        PlaybackState state = candidate.getPlaybackState();
        int value = state == null ? PlaybackState.STATE_NONE : state.getState();
        return playbackRank(state) > 0 || hasMetadata(candidate.getMetadata())
                && value != PlaybackState.STATE_STOPPED && value != PlaybackState.STATE_ERROR;
    }

    private static boolean hasMetadata(MediaMetadata metadata) {
        return metadata != null && (!empty(metadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                || !empty(metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)));
    }

    private static boolean supportsControls(PlaybackState state) {
        if (state == null) return false;
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        return (state.getActions() & actions) != 0L;
    }

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }
}
