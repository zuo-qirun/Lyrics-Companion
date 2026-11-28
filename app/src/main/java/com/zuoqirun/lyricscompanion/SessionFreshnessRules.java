package com.zuoqirun.lyricscompanion;

/**
 * 残留会话判据（issue #204）：比亚迪 DiLink 这类车机在蓝牙播放时不给新会话，前一个播放器的会话会一直
 * 停在「播放中」，面板于是一直显示上一首的歌词。播放器不再刷新位置就是一个可靠的死会话信号，所以判据
 * 只看「上次位置证据距今多久」，不看估计位置领先多少。
 */
final class SessionFreshnessRules {
    static final int MAX_TIMEOUT_SECONDS = 300;

    private SessionFreshnessRules() {}

    static int clampTimeoutSeconds(int seconds) {
        return Math.max(0, Math.min(MAX_TIMEOUT_SECONDS, seconds));
    }

    /**
     * @param lastPositionEvidenceElapsedMs 上一次位置真的变了（或带了新时间戳）的时刻；负值表示这个
     *                                      会话从头到尾没给过位置，例如只发通知的播放器，此时不判定。
     * @param timeoutMs                     0 表示关闭该判定。
     */
    static boolean expired(boolean active, boolean playing, long nowElapsedMs,
                           long lastPositionEvidenceElapsedMs, long timeoutMs) {
        if (timeoutMs <= 0L) return false;
        if (!active || !playing) return false;
        if (lastPositionEvidenceElapsedMs < 0L) return false;
        return nowElapsedMs - lastPositionEvidenceElapsedMs >= timeoutMs;
    }
}
