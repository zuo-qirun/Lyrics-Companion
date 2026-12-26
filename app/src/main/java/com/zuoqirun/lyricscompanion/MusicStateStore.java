package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

final class MusicStateStore {
    private static final String TAG = "LyricsMusicState";
    private static final Object LOCK = new Object();
    private static final ExecutorService LYRIC_EXECUTOR = Executors.newCachedThreadPool();
    private static final ExecutorService ART_EXECUTOR = Executors.newSingleThreadExecutor();
    /** One arbitration line per channel change; the debounce inside the arbiter bounds the rest. */
    private static final long SOURCE_LOG_INTERVAL_MS = 2_000L;

    private static Context appContext;
    private static MultiSourceLyricClient lyricClient;
    private static boolean active;
    private static boolean playing;
    private static String source = "media";
    private static String sourceName = "音乐播放器";
    private static String sourcePackage = "";
    private static String mediaId = "";
    private static String title = "";
    private static String artist = "";
    private static String album = "";
    private static Bitmap albumArt;
    private static String albumArtUri = "";
    private static String mediaUri = "";
    private static String loadingAlbumArtUri = "";
    /** 上次加载失败、正在退避的封面地址，以及下次允许重试的时刻（elapsedRealtime，issue #199）。 */
    private static String failedAlbumArtUri = "";
    private static long albumArtRetryAtElapsedMs;
    private static int albumArtFailureCount;
    /**
     * 最近几张有效封面，按曲目身份缓存（issue #199）。
     *
     * <p>酷我车机版切歌时先给文字、Bitmap 晚一两帧才到，而同一首歌的元数据修订又会把
     * {@code changed} 翻成 true；以前每次都把封面清成 null，观感就是「封面出来一秒又变黑」。
     * 这里按曲目键留住已拿到的图，切歌先复用、新图到达再替换。
     */
    private static final java.util.LinkedHashMap<String, Bitmap> ALBUM_ART_CACHE =
            new java.util.LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(
                        java.util.Map.Entry<String, Bitmap> eldest) {
                    return size() > ALBUM_ART_CACHE_SIZE;
                }
            };
    private static long durationMs = -1L;
    private static long basePositionMs;
    private static long lastReportedPositionMs = -1L;
    /** 上报的位置值上次真的变了的时刻（elapsedRealtime）：用来发现播放器卡在同一个值上。 */
    private static long reportedPositionChangedElapsedMs = -1L;
    /** 上一轮的上报已被判为切歌残留：它真的变化之前不再采信（review #80 / Codex P2）。 */
    private static boolean reportedPositionUntrusted;
    private static long positionUpdatedAtElapsedMs;
    private static float playbackSpeed;
    private static long lastExplicitPlayingElapsedMs = -1L;
    private static long lastPositionEvidenceElapsedMs = -1L;
    private static long diagnosticProgressAt = -1L;
    /** 死会话降级只记一条日志，避免每帧写诊断（issue #204）。 */
    private static boolean sessionExpiryLogged;
    private static String playingReason = "no_playing_evidence";
    private static long trackGeneration;
    private static String trackKey = "";
    private static LrcTimeline timeline = LrcTimeline.EMPTY;
    private static boolean lyricLoadFinished;
    private static String lyricSourceName = "";
    private static String liveSessionLyric = "";
    private static boolean netEaseAutoScrollUnsupported;
    private static Future<?> lyricLoadTask;
    private static AtomicReference<Thread> lyricLoadThread = new AtomicReference<>();
    private static boolean usingSessionTimeline;
    private static boolean sessionTimelineAllowed = true;
    private static boolean notificationProgressUnknown;
    private static final SessionChannelArbiter CHANNEL_ARBITER = new SessionChannelArbiter();
    /** Watches a matched timeline for "matched but will not scroll" (issue #44). */
    private static final StuckLineDetector STUCK_LINE_DETECTOR = new StuckLineDetector();
    private static long lastSourceLogElapsedMs;

    private MusicStateStore() {}

    static String activeLyricOffsetKey() {
        synchronized (LOCK) {
            if (title == null || title.trim().isEmpty()) return "";
            return MatchedLyricCache.key("track", title, artist, durationMs, "", sourcePackage);
        }
    }

    /** 当前播放器包名；没有时返回空串（诊断页用，spec §2.1）。 */
    static String activeSourcePackage() {
        synchronized (LOCK) {
            return sourcePackage == null ? "" : sourcePackage;
        }
    }

    static void initialize(Context context) {
        synchronized (LOCK) {
            if (lyricClient == null) {
                appContext = context.getApplicationContext();
                lyricClient = new MultiSourceLyricClient(appContext);
            }
        }
    }

    static void update(Context context, String newSource, String newSourceName,
                       MusicPlaybackData data) {
        update(context, newSource, newSourceName, "", data);
    }

    static void update(Context context, String newSource, String newSourceName,
                       String newSourcePackage, MusicPlaybackData data) {
        initialize(context);
        if (data == null) {
            clear();
            return;
        }
        String normalizedSource = TextUtils.isEmpty(newSource) ? "media" : newSource;
        if ("bluetooth".equals(normalizedSource) && !AppPreferences.avrcpEnabled(context)) {
            BluetoothAvrcpReceiver.reset();
            return;
        }
        String rawTitle = data.title;
        String rawArtist = data.artist;
        String rawAlbum = data.album;
        String compositeTitle = readsTitleFromArtist(context, normalizedSource, rawArtist)
                ? titleFromCompositeArtist(rawArtist) : "";
        boolean hasCompositeIdentity = !TextUtils.isEmpty(compositeTitle)
                && !("media".equals(normalizedSource) && titleIncludesArtist(rawTitle, rawArtist))
                && !sameIdentityText(rawTitle, compositeTitle);
        String newTitle = hasCompositeIdentity ? compositeTitle : rawTitle;
        String newArtist = hasCompositeIdentity
                ? stableArtistFromComposite(newTitle, rawArtist) : rawArtist;
        if (!TextUtils.isEmpty(newTitle) && !SessionMetadataRules.usableTitle(newTitle, newSourceName)) {
            rejectUnavailableMetadata(normalizedSource, newSourcePackage);
            return;
        }
        // 复合身份把 rawTitle 拆出来的「歌名」只有在真的会把歌词写进标题槽的通道里才当实时歌词；
        // 通用 media 桶的播放器给出的是规范元数据，把歌名当歌词会让面板只剩歌名、时间轴永远为空
        // （issue #201）。
        String incomingLiveSessionLyric = data.sessionLyricPresent
                ? data.sessionLyric
                : hasCompositeIdentity && sourceKeepsLyricInTitle(normalizedSource) ? rawTitle : "";
        String newAlbum = rawAlbum;
        String newMediaId = data.mediaId;
        Bitmap newAlbumArt = AlbumArtLoader.limitShared(data.albumArt, AppPreferences.lowResourceMode(context));
        String newAlbumArtUri = data.albumArtUri;
        String newMediaUri = data.mediaUri;
        long newDuration = data.durationMs;
        int stateValue = data.state;
        boolean statePresent = data.statePresent;
        long newPosition = !statePresent || data.positionMs < 0L ? 0L : data.positionMs;
        long reportedPositionTime = !statePresent ? 0L : data.positionUpdatedAtElapsedMs;
        float newSpeed = data.speed;
        String normalizedSourceName = TextUtils.isEmpty(newSourceName)
                ? "音乐播放器" : newSourceName;
        String normalizedSourcePackage = newSourcePackage == null ? "" : newSourcePackage.trim();
        String selectedCatalog = AppPreferences.lyricCatalog(context, normalizedSource,
                normalizedSourcePackage);
        boolean forcedPlayerCatalog = AppPreferences.hasForcedPlayerPackageCatalog(context,
                normalizedSourcePackage);
        boolean playerCatalogFallback = AppPreferences.playerCatalogFallback(context);
        long generationToLoad = -1L;
        long generationForAlbumArt = -1L;
        // 实际用于匹配的 title/artist：要等保护规则改写完 newTitle/newArtist 之后才确定，命中用户
        // 确认过的修正时再与显示值不同（spec §2、issue #211）。
        MatchIdentity matchIdentity;
        boolean trackChangedForLog = false;
        boolean playbackChangedForLog = false;
        String playbackStateForLog = "";
        synchronized (LOCK) {
            boolean sameSource = TextUtils.equals(source, normalizedSource);
            // 同一个 source id 不等于同一个发布者：VLC / Poweramp / AIMP… 都注册成 media
            // （review 第四轮 P2）。
            boolean samePublisher = TextUtils.equals(sourcePackage, normalizedSourcePackage);
            // 曲目身份用的 ID 必须是解析出来的稳定目录 ID：不透明的 mediaId 会抖动，拿它当"换了歌"的
            // 证据会把同一首歌判成换歌（位置锚点，review 第五轮 P2），也会让"只变歌手"的抑制失效、
            // 歌词行被当成新歌手重新匹配（review 第六轮 P2）。
            String storedCatalogId = TrackIdentityRules.catalogTrackId(source, mediaId);
            String incomingCatalogId = TrackIdentityRules.catalogTrackId(normalizedSource, newMediaId);
            long now = SystemClock.elapsedRealtime();
            // A Bluetooth AVRCP broadcast and a MediaSession publisher (CarPlay and friends) can
            // both describe the same playback. Letting each write through swaps the track key on
            // every broadcast, which drops the lyric timeline and redraws the panel — the reported
            // flicker. Only one channel owns the state; the other is ignored until it wins.
            SessionChannelArbiter.Signal incomingSignal = SessionChannelArbiter.Signal.of(
                    normalizedSource, normalizedSourcePackage, data);
            SessionChannelArbiter.Decision decision = CHANNEL_ARBITER.decide(incomingSignal, now);
            if (decision.startsFlap) {
                DiagnosticLog.record(context, "Playback", "active source flapping from="
                        + decision.flapFrom + " to=" + decision.flapTo
                        + " kept=" + decision.signal.describe()
                        + " holdMs=" + SessionChannelArbiter.HOLD_MS);
            } else if (decision.accepted && !"same_publisher".equals(decision.reason)
                    && now - lastSourceLogElapsedMs >= SOURCE_LOG_INTERVAL_MS) {
                lastSourceLogElapsedMs = now;
                DiagnosticLog.record(context, "Playback", "active source " + decision.reason
                        + " source=" + normalizedSource + " package="
                        + normalizedSourcePackage);
            }
            if (!decision.accepted) return;
            unavailableMetadata = false;
            boolean netEaseUnsupported = isNetEaseAutoScrollUnsupported(
                    normalizedSource, rawTitle);
            if (netEaseUnsupported && sameSource && !TextUtils.isEmpty(title)) {
                // NetEase replaces TITLE with this status when it has no scrollable lyric.
                // Preserve the track identity, but never use the status as a live lyric line.
                newTitle = title;
                newArtist = artist;
                newMediaId = mediaId;
                newDuration = durationMs;
                incomingLiveSessionLyric = "";
            } else if (!hasCompositeIdentity && anchoredCompositeIdentity(
                    title, newTitle, newArtist, sameSource,
                    stateValue == MusicPlaybackData.STATE_PLAYING, mediaId, newMediaId)) {
                // LX-X Music 这类播放器把当前歌词行写进 TITLE、同时把 ARTIST 变成「歌名 - 歌手」：两个
                // 字段一起变，通用规则会当成换歌，歌词就在「匹配到」和「暂无匹配歌词」之间来回跳
                // （issue #68）。这里把它当作「歌词行 + 复合歌手」的实时歌词更新：标题锚定在已匹配的
                // 歌名上，歌手取去掉前缀的干净版本，原始 TITLE 作为实时歌词显示。
                Log.i(TAG, "Anchored composite identity from artist prefix: " + newTitle);
                DiagnosticLog.record(context, "Playback",
                        "anchored identity from prefix artist=" + newArtist);
                if (!sameIdentityText(newTitle, title)) incomingLiveSessionLyric = newTitle;
                newTitle = title;
                newArtist = stableArtistFromComposite(title, newArtist);
                if (!TextUtils.isEmpty(mediaId)) newMediaId = mediaId;
                if (durationMs > 0L) newDuration = durationMs;
            } else if (!hasCompositeIdentity && shouldKeepLiveLyricTrackIdentity(
                    normalizedSource, sameSource, title, newTitle,
                    artist, newArtist, durationMs, newDuration,
                    mediaId, newMediaId)) {
                // Some players replace TITLE with the current lyric. Keep a one-field lyric
                // mutation, but never suppress a complete title+artist replacement or a
                // stable player track-ID change.
                Log.i(TAG, "Ignoring live-lyric metadata: " + newTitle + " / " + newArtist);
                if (!sameIdentityText(newTitle, title)) incomingLiveSessionLyric = newTitle;
                newTitle = title;
                if (!TextUtils.isEmpty(artist)) newArtist = artist;
                if (!TextUtils.isEmpty(mediaId)) newMediaId = mediaId;
                if (durationMs > 0L) newDuration = durationMs;
            } else if (!hasCompositeIdentity && TrackIdentityRules.shouldIgnoreArtistOnlyChange(
                    sameSource, samePublisher, title, newTitle, artist, newArtist,
                    durationMs, newDuration, storedCatalogId, incomingCatalogId)) {
                // 反对称的那种（issue #77）：TITLE / 时长 / 目录 ID 都没变，只有 ARTIST 在变 ——
                // 播放器把当前歌词行（或某种状态）写进了歌手栏。按换歌处理会让每一句歌词都重新
                // 匹配一次，于是歌词在「已匹配」与「暂无匹配歌词」之间来回跳。这里保留原歌手，
                // 曲目身份和已匹配的歌词都不动。换了应用（同一个 source id、不同包名）时不算 ——
                // 那要用新应用报的歌手去匹配。
                Log.i(TAG, "Ignoring artist-only metadata change: " + newArtist);
                DiagnosticLog.record(context, "Playback",
                        "ignored artist-only change artist=" + newArtist);
                newArtist = artist;
                if (!TextUtils.isEmpty(mediaId)) newMediaId = mediaId;
                if (durationMs > 0L) newDuration = durationMs;
            }
            if (sameSource && TextUtils.isEmpty(newTitle) && !TextUtils.isEmpty(title)) {
                // Several automotive players publish a playback-state-only update after the
                // complete metadata. Treat it as a partial update instead of erasing the track.
                newTitle = title;
                newArtist = artist;
                newMediaId = mediaId;
                newDuration = durationMs;
                newAlbumArtUri = albumArtUri;
                newMediaUri = mediaUri;
                if (newAlbumArt == null) newAlbumArt = albumArt;
            } else if (sameSource && sameIdentityText(newTitle, title)) {
                if (TextUtils.isEmpty(newArtist)) newArtist = artist;
                if (TextUtils.isEmpty(newMediaId)) newMediaId = mediaId;
                if (newDuration <= 0L) newDuration = durationMs;
                if (TextUtils.isEmpty(newAlbumArtUri)) newAlbumArtUri = albumArtUri;
                if (TextUtils.isEmpty(newMediaUri)) newMediaUri = mediaUri;
            }
            // 保护规则会改写 newTitle/newArtist（把歌词行/复合歌手回钉成真正的歌名）。匹配身份必须
            // 跟着回钉，否则 lyricTrackKey 仍用被替换前的值：蓝牙把歌词写进 TITLE 时，每一句都会让曲目
            // 键抖动、被判成换歌，歌词刚刷一行就被清空（issue #211，aa483e8 引入的回归）。
            matchIdentity = MatchIdentity.displayed(newTitle, newArtist);
            // 用户确认过的修正只影响歌词匹配；界面/快照仍显示播放器原始元数据（spec §2）。
            MatchCorrectionStore.Correction correction = MatchCorrectionStore.find(context,
                    normalizedSourcePackage, newTitle, newArtist);
            if (correction != null) {
                matchIdentity = matchIdentity.corrected(correction.title, correction.artist);
            }
            boolean newActive = isDisplayableSession(newTitle, stateValue);
            String newTrackKey = lyricTrackKey(normalizedSource, matchIdentity.title,
                    matchIdentity.artist, newDuration, newMediaId, selectedCatalog,
                    playerCatalogFallback);
            boolean identityChanged = !TextUtils.equals(trackKey, newTrackKey);
            boolean changed = identityChanged || !samePublisher;
            // 封面要不要跟着换，看的是曲目本身有没有换，而不是 trackKey 抖没抖（issue #199）。
            String previousTitle = title;
            String previousArtist = artist;
            String previousCatalogId = TrackIdentityRules.catalogTrackId(source, mediaId);
            long estimatedPosition = currentPositionLocked();
            boolean rawPositionChanged = hasMeaningfulPositionChange(lastReportedPositionMs,
                    newPosition);
            if (rawPositionChanged || reportedPositionChangedElapsedMs < 0L) {
                reportedPositionChangedElapsedMs = now;
            }
            // 被判为残留的那份上报要等它"降下来"才恢复采信：车机切歌后可能还在继续推进上一首的位置，
            // 值一直在变、但都是旧曲目的，"值变了"本身不足以证明它已经是新曲目的位置（review 第六轮 P2）。
            if (!sameSource || !samePublisher) reportedPositionUntrusted = false;
            if (reportedPositionUntrusted && (changed
                    ? PlaybackPositionRules.residualReleasedOnTrackChange(lastReportedPositionMs, newPosition)
                    : PlaybackPositionRules.residualReleased(lastReportedPositionMs, newPosition))) {
                reportedPositionUntrusted = false;
            }
            // 值变了、而且这份上报可信，才算"真的动了"：不可信的上报哪怕在变也不能夺走锚点。
            boolean trustedPositionChanged = rawPositionChanged && !reportedPositionUntrusted;
            // 判据是「位置值多久没变」，不是「我们的估计领先它多少」：采信上报值的那几轮会把锚点的值
            // 和时刻一起刷成这次上报，领先量每轮都从零开始长 —— 车机一两秒报一次（或更快）时永远长不到
            // 阈值，歌词照样冻住（review #80 / Codex P2）。
            boolean staleReportedPosition = PlaybackPositionRules.isStaleReport(
                    trustedPositionChanged, reportedPositionUntrusted,
                    now - reportedPositionChangedElapsedMs);
            boolean reportedPositionChanged = !changed && rawPositionChanged;
            boolean sampledProgress = reportedPositionChanged
                    && newPosition > lastReportedPositionMs;
            if (!sameSource || !samePublisher || statePresent && (stateValue == MusicPlaybackData.STATE_PAUSED
                    || stateValue == MusicPlaybackData.STATE_STOPPED
                    || stateValue == MusicPlaybackData.STATE_ERROR)) lastExplicitPlayingElapsedMs = -1L;
            playingReason = PlaybackClockRules.reason(newTitle, statePresent, stateValue,
                    sampledProgress, sameSource && samePublisher, lastExplicitPlayingElapsedMs < 0L ? -1L
                            : now - lastExplicitPlayingElapsedMs);
            boolean newPlaying = PlaybackClockRules.advances(playingReason);
            if ("explicit_playing".equals(playingReason)) lastExplicitPlayingElapsedMs = now;
            if (changed) diagnosticProgressAt = -1L;
            if (statePresent && data.positionMs >= 0L && (rawPositionChanged
                    || reportedPositionTime > positionUpdatedAtElapsedMs)) {
                lastPositionEvidenceElapsedMs = now;
                diagnosticProgressAt = now;
            }
            float effectiveSpeed = newPlaying ? (newSpeed > 0f ? newSpeed
                    : "recent_explicit_playing".equals(playingReason) && playbackSpeed > 0f
                    ? playbackSpeed : 1f) : 0f;
            long positionToStore = newPosition;
            long positionTimeToStore = reportedPositionTime > 0L
                    ? reportedPositionTime : now;
            boolean transientZeroPosition = !changed && estimatedPosition > 2_500L
                    && lastReportedPositionMs > 2_500L && newPosition <= 1_000L
                    // Navigation prompts on several head units briefly replace the session
                    // with a state-only update at position zero. Keep the same track's clock
                    // instead of restarting secondary-display lyrics from the first line.
                    && (stateValue != MusicPlaybackData.STATE_STOPPED
                    && stateValue != MusicPlaybackData.STATE_ERROR);
            // 切歌这一轮播放器常把上一首的位置带过来（issue #76）：位置在切歌前后一模一样、或直接
            // 越界时，判为残留值，让新曲目从 0 开始，而不是把歌词算到末尾。这里只认「曲目自己的元数据
            // 真的换了」（歌名 / 歌手 / 稳定目录 ID）——曲目身份（lyricTrackKey）里还带着来源通道与词库
            // 设置，蓝牙 AVRCP 与 MediaSession 交接同一首歌、或播放中改词库时它同样会变，而这两种情况下
            // 位置是连续有效的，拿来判残留会把歌词打回开头（review #80 / Codex P2）。
            boolean staleOnTrackChange = PlaybackPositionRules.staleOnTrackChange(
                    TrackIdentityRules.isDifferentTrackMetadata(title, newTitle, artist, newArtist,
                            storedCatalogId, incomingCatalogId),
                    sameSource && samePublisher && !TextUtils.isEmpty(trackKey), lastReportedPositionMs, newPosition,
                    newDuration > 0L ? newDuration : -1L,
                    statePresent && stateValue == MusicPlaybackData.STATE_PLAYING,
                    durationMs, reportedPositionUntrusted);
            if (changed) {
                DiagnosticLog.record(context, "Playback", "positionOnTrackChange reported="
                        + newPosition + " durationMs=" + newDuration + " previous="
                        + lastReportedPositionMs + " state=" + stateValue + " stale=" + staleOnTrackChange);
            }
            if (staleOnTrackChange) {
                positionToStore = 0L;
                positionTimeToStore = now;
                // 在被证明是"降下来"的新曲目位置之前，这份上报都不再采信（review 第六轮 P2）。
                reportedPositionUntrusted = true;
                DiagnosticLog.record(context, "Playback", "stale position on track change reported="
                        + newPosition + " durationMs=" + newDuration);
            } else {
                // 确实换到新曲目、而且这次上报的位置可信：锚点本来就会重建，残留闩锁也解开。
                if (changed) reportedPositionUntrusted = false;
                if (PlaybackPositionRules.keepMonotonicEstimate(changed, newPlaying,
                        trustedPositionChanged, reportedPositionTime > 0L, transientZeroPosition,
                        staleReportedPosition)) {
                    // Metadata-only automotive sessions commonly keep returning the same raw position,
                    // sometimes with a fresh timestamp. Preserve our monotonic estimate instead of
                    // resetting it every poll, when a transient navigation session reports position
                    // zero, or when the player keeps repeating a stuck value (issue #76).
                    positionToStore = Math.max(0L, estimatedPosition);
                    positionTimeToStore = now;
                }
            }
            boolean playbackModeChanged = playing != newPlaying;
            trackChangedForLog = changed;
            playbackChangedForLog = playbackModeChanged;
            playbackStateForLog = "state=" + stateValue + " statePresent=" + statePresent
                    + " active=" + newActive + " playing=" + newPlaying
                    + " speed=" + effectiveSpeed + " positionMs=" + positionToStore
                    + " durationMs=" + newDuration;
            active = newActive;
            notificationProgressUnknown = !data.statePresent && data.positionMs < 0L;
            playing = newPlaying;
            source = normalizedSource;
            sourceName = normalizedSourceName;
            sourcePackage = normalizedSourcePackage;
            mediaId = safe(newMediaId);
            title = safe(newTitle);
            artist = safe(newArtist);
            album = safe(newAlbum);
            if (newAlbumArt != null) {
                albumArt = newAlbumArt;
                rememberAlbumArtLocked(newTrackKey, newAlbumArt);
            }
            albumArtUri = safe(newAlbumArtUri);
            mediaUri = safe(newMediaUri);
            durationMs = newDuration > 0L ? newDuration : -1L;
            basePositionMs = positionToStore;
            lastReportedPositionMs = newPosition;
            positionUpdatedAtElapsedMs = positionTimeToStore;
            playbackSpeed = effectiveSpeed;
            boolean wasNetEaseUnsupported = netEaseAutoScrollUnsupported;
            if (changed) {
                trackKey = newTrackKey;
                usingSessionTimeline = false;
                sessionTimelineAllowed = true;
                timeline = LrcTimeline.EMPTY;
                trackTimelineLocked(timeline);
                lyricLoadFinished = false;
                lyricSourceName = "";
                liveSessionLyric = "";
                if (newAlbumArt == null) {
                    // 同一首歌只是元数据在细化（或进程刚重启、曲目身份还没稳定）时保留已拿到的封面：
                    // 以前这里无条件清空，车机上就是「封面出来一秒又变黑」（issue #199）。
                    boolean differentTrack = TrackIdentityRules.isDifferentTrackMetadata(
                            previousTitle, newTitle, previousArtist, newArtist,
                            previousCatalogId, incomingCatalogId);
                    Bitmap remembered = cachedAlbumArtLocked(newTrackKey);
                    if (remembered != null) {
                        albumArt = remembered;
                    } else if (differentTrack) {
                        albumArt = null;
                    }
                    if (albumArt != null) {
                        DiagnosticLog.record(context, "AlbumArt", "kept cover on change:"
                                + " differentTrack=" + differentTrack
                                + " fromCache=" + (remembered != null)
                                + " cached=" + ALBUM_ART_CACHE.size()
                                + " title=" + newTitle + " mediaId=" + newMediaId);
                    }
                }
                loadingAlbumArtUri = "";
                resetAlbumArtRetryLocked();
                generationToLoad = ++trackGeneration;
                cancelLyricLoadLocked();
            }
            if (netEaseUnsupported) {
                netEaseAutoScrollUnsupported = true;
                timeline = LrcTimeline.EMPTY;
                trackTimelineLocked(timeline);
                lyricLoadFinished = true;
                lyricSourceName = "";
                liveSessionLyric = "";
                cancelLyricLoadLocked();
                generationToLoad = -1L;
            } else {
                netEaseAutoScrollUnsupported = false;
                if (wasNetEaseUnsupported && !changed) {
                    timeline = LrcTimeline.EMPTY;
                    trackTimelineLocked(timeline);
                    lyricLoadFinished = false;
                    lyricSourceName = "";
                    liveSessionLyric = "";
                    generationToLoad = ++trackGeneration;
                    cancelLyricLoadLocked();
                }
            }
            if (!netEaseUnsupported && data.sessionLyricPresent) {
                liveSessionLyric = incomingLiveSessionLyric.trim();
            } else if (!netEaseUnsupported && usesLiveTitleMetadata(normalizedSource)
                    && !TextUtils.isEmpty(incomingLiveSessionLyric)) {
                liveSessionLyric = incomingLiveSessionLyric.trim();
            }
            if (sessionTimelineAllowed && "kuwo".equals(normalizedSource)
                    && (selectedCatalog.isEmpty() || "auto".equals(selectedCatalog)
                    || "kuwo".equals(selectedCatalog)) && !data.sessionTimeline.isEmpty()) {
                if (timeline != data.sessionTimeline) {
                    timeline = data.sessionTimeline;
                    trackTimelineLocked(timeline);
                    lyricSourceName = "酷我播放器歌词";
                    lyricLoadFinished = true;
                    usingSessionTimeline = true;
                    DiagnosticLog.record(context, "Kuwo", "session lines=" + timeline.lineCount());
                }
                // Still let the worker check user-provided local LRC first.
                if (!AppPreferences.localLyricEnabled(context)) {
                    cancelLyricLoadLocked();
                    generationToLoad = -1L;
                }
            }
            if (changed || playbackModeChanged) {
                Log.i(TAG, "Position sync state=" + stateValue + " advancing=" + newPlaying
                        + " speed=" + effectiveSpeed + " position=" + positionToStore
                        + " reportedTime=" + reportedPositionTime);
            }
            if (changed) {
                Log.i(TAG, "Track identity source=" + normalizedSource + " title=" + newTitle
                        + " artist=" + newArtist + " duration=" + newDuration
                        + " mediaId=" + newMediaId);
                if (hasCompositeIdentity) {
                    DiagnosticLog.record(context, "Playback",
                            "identity from composite artist title=" + newTitle
                                    + " artist=" + newArtist + " rawArtist=" + safe(rawArtist));
                }
            }
            if (albumArt == null && !TextUtils.isEmpty(albumArtUri)
                    && !TextUtils.equals(albumArtUri, loadingAlbumArtUri)
                    && albumArtRetryAllowedLocked(albumArtUri, SystemClock.elapsedRealtime())) {
                loadingAlbumArtUri = albumArtUri;
                generationForAlbumArt = trackGeneration;
            }
        }
        if (trackChangedForLog) {
            DiagnosticLog.record(context, "Playback", "track changed source="
                    + normalizedSource + " app=" + normalizedSourceName + " title=" + newTitle
                    + " artist=" + newArtist + " mediaId=" + newMediaId + " "
                    + playbackStateForLog + " albumArt=" + (newAlbumArt != null)
                    + " albumArtUri=" + !TextUtils.isEmpty(newAlbumArtUri));
        } else if (playbackChangedForLog) {
            DiagnosticLog.record(context, "Playback", "mode changed " + playbackStateForLog);
        }
        if (generationToLoad >= 0L && !TextUtils.isEmpty(newTitle)) {
            scheduleLyricLoad(generationToLoad, normalizedSource, normalizedSourcePackage,
                    newMediaId, newMediaUri,
                    matchIdentity.title, matchIdentity.artist, newAlbum, newDuration, selectedCatalog,
                    playerCatalogFallback, forcedPlayerCatalog);
            if (newAlbumArt == null && TextUtils.isEmpty(newAlbumArtUri) && albumArt == null) {
                scheduleCatalogAlbumArtLoad(generationToLoad, newTitle, newArtist, newDuration);
            }
        }
        if (generationForAlbumArt >= 0L) {
            scheduleAlbumArtLoad(generationForAlbumArt, newAlbumArtUri);
        }
        AudioSpectrumSource.setPlaybackActive(context.getApplicationContext(), playing);
    }

    static boolean retainIncompleteSession(String packageName) {
        synchronized (LOCK) {
            if (!active || TextUtils.isEmpty(title) || !TextUtils.equals(sourcePackage, packageName)) {
                return false;
            }
            if (!"retained_metadata_only".equals(playingReason) && appContext != null) {
                DiagnosticLog.record(appContext, "Playback", "retained last title; session still present package="
                        + packageName + " progress unknown");
            }
            basePositionMs = currentPositionLocked();
            positionUpdatedAtElapsedMs = SystemClock.elapsedRealtime();
            playing = false;
            playbackSpeed = 0f;
            notificationProgressUnknown = true;
            lastExplicitPlayingElapsedMs = -1L;
            lastPositionEvidenceElapsedMs = -1L;
            diagnosticProgressAt = -1L;
            sessionExpiryLogged = false;
            playingReason = "retained_metadata_only";
        }
        if (appContext != null) AudioSpectrumSource.setPlaybackActive(appContext, false);
        return true;
    }

    private static volatile boolean unavailableMetadata;

    static void clearSource(String sourceId, String packageName) {
        synchronized (LOCK) {
            if (SessionMetadataRules.matchesPublisher(sourceId, packageName, source, sourcePackage)) clear();
        }
    }

    static void rejectUnavailableMetadata(String sourceId, String packageName) {
        synchronized (LOCK) {
            clearSource(sourceId, packageName);
            if (!active) unavailableMetadata = true;
        }
    }

    static void clear() {
        boolean hadState;
        synchronized (LOCK) {
            hadState = active || !TextUtils.isEmpty(title);
            active = false;
            unavailableMetadata = false;
            playing = false;
            lastExplicitPlayingElapsedMs = -1L;
            lastPositionEvidenceElapsedMs = -1L;
            diagnosticProgressAt = -1L;
            sessionExpiryLogged = false;
            playingReason = "no_playing_evidence";
            notificationProgressUnknown = false;
            source = "media";
            sourceName = "音乐播放器";
            sourcePackage = "";
            mediaId = "";
            title = "";
            artist = "";
            albumArt = null;
            albumArtUri = "";
            mediaUri = "";
            loadingAlbumArtUri = "";
            resetAlbumArtRetryLocked();
            durationMs = -1L;
            basePositionMs = 0L;
            lastReportedPositionMs = -1L;
            reportedPositionChangedElapsedMs = -1L;
            reportedPositionUntrusted = false;
            positionUpdatedAtElapsedMs = SystemClock.elapsedRealtime();
            playbackSpeed = 0f;
            trackKey = "";
            timeline = LrcTimeline.EMPTY;
            trackTimelineLocked(timeline);
            lyricLoadFinished = false;
            lyricSourceName = "";
            liveSessionLyric = "";
            netEaseAutoScrollUnsupported = false;
            trackGeneration++;
            usingSessionTimeline = false;
            sessionTimelineAllowed = true;
            CHANNEL_ARBITER.reset();
            cancelLyricLoadLocked();
        }
        if (appContext != null) AudioSpectrumSource.setPlaybackActive(appContext, false);
        if (hadState && appContext != null) {
            DiagnosticLog.record(appContext, "Playback", "state cleared: no usable session");
        }
    }

    static MusicSnapshot snapshot(int lyricOffsetMs) {
        synchronized (LOCK) {
            long position = currentPositionLocked();
            return snapshotLocked(position, Math.max(0L, position + lyricOffsetMs));
        }
    }

    static String activeSourceId() {
        synchronized (LOCK) {
            return source;
        }
    }

    /**
     * Whether a write would win channel arbitration, without writing anything. The notification
     * listener asks before it remembers a player package or logs an active-player change, so a
     * write that {@link #update} is about to reject leaves no side effects behind. Informational
     * only: {@code update} always decides again and is the authority.
     */
    static boolean isChannelAccepted(String newSource, String newSourcePackage,
                                     MusicPlaybackData data) {
        if (data == null) return true;
        synchronized (LOCK) {
            long now = SystemClock.elapsedRealtime();
            return CHANNEL_ARBITER.wouldAccept(SessionChannelArbiter.Signal.of(
                    TextUtils.isEmpty(newSource) ? "media" : newSource,
                    newSourcePackage == null ? "" : newSourcePackage.trim(), data), now);
        }
    }

    static MusicSnapshot snapshotForLyricBrowse(int lyricOffsetMs, long lyricPositionMs) {
        synchronized (LOCK) {
            long position = Math.max(0L, lyricPositionMs - lyricOffsetMs);
            return snapshotLocked(position, Math.max(0L, lyricPositionMs), false);
        }
    }

    static long progressEvidenceAge() {
        synchronized (LOCK) {
            return diagnosticProgressAt < 0L ? -1L
                    : Math.max(0L, SystemClock.elapsedRealtime() - diagnosticProgressAt);
        }
    }

    static long shiftLyricPosition(long lyricPositionMs, int direction) {
        synchronized (LOCK) {
            return timeline.shiftedPosition(lyricPositionMs, direction);
        }
    }

    private static MusicSnapshot snapshotLocked(long position, long lyricPosition) {
        return snapshotLocked(position, lyricPosition, true);
    }

    /**
     * @param observePlayback false for the lyric browser, which scrubs an arbitrary position: those
     *                        synthetic positions must not feed the stuck-line detection.
     */
    private static MusicSnapshot snapshotLocked(long position, long lyricPosition,
                                                boolean observePlayback) {
        long nowElapsedMs = SystemClock.elapsedRealtime();
        if (sessionExpiredLocked(nowElapsedMs)) {
            if (!sessionExpiryLogged) {
                sessionExpiryLogged = true;
                DiagnosticLog.record(appContext, "Playback", "session expired: no position evidence for "
                        + (nowElapsedMs - lastPositionEvidenceElapsedMs) + "ms source=" + source
                        + " title=" + title);
            }
            // 死会话整份降级成「没有会话」，面板回到「歌词伴侣 · 等待音乐」，不再挂着上一首的歌词
            // （issue #204）。标题与封面也不留：留下只会让人以为还在播那一首。
            return new MusicSnapshot(false, false, sourceName, "", "", null, durationMs,
                    0L, lyricLoadFinished, false, "", LrcTimeline.At.EMPTY,
                    java.util.Collections.emptyList());
        }
        sessionExpiryLogged = false;
        LrcTimeline.At catalogAt = timeline.at(lyricPosition);
        boolean liveLyricAvailable = isLiveSessionLyricFallbackAvailable(source,
                lyricLoadFinished, timeline, liveSessionLyric);
        // Every hand-over below needs a live lyric that really renders (issue #52): without one the
        // panel would leave a usable matched timeline for an empty current line and show 「即将开始」
        // for the rest of the track.
        boolean liveLyricUsable = isLiveLyricUsable(liveSessionLyric);
        if (!liveLyricAvailable && liveLyricUsable && observePlayback) {
            // The matched timeline is the one on screen: only now can "it never scrolls" (issue #44)
            // apply. A true result hands the display to the live lyric below, exactly like the
            // existing "nothing matched" fallback does. The playback clock is the unshifted
            // position, so a lyric offset cannot look like a seek.
            liveLyricAvailable = observeStuckLineLocked(catalogAt.lineStartMs, position,
                    SystemClock.elapsedRealtime());
        }
        boolean catalogLyricAvailable = !timeline.isEmpty();
        LrcTimeline.At at = atLocked(catalogAt, liveSessionLyric, liveLyricAvailable);
        String displayedLyricSource = liveLyricAvailable
                ? liveSessionLyricSourceName(source) : lyricSourceName;
        return new MusicSnapshot(active, playing, sourceName, title, artist, albumArt, durationMs,
                position, lyricLoadFinished, catalogLyricAvailable || liveLyricAvailable,
                displayedLyricSource, at, liveLyricAvailable ? java.util.Collections.emptyList()
                        : timeline.renderLines());
    }

    /**
     * Whether the current session should be treated as dead: it still claims to play, but no position
     * evidence has arrived for longer than the configured timeout (issue #204).
     */
    private static boolean sessionExpiredLocked(long nowElapsedMs) {
        if (appContext == null) return false;
        return SessionFreshnessRules.expired(active, playing, nowElapsedMs,
                lastPositionEvidenceElapsedMs, AppPreferences.staleSessionTimeoutMs(appContext));
    }

    /**
     * The line the panel renders: the player's live lyric when it takes over, the matched timeline
     * line otherwise.
     *
     * <p>{@code liveLyricAvailable} is the verdict of
     * {@link #isLiveSessionLyricFallbackAvailable(String, boolean, LrcTimeline, String, boolean)},
     * which never hands over on a blank live lyric (issue #52), so a live {@code At} always has text
     * to show. Deciding here keeps that invariant in one place, and — taking both inputs as
     * arguments — testable without the playback globals.</p>
     */
    static LrcTimeline.At atLocked(LrcTimeline.At catalogAt, String liveLyric,
                                   boolean liveLyricAvailable) {
        return liveLyricAvailable ? LrcTimeline.liveLine(liveLyric) : catalogAt;
    }

    /**
     * Feeds one frame to the stuck-line detection and answers whether the matched timeline has to
     * be given up (issue #44).
     *
     * <p>Returns {@code false} — leaving the behaviour of every snapshot untouched — while the
     * preference is off, and while no timeline is matched (that case already falls back). A
     * verdict is written to the diagnostic log once per timeline.</p>
     *
     * @param lineId     start timestamp of the line the timeline shows, its identity
     * @param positionMs the real playback position, which the stuck clock is measured against
     */
    private static boolean observeStuckLineLocked(long lineId, long positionMs,
                                                  long nowElapsedMs) {
        if (timeline.isEmpty() || appContext == null
                || !AppPreferences.stuckLyricFallback(appContext)) return false;
        STUCK_LINE_DETECTOR.onFrame(StuckLineDetector.Signal.of(lineId, positionMs,
                liveSessionLyric, playing, durationMs, nowElapsedMs));
        if (!STUCK_LINE_DETECTOR.timelineUnusable()) return false;
        if (STUCK_LINE_DETECTOR.consumeFallbackNotice()) {
            DiagnosticLog.record(appContext, "Lyrics", STUCK_LINE_DETECTOR.describe());
        }
        return true;
    }

    /**
     * Points the stuck-line detection at the timeline now in play. Called wherever {@code timeline}
     * is replaced — including with {@code LrcTimeline.EMPTY} — so a verdict is never carried over
     * to a different match.
     */
    private static void trackTimelineLocked(LrcTimeline value) {
        STUCK_LINE_DETECTOR.onTimeline(value == null ? 0 : value.lineCount(),
                timelineSpanMs(value));
    }

    /**
     * Total span of a timeline: the last line's start plus how long that line is shown.
     * {@link LrcTimeline} exposes no total duration, so the last line is located with
     * {@code at(Long.MAX_VALUE)}, where a missing per-line duration already falls back to the 5 s
     * hold. The value only feeds the coarse {@link StuckLineDetector#DURATION_RATIO}× comparison,
     * so that approximation does not matter.
     */
    private static long timelineSpanMs(LrcTimeline value) {
        if (value == null || value.isEmpty()) return 0L;
        LrcTimeline.At last = value.at(Long.MAX_VALUE);
        return last.lineStartMs + Math.max(0L, last.lineDurationMs);
    }

    static void reloadLyrics(Context context) {
        reloadLyrics(context, null, null);
    }

    static void reloadLyrics(Context context, String overrideTitle, String overrideArtist) {
        reloadLyrics(context, overrideTitle, overrideArtist, null, false);
    }

    static void reloadLyrics(Context context, String overrideTitle, String overrideArtist,
                             String selectedCatalogOverride) {
        reloadLyrics(context, overrideTitle, overrideArtist, selectedCatalogOverride, false);
    }

    static void reloadLyrics(Context context, String overrideTitle, String overrideArtist,
                             String selectedCatalogOverride, boolean remember) {
        initialize(context);
        long generation;
        String requestedSource;
        String requestedSourcePackage;
        String requestedMediaId;
        String requestedMediaUri;
        String requestedTitle;
        String requestedArtist;
        String requestedAlbum;
        String originalTitle;
        String originalArtist;
        long requestedDuration;
        String selectedCatalog;
        boolean playerCatalogFallback = AppPreferences.playerCatalogFallback(context);
        boolean forcedPlayerCatalog;
        synchronized (LOCK) {
            if (TextUtils.isEmpty(title)) return;
            requestedSource = source;
            requestedSourcePackage = sourcePackage;
            selectedCatalog = selectedCatalogOverride == null
                    ? AppPreferences.lyricCatalog(context, requestedSource, sourcePackage)
                    : selectedCatalogOverride;
            forcedPlayerCatalog = selectedCatalogOverride == null
                    && AppPreferences.hasForcedPlayerPackageCatalog(context, sourcePackage);
            requestedMediaId = mediaId;
            if ("kuwo".equals(requestedSource)
                    && (!TextUtils.isEmpty(overrideTitle) || overrideArtist != null)) {
                requestedMediaId = "";
            }
            requestedMediaUri = mediaUri;
            requestedTitle = TextUtils.isEmpty(overrideTitle) ? title : overrideTitle.trim();
            requestedArtist = overrideArtist == null ? artist : overrideArtist.trim();
            requestedAlbum = album;
            originalTitle = title;
            originalArtist = artist;
            requestedDuration = durationMs;
            trackKey = lyricTrackKey(requestedSource, title, artist,
                    requestedDuration, mediaId, selectedCatalog,
                    playerCatalogFallback);
            timeline = LrcTimeline.EMPTY;
            trackTimelineLocked(timeline);
            lyricLoadFinished = false;
            lyricSourceName = "";
            liveSessionLyric = "";
            netEaseAutoScrollUnsupported = false;
            usingSessionTimeline = false;
            sessionTimelineAllowed = false;
            generation = ++trackGeneration;
            cancelLyricLoadLocked();
        }
        DiagnosticLog.record(context, "Lyrics", "manual reload generation=" + generation
                + " source=" + requestedSource + " selected=" + selectedCatalog
                + " playerFallback=" + playerCatalogFallback + " title=" + requestedTitle);
        // remember=true：先把「原始元数据 → 用户选择」记成修正，下次自动匹配直接复用。
        if (remember && !TextUtils.isEmpty(overrideTitle)) {
            MatchCorrectionStore.remember(context, requestedSourcePackage, originalTitle,
                    originalArtist, requestedTitle, requestedArtist);
        }
        scheduleLyricLoad(generation, requestedSource, requestedSourcePackage,
                requestedMediaId, requestedMediaUri, requestedTitle,
                requestedArtist, requestedAlbum, requestedDuration, selectedCatalog,
                playerCatalogFallback, forcedPlayerCatalog);
    }

    static void applyResourceProfile(Context context) {
        boolean low = AppPreferences.lowResourceMode(context);
        AlbumArtLoader.setLowResourceMode(low);
        synchronized (LOCK) { albumArt = AlbumArtLoader.limitShared(albumArt, low); }
    }

    static String describe(Context context) {
        MusicSnapshot snapshot = snapshot(AppPreferences.lyricOffsetMs(context));
        if (!snapshot.active) return "等待兼容的音乐播放器\n" + MediaDiagnosisRules.verdictText(
                unavailableMetadata || MusicNotificationListener.hasServiceOnlyTitle()
                        ? MediaDiagnosisRules.Verdict.SERVICE_ONLY
                : MusicNotificationListener.getLastSessionCount() > 0
                        ? MediaDiagnosisRules.Verdict.EMPTY_SESSION : MediaDiagnosisRules.Verdict.NO_SESSION, "");
        String lyricState = snapshot.lyricAvailable ? "歌词已就绪"
                : snapshot.lyricLoaded ? "未匹配到歌词" : "正在匹配歌词";
        if (snapshot.lyricAvailable && !snapshot.lyricSourceName.isEmpty()) {
            lyricState += " · " + snapshot.lyricSourceName;
        }
        boolean unknownProgress;
        synchronized (LOCK) { unknownProgress = notificationProgressUnknown; }
        return snapshot.sourceName + " · " + (unknownProgress ? "已识别歌曲，播放器未提供进度"
                : snapshot.playing ? "播放中" : "已暂停")
                + "\n" + snapshot.title
                + (snapshot.artist.isEmpty() ? "" : " · " + snapshot.artist)
                + "\n" + lyricState
                // 「为什么没有歌词」的一句话结论（issue #62）：U 盘 / 视频场景最常见的原因直接写出来。
                + "\n" + MediaDiagnosisRules.verdictText(MediaDiagnosisRules.classify(
                snapshot.active, !snapshot.title.isEmpty(), !unknownProgress,
                snapshot.lyricLoaded, snapshot.lyricAvailable, snapshot.lyricSourceName,
                MusicNotificationListener.getLastSessionCount(),
                unavailableMetadata || MusicNotificationListener.hasServiceOnlyTitle()),
                snapshot.lyricSourceName);
    }

    static String diagnosticDetails() {
        synchronized (LOCK) {
            long updatedAgeMs = positionUpdatedAtElapsedMs <= 0L ? -1L
                    : Math.max(0L, SystemClock.elapsedRealtime() - positionUpdatedAtElapsedMs);
            return "trackGeneration=" + trackGeneration
                    + "\nsourceId=" + source
                    + "\nsourcePackage=" + sourcePackage
                    + "\nmediaIdPresent=" + !TextUtils.isEmpty(mediaId)
                    // 内嵌歌词完全依赖播放器给的 mediaUri：这一行让"拿不到路径"和"文件里没有标签"
                    // 一眼可分（issue #25）。
                    + "\nmediaUriPresent=" + !TextUtils.isEmpty(mediaUri)
                    + "\nalbumArtLoaded=" + (albumArt != null)
                    + "\nalbumArtUriPresent=" + !TextUtils.isEmpty(albumArtUri)
                    + "\nloadingAlbumArt=" + !TextUtils.isEmpty(loadingAlbumArtUri)
                    + "\nbasePositionMs=" + basePositionMs
                    + "\nlastReportedPositionMs=" + lastReportedPositionMs
                    + "\npositionUpdateAgeMs=" + updatedAgeMs
                    + "\nplaybackSpeed=" + playbackSpeed
                    + "\nplayingReason=" + playingReason
                    + "\npositionAgeMs=" + (lastPositionEvidenceElapsedMs < 0L ? -1L
                    : Math.max(0L, SystemClock.elapsedRealtime() - lastPositionEvidenceElapsedMs))
                    + "\nlyricLoadFinished=" + lyricLoadFinished
                    + "\nlyricLineCount=" + timeline.lineCount()
                    + "\nlyricLoadTaskActive=" + (lyricLoadTask != null
                    && !lyricLoadTask.isDone())
                    + "\nnetEaseAutoScrollUnsupported=" + netEaseAutoScrollUnsupported
                    + "\nliveSessionLyricPresent=" + !TextUtils.isEmpty(liveSessionLyric)
                    // 长度把"播放器没发歌词 / 只发了空白 / 真有词"三种情况分开，空白串正是
                    // 面板停在「即将开始」的那一种（issue #52）。
                    + "\nliveSessionLyricLength=" + liveSessionLyric.length()
                    + "\nliveSessionLyricUsable=" + isLiveLyricUsable(liveSessionLyric)
                    // U 盘 / 视频这类「播放器不给元数据」的场景一眼可判（issue #62）。
                    + "\ndiagnosis=" + MediaDiagnosisRules.verdictText(
                    MediaDiagnosisRules.classify(active, !TextUtils.isEmpty(title),
                            !notificationProgressUnknown, lyricLoadFinished,
                            !timeline.isEmpty() || isLiveLyricUsable(liveSessionLyric),
                            lyricSourceName, MusicNotificationListener.getLastSessionCount(),
                            unavailableMetadata || MusicNotificationListener.hasServiceOnlyTitle()), lyricSourceName)
                    + "\nkuwoWordChannelBackoffMs=" + KuwoLyricClient.wordChannelBlockedForMs()
                    + "\nmatchCorrections=" + (appContext == null ? 0
                    : MatchCorrectionStore.count(appContext))
                    + "\n" + MatchTrace.describe();
        }
    }

    private static void scheduleLyricLoad(long generation, String requestedSource,
                                          String requestedSourcePackage,
                                          String requestedMediaId, String requestedMediaUri,
                                          String requestedTitle, String requestedArtist,
                                          String requestedAlbum,
                                          long requestedDuration, String selectedCatalog,
                                          boolean playerCatalogFallback,
                                          boolean forcedPlayerCatalog) {
        synchronized (LOCK) {
            if (generation != trackGeneration) return;
            final boolean bypassMatchedCache = !sessionTimelineAllowed;
            final AtomicReference<Thread> requestThread = new AtomicReference<>();
            lyricLoadThread = requestThread;
            lyricLoadTask = LYRIC_EXECUTOR.submit(() -> {
                requestThread.set(Thread.currentThread());
                long startedAt = SystemClock.elapsedRealtime();
                DiagnosticLog.record(appContext, "Lyrics", "load task started generation="
                        + generation + " source=" + requestedSource + " title=" + requestedTitle);
                try {
                    MultiSourceLyricClient.Result result = lyricClient.load(requestedSource,
                            selectedCatalog, playerCatalogFallback, forcedPlayerCatalog,
                            requestedSourcePackage, requestedMediaId, requestedMediaUri,
                            requestedTitle, requestedArtist, requestedAlbum, requestedDuration, () -> {
                                synchronized (LOCK) {
                                    return generation == trackGeneration && usingSessionTimeline
                                            ? timeline : LrcTimeline.EMPTY;
                                }
                            }, bypassMatchedCache);
                    synchronized (LOCK) {
                        if (generation != trackGeneration || usingSessionTimeline
                                && !"local".equals(result.providerId)) {
                            DiagnosticLog.record(appContext, "Lyrics", "load result discarded generation="
                                    + generation + " currentGeneration=" + trackGeneration);
                            return;
                        }
                        timeline = result.timeline;
                        trackTimelineLocked(timeline);
                        lyricSourceName = result.sourceName;
                        lyricLoadFinished = true;
                        if ("local".equals(result.providerId)) {
                            usingSessionTimeline = false;
                            sessionTimelineAllowed = false;
                        }
                    }
                    DiagnosticLog.record(appContext, "Lyrics", "load task finished generation="
                            + generation + " provider=" + result.providerId + " lines="
                            + result.timeline.lineCount() + " elapsedMs="
                            + (SystemClock.elapsedRealtime() - startedAt));
                } catch (Throwable error) {
                    Log.w(TAG, "Unable to load lyric for " + requestedTitle, error);
                    synchronized (LOCK) {
                        if (generation == trackGeneration) lyricLoadFinished = true;
                    }
                    DiagnosticLog.record(appContext, "Lyrics", "load task failed generation="
                            + generation + " elapsedMs="
                            + (SystemClock.elapsedRealtime() - startedAt) + " error="
                            + error.getClass().getSimpleName() + ": "
                            + (error.getMessage() == null ? "" : error.getMessage()));
                } finally {
                    requestThread.set(null);
                }
            });
        }
    }

    private static void cancelLyricLoadLocked() {
        if (lyricLoadTask != null) {
            lyricLoadTask.cancel(true);
            Thread thread = lyricLoadThread.get();
            if (thread != null) LyricHttp.cancel(thread);
            lyricLoadTask = null;
        }
        // 换歌时也把还在跑的「缓存后台升级」掐掉：那是上一首歌的请求，别让它继续占线程（issue #74）。
        MultiSourceLyricClient.cancelPendingUpgrade();
    }

    /** 封面加载失败后再次调度的最短间隔：连续失败按 15s、30s、60s… 退避到 5 分钟（issue #199）。 */
    private static final long ALBUM_ART_RETRY_BASE_MS = 15_000L;
    private static final long ALBUM_ART_RETRY_MAX_MS = 5L * 60_000L;
    /** 曲目封面缓存条数：够覆盖「切歌→切回」，又不至于在低配车机上占太多内存（issue #199）。 */
    private static final int ALBUM_ART_CACHE_SIZE = 3;
    /** 超过这个大小的封面不进缓存：低配档的图片缓存上限本来就只有 1 MiB。 */
    private static final int ALBUM_ART_CACHE_MAX_BYTES = 384 * 1024;

    private static boolean albumArtRetryAllowedLocked(String address, long now) {
        return !TextUtils.equals(address, failedAlbumArtUri) || now >= albumArtRetryAtElapsedMs;
    }

    private static void resetAlbumArtRetryLocked() {
        failedAlbumArtUri = "";
        albumArtRetryAtElapsedMs = 0L;
        albumArtFailureCount = 0;
    }

    /** 记住这张图属于哪个曲目：切歌/复用/重启后同一首歌还能立刻显示封面（issue #199）。 */
    private static void rememberAlbumArtLocked(String key, Bitmap art) {
        if (art == null || TextUtils.isEmpty(key)) return;
        if (art.getByteCount() > ALBUM_ART_CACHE_MAX_BYTES) return;
        ALBUM_ART_CACHE.put(key, art);
    }

    private static Bitmap cachedAlbumArtLocked(String key) {
        return TextUtils.isEmpty(key) ? null : ALBUM_ART_CACHE.get(key);
    }

    private static void noteAlbumArtFailureLocked(String address) {
        albumArtFailureCount = Math.min(8, albumArtFailureCount + 1);
        long backoff = albumArtRetryDelayMs(albumArtFailureCount);
        failedAlbumArtUri = address;
        albumArtRetryAtElapsedMs = SystemClock.elapsedRealtime() + backoff;
        DiagnosticLog.record(appContext, "AlbumArt", "load failed address=" + address
                + " retryInMs=" + backoff + " failures=" + albumArtFailureCount);
    }

    /** 第 {@code failureCount} 次失败后要等多久才重试同一个封面地址（15s 起，翻倍，封顶 5 分钟）。 */
    static long albumArtRetryDelayMs(int failureCount) {
        int capped = Math.max(1, Math.min(8, failureCount));
        return Math.min(ALBUM_ART_RETRY_MAX_MS, ALBUM_ART_RETRY_BASE_MS << (capped - 1));
    }

    private static void scheduleAlbumArtLoad(long generation, String address) {
        ART_EXECUTOR.execute(() -> {
            Bitmap loaded = AlbumArtLoader.load(appContext, address);
            synchronized (LOCK) {
                // 无论成功失败都要放开「正在加载」闸门：失败时若一直留着，同一个地址（同一张专辑，
                // 或播放器只在首曲给封面地址）会让后续每首歌都被判成「已在加载」，封面永远是黑方块
                // （issue #199）。失败后再按地址退避重试，避免每次状态更新都去拉同一个坏地址。
                if (TextUtils.equals(address, loadingAlbumArtUri)) loadingAlbumArtUri = "";
                if (loaded == null) {
                    noteAlbumArtFailureLocked(address);
                    return;
                }
                resetAlbumArtRetryLocked();
                if (generation == trackGeneration && TextUtils.equals(address, albumArtUri)) {
                    albumArt = loaded;
                    rememberAlbumArtLocked(trackKey, loaded);
                }
            }
        });
    }

    private static void scheduleCatalogAlbumArtLoad(long generation, String requestedTitle,
                                                     String requestedArtist,
                                                     long requestedDuration) {
        ART_EXECUTOR.execute(() -> {
            long startedAt = SystemClock.elapsedRealtime();
            String address = CoverArtSearchClient.find(appContext, requestedTitle, requestedArtist,
                    requestedDuration);
            DiagnosticLog.record(appContext, "AlbumArt", "catalog search title=" + requestedTitle
                    + " artist=" + requestedArtist + " found=" + !TextUtils.isEmpty(address)
                    + " elapsedMs=" + (SystemClock.elapsedRealtime() - startedAt));
            if (TextUtils.isEmpty(address)) return;
            Bitmap loaded = AlbumArtLoader.load(appContext, address);
            if (loaded == null) {
                DiagnosticLog.record(appContext, "AlbumArt", "catalog cover decode failed address="
                        + address);
                return;
            }
            synchronized (LOCK) {
                if (generation == trackGeneration && albumArt == null) {
                    albumArt = loaded;
                    rememberAlbumArtLocked(trackKey, loaded);
                }
            }
        });
    }

    private static long currentPositionLocked() {
        long position = Math.max(0L, basePositionMs);
        if (active && playing && playbackSpeed != 0f) {
            position += (long) ((SystemClock.elapsedRealtime() - positionUpdatedAtElapsedMs)
                    * playbackSpeed);
        }
        if (durationMs > 0L) position = Math.min(position, durationMs);
        return Math.max(0L, position);
    }

    private static String safe(String value) { return value == null ? "" : value; }

    /**
     * Some automotive MediaSession implementations publish metadata and position updates while
     * leaving playbackState at STATE_NONE. The notification listener already treats those
     * sessions as usable, so hiding them here made every such player look unsupported.
     */
    static boolean isDisplayableSession(String sessionTitle, int stateValue) {
        return sessionTitle != null && !sessionTitle.trim().isEmpty()
                && stateValue != MusicPlaybackData.STATE_STOPPED
                && stateValue != MusicPlaybackData.STATE_ERROR;
    }

    static boolean isPositionAdvancing(String sessionTitle, boolean statePresent,
                                       int stateValue, boolean sampledProgress) {
        return PlaybackClockRules.advances(PlaybackClockRules.reason(sessionTitle,
                statePresent, stateValue, sampledProgress, false, -1L));
    }

    static boolean hasMeaningfulPositionChange(long previousPosition, long newPosition) {
        return previousPosition >= 0L && Math.abs(newPosition - previousPosition) > 100L;
    }

    static String lyricTrackKey(String source, String title, String artist, long durationMs,
                                String mediaId, String selectedCatalog,
                                boolean playerCatalogFallback) {
        String directMediaId = TrackIdentityRules.catalogTrackId(source, mediaId);
        // Duration and opaque media IDs often arrive late or oscillate on car players. Soda/Kuwo's
        // numeric track ID is the catalog ID used by their lyric endpoints, so it is stable enough
        // to distinguish consecutive songs even when title/artist metadata arrives in stages.
        return safe(source) + "\n" + identityText(title) + "\n" + identityText(artist)
                + "\n" + directMediaId + "\n" + safe(selectedCatalog)
                + "\n" + playerCatalogFallback;
    }

    static boolean shouldKeepSodaTrackIdentity(String incomingSource, boolean sameSource,
                                               String currentTitle, String incomingTitle,
                                               String currentArtist, String incomingArtist,
                                               long currentDuration, long incomingDuration) {
        return shouldKeepSodaTrackIdentity(incomingSource, sameSource,
                currentTitle, incomingTitle, currentArtist, incomingArtist,
                currentDuration, incomingDuration, "", "");
    }

    static boolean shouldKeepSodaTrackIdentity(String incomingSource, boolean sameSource,
                                               String currentTitle, String incomingTitle,
                                               String currentArtist, String incomingArtist,
                                               long currentDuration, long incomingDuration,
                                               String currentMediaId, String incomingMediaId) {
        return shouldKeepLiveLyricTrackIdentity(incomingSource, sameSource,
                currentTitle, incomingTitle, currentArtist, incomingArtist,
                currentDuration, incomingDuration, currentMediaId, incomingMediaId);
    }

    static boolean shouldKeepLiveLyricTrackIdentity(String incomingSource, boolean sameSource,
                                                     String currentTitle, String incomingTitle,
                                                     String currentArtist, String incomingArtist,
                                                     long currentDuration, long incomingDuration,
                                                     String currentMediaId, String incomingMediaId) {
        if (!sameSource || !usesLiveTitleMetadata(incomingSource)
                || safe(currentTitle).trim().isEmpty()) return false;
        if (!"soda".equals(incomingSource)) {
            return shouldKeepTitleAsLiveLyric(currentTitle, incomingTitle,
                    currentArtist, incomingArtist, currentDuration, incomingDuration,
                    currentMediaId, incomingMediaId);
        }
        String currentTrackId = SodaLyricClient.trackId(currentMediaId);
        String incomingTrackId = SodaLyricClient.trackId(incomingMediaId);
        if (!currentTrackId.isEmpty() && !incomingTrackId.isEmpty()
                && !currentTrackId.equals(incomingTrackId)) {
            return false;
        }
        boolean titleChanged = !safe(incomingTitle).trim().isEmpty()
                && !sameIdentityText(currentTitle, incomingTitle);
        boolean artistChanged = !safe(currentArtist).trim().isEmpty()
                && !safe(incomingArtist).trim().isEmpty()
                && !sameIdentityText(currentArtist, incomingArtist);
        if (!titleChanged && !artistChanged) return false;
        boolean durationChanged = currentDuration > 0L && incomingDuration > 0L
                && Math.abs(currentDuration - incomingDuration) > 2_000L;
        // Live-lyric mode mutates one identity field at a time. A simultaneous title+artist
        // replacement is a real track switch even when DURATION is stale or temporarily absent.
        return !(titleChanged && artistChanged || durationChanged && titleChanged);
    }

    /** Conservative generic rule: only TITLE changes while all track identity evidence holds. */
    private static boolean shouldKeepTitleAsLiveLyric(String currentTitle, String incomingTitle,
                                                       String currentArtist, String incomingArtist,
                                                       long currentDuration, long incomingDuration,
                                                       String currentMediaId, String incomingMediaId) {
        if (!safe(currentMediaId).trim().isEmpty()
                && !safe(incomingMediaId).trim().isEmpty()
                && !safe(currentMediaId).equals(safe(incomingMediaId))) {
            return false;
        }
        boolean titleChanged = !safe(incomingTitle).trim().isEmpty()
                && !sameIdentityText(currentTitle, incomingTitle);
        boolean artistChanged = !safe(currentArtist).trim().isEmpty()
                && !safe(incomingArtist).trim().isEmpty()
                && !sameIdentityText(currentArtist, incomingArtist);
        boolean durationChanged = currentDuration > 0L && incomingDuration > 0L
                && Math.abs(currentDuration - incomingDuration) > 2_000L;
        return titleChanged && !artistChanged && !durationChanged;
    }

    /**
     * 「锚定复合身份」判据（issue #68）。
     *
     * <p>LX-X Music（落雪音乐）这类播放器会把**当前歌词行**写进 TITLE，同时把 ARTIST 变成「歌名 - 歌手」。
     * 两个字段一起变，通用规则（只认单字段实时歌词，{@link #shouldKeepLiveLyricTrackIdentity}）会判定成
     * 换歌，于是歌词在「匹配到」和「暂无匹配歌词」之间来回跳。
     *
     * <p>命中条件：来源没变、正在播放、已存标题非空、进来的 ARTIST 以该标题开头（说明它是复合串）、
     * 进来的 TITLE 既不是同一个标题、也不是「歌名 - 歌手」这种结构化标题，且播放器没有给出不同的稳定
     * mediaId。命中时把标题锚定在已匹配的歌名上，ARTIST 取去掉前缀的干净版本，原始 TITLE 当实时歌词。
     */
    static boolean anchoredCompositeIdentity(String storedTitle, String incomingTitle,
                                             String incomingArtist, boolean sameSource,
                                             boolean playing, String storedMediaId,
                                             String incomingMediaId) {
        String stored = safe(storedTitle).trim();
        String title = safe(incomingTitle).trim();
        String artist = safe(incomingArtist).trim();
        if (!sameSource || !playing) return false;
        if (stored.isEmpty() || title.isEmpty() || artist.isEmpty()) return false;
        if (artist.length() <= stored.length()) return false;
        if (!artist.regionMatches(true, 0, stored, 0, stored.length())) return false;
        if (sameIdentityText(title, stored)) return false;
        if (LocalTrackQueryRules.looksLikeStructuredTrackTitle(title)) return false;
        String storedId = safe(storedMediaId).trim();
        String incomingId = safe(incomingMediaId).trim();
        return storedId.isEmpty() || incomingId.isEmpty() || storedId.equals(incomingId);
    }

    static String stableArtistFromComposite(String stableTitle, String rawArtist) {        String titleValue = safe(stableTitle).trim();
        String artistValue = safe(rawArtist).trim();
        if (titleValue.isEmpty() || artistValue.length() <= titleValue.length()
                || !artistValue.regionMatches(true, 0, titleValue, 0, titleValue.length())) {
            return artistValue;
        }
        String suffix = artistValue.substring(titleValue.length()).trim();
        if (suffix.matches("^[—–\\-·•|｜/:：,，].*")) {
            return suffix.replaceFirst("^[—–\\-·•|｜/:：,，]+\\s*", "").trim();
        }
        return artistValue;
    }

    /**
     * Separator shapes seen between the song name and the artist in a composite artist slot,
     * grouped by how safe they are to split on and tried group by group, last match first.
     */
    private static final String[][] COMPOSITE_SEPARATORS = {
            {" — ", " – ", " - "},
            {"·", "•"},
            {" | ", "｜"},
            {"：", ":"},
            {"/", "|", "-"},
    };

    /**
     * The song name inside a composite artist slot such as {@code "稻香 - 周杰伦"} or
     * {@code "稻香·周杰伦"}, or {@code ""} when the text carries no separator to split on.
     *
     * <p>A bare {@code -} or {@code /} is also how plenty of artist names are spelled ({@code
     * A-Lin}, {@code AC/DC}, {@code Lo-Fi}), so those two only count as a separator when there is
     * Chinese text around them — the "歌名-歌手" shape this exists for. Spaced hyphens and the
     * remaining punctuation are unambiguous enough to split on as they are.
     */
    /**
     * 「歌名 - 歌手」这类复合歌手，只有强分隔符（两侧带空格的长横线、中点、全角竖线、冒号）才足以
     * 说明歌手栏里装的不是单纯的歌手名。裸 {@code -} {@code /} {@code |} 同样用来分隔多位歌手
     * （{@code 周杰伦/费玉清}），在元数据本来就规范的播放器上据此改写歌名会让本地 {@code .lrc}
     * 按文件名匹配全部失效（issue #201）。
     */
    static boolean titleIncludesArtist(String title, String artist) {
        String name = safe(artist).trim();
        String value = safe(title).trim();
        if (name.isEmpty() || !value.endsWith(name)) return false;
        String prefix = value.substring(0, value.length() - name.length()).trim();
        return prefix.length() > 1 && "-—–|｜".indexOf(prefix.charAt(prefix.length() - 1)) >= 0;
    }

    static boolean compositeArtistUsesStrongSeparator(String rawArtist) {
        String value = safe(rawArtist).trim();
        for (int group = 0; group < COMPOSITE_SEPARATORS.length - 1; group++) {
            for (String candidate : COMPOSITE_SEPARATORS[group]) {
                int found = value.lastIndexOf(candidate);
                if (("·".equals(candidate) || "•".equals(candidate))
                        && (found < 2 || value.substring(0, found).trim().length() < 2
                        || value.substring(found + 1).trim().length() < 2)) continue;
                if (found >= 1 && found < value.length() - candidate.length()) return true;
            }
        }
        return false;
    }

    static String titleFromCompositeArtist(String rawArtist) {
        String value = safe(rawArtist).trim();
        for (String[] group : COMPOSITE_SEPARATORS) {
            int index = -1;
            String token = "";
            for (String candidate : group) {
                int found = value.lastIndexOf(candidate);
                if (found >= 1 && found > index) {
                    index = found;
                    token = candidate;
                }
            }
            if (index < 1) continue;
            String title = value.substring(0, index).trim();
            String artist = value.substring(index + token.length()).trim();
            if (title.isEmpty() || artist.isEmpty()) continue;
            if (isAmbiguousSeparator(token) && !containsHan(value)) continue;
            return title;
        }
        return "";
    }

    /** A separator that is also common inside a single artist name. */
    private static boolean isAmbiguousSeparator(String token) {
        return "-".equals(token) || "/".equals(token) || "|".equals(token);
    }

    private static boolean containsHan(String value) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character >= 0x4E00 && character <= 0x9FFF) return true;      // CJK Unified
            if (character >= 0x3400 && character <= 0x4DBF) return true;      // Extension A
        }
        return false;
    }

    /**
     * The fallback for callers that do not run the stuck-line detection
     * ({@link StuckLineDetector}): the matched timeline is never rejected, so the live lyric only
     * takes over while nothing is matched.
     */
    static boolean isLiveSessionLyricFallbackAvailable(String source, boolean loadFinished,
                                                        LrcTimeline catalogTimeline,
                                                        String liveLyric) {
        return isLiveSessionLyricFallbackAvailable(source, loadFinished, catalogTimeline,
                liveLyric, false);
    }

    /**
     * @param timelineUnusable the matched timeline was rejected by {@link StuckLineDetector}
     *                         (issue #44): "matched but it never scrolls" now falls back exactly
     *                         like "nothing matched" does. Callers that do not run the detection
     *                         pass {@code false} and keep the original behaviour.
     */
    static boolean isLiveSessionLyricFallbackAvailable(String source, boolean loadFinished,
                                                        LrcTimeline catalogTimeline,
                                                        String liveLyric, boolean timelineUnusable) {
        if ("dftc_media".equals(source)) return isLiveLyricUsable(liveLyric);
        return usesLiveTitleMetadata(source) && (loadFinished || "soda".equals(source))
                && (timelineUnusable || catalogTimeline == null || catalogTimeline.isEmpty())
                && isLiveLyricUsable(liveLyric);
    }

    /**
     * Whether the player published a live lyric that can actually be shown.
     *
     * <p>A blank string is not a lyric. {@link LrcTimeline#liveLine(String)} trims what it renders,
     * so accepting a blank one here let the display hand the panel over to an empty current line:
     * {@code LyricsPanelView.currentText()} then fell through to 「即将开始」, and because the
     * fallback kept answering "available" it never came back to the catalog timeline it had just
     * abandoned — the panel stayed on that text for the whole track (issue #52). Deciding on the
     * trimmed text keeps the two sides consistent.</p>
     */
    static boolean isLiveLyricUsable(String liveLyric) {
        return liveLyric != null && !liveLyric.trim().isEmpty();
    }

    static boolean isNetEaseAutoScrollUnsupported(String source, String rawTitle) {
        if (!"netease".equals(source) || rawTitle == null) return false;
        String normalized = rawTitle.replaceAll("\\s+", "");
        return normalized.contains("该歌词不支持自动滚动");
    }

    private static boolean usesLiveTitleMetadata(String source) {
        // Any MediaSession publisher may use title as its current lyric. The track-identity
        // checks above are intentionally source-neutral so this remains safe for unknown apps.
        return !TextUtils.isEmpty(source);
    }

    /**
     * Whether a composite artist slot should be reparsed into the track identity.
     *
     * <p>汽水音乐 always does this — its observed metadata depends on it. For everything else the
     * user opts in: the preference is for the channels whose title slot carries a lyric line,
     * which is AVRCP and the generic MediaSession bucket unknown apps land in. Players with their
     * own lyric channel keep the plain "title = song, artist = artist" mapping. The generic bucket
     * also holds car head units whose metadata is already well formed (issue #201), so there a
     * bare {@code -} / {@code /} / {@code |} in the artist slot is not enough to rewrite the
     * identity — see {@link #compositeArtistUsesStrongSeparator(String)}.
     */
    private static boolean readsTitleFromArtist(Context context, String source, String rawArtist) {
        if ("soda".equals(source)) return true;
        if (!AppPreferences.compositeIdentityFromArtist(context)) return false;
        if ("bluetooth".equals(source)) return true;
        if (!"media".equals(source)) return false;
        // 通用 media 桶里大量是元数据本来就规范的车机自带播放器（比亚迪 USB 音乐等，issue #201）：
        // 只有强分隔符才说明歌手栏里塞了「歌名 - 歌手」，否则「周杰伦/费玉清」会被当成复合身份，
        // 歌名被改写、原始歌名被当实时歌词，本地 .lrc 直接匹配不到。
        return compositeArtistUsesStrongSeparator(rawArtist);
    }

    /**
     * 已知会把歌词写进标题槽的通道：汽水的实时歌词、AVRCP 的标题、车机实时歌词通道。
     * 其它通道把歌名挪去当「实时歌词」只会让时间轴为空（issue #201）。
     */
    static boolean sourceKeepsLyricInTitle(String source) {
        return "soda".equals(source) || "dftc_media".equals(source) || "bluetooth".equals(source);
    }

    private static String liveSessionLyricSourceName(String source) {
        if ("qqmusic".equals(source)) return "QQ 实时歌词";
        if ("soda".equals(source)) return "汽水实时歌词";
        if ("kugou".equals(source)) return "酷狗实时歌词";
        if ("kuwo".equals(source)) return "酷我实时歌词";
        if ("netease".equals(source)) return "网易云实时歌词";
        if ("ximalaya".equals(source)) return "喜马拉雅实时歌词";
        if ("dftc_media".equals(source)) return "车机播放器实时歌词";
        return "播放器实时歌词";
    }

    private static boolean sameIdentityText(String left, String right) {
        String normalizedLeft = identityText(left);
        return !normalizedLeft.isEmpty() && normalizedLeft.equals(identityText(right));
    }

    private static String identityText(String value) {
        return safe(value).toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\s]+", "");
    }
}
