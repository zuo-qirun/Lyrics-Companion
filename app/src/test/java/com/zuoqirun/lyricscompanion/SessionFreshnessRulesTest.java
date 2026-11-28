package com.zuoqirun.lyricscompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** issue #204：判断「会话还在，但播放器已经不再更新进度」的死会话。 */
public class SessionFreshnessRulesTest {

    @Test
    public void expiresOnlyWhenPlayingWithoutPositionEvidence() {
        long timeout = 30_000L;
        assertTrue(SessionFreshnessRules.expired(true, true, 100_000L, 70_000L, timeout));
        assertFalse("证据还新鲜", SessionFreshnessRules.expired(true, true, 100_000L, 90_000L, timeout));
        assertFalse("暂停中不判定", SessionFreshnessRules.expired(true, false, 100_000L, 0L, timeout));
        assertFalse("没有活跃会话", SessionFreshnessRules.expired(false, true, 100_000L, 0L, timeout));
    }

    @Test
    public void disabledOrPositionlessSessionsNeverExpire() {
        assertFalse("0 秒表示关闭", SessionFreshnessRules.expired(true, true, 999_999L, 0L, 0L));
        assertFalse("从未给过位置（只发通知的播放器）",
                SessionFreshnessRules.expired(true, true, 999_999L, -1L, 30_000L));
    }

    @Test
    public void timeoutStaysInsideDocumentedRange() {
        assertEquals(0, SessionFreshnessRules.clampTimeoutSeconds(-5));
        assertEquals(30, SessionFreshnessRules.clampTimeoutSeconds(30));
        assertEquals(SessionFreshnessRules.MAX_TIMEOUT_SECONDS,
                SessionFreshnessRules.clampTimeoutSeconds(9_999));
    }
}
