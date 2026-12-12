package com.zuoqirun.lyricscompanion;

/**
 * 歌词匹配用的曲目身份（歌名 + 歌手），和面板显示的元数据分开保存（issue #211）。
 *
 * <p>播放器把当前歌词行写进 TITLE、把「歌名 - 歌手」写进 ARTIST 时，{@link MusicStateStore} 的
 * 保护规则会把字段回钉成真正的歌名/歌手；用户确认过的修正（{@link MatchCorrectionStore}）又只应
 * 影响歌词匹配。过去匹配键直接用 {@code newTitle/newArtist} 计算，于是保护规则回钉之后匹配键仍
 * 停在被替换前的值：蓝牙每刷一句歌词，曲目键就抖一次，被判成换歌、歌词清空（aa483e8 引入的回归）。
 *
 * <p>本类只描述"匹配身份"的组装，不碰 Android 类型，便于单测覆盖：{@link #displayed} 取保护规则
 * 回钉后的显示值，{@link #corrected} 在其上叠加用户修正。修正里为空的字段保留原值 —— 用户可能只
 * 改歌名或只改歌手。
 */
final class MatchIdentity {
    final String title;
    final String artist;

    private MatchIdentity(String title, String artist) {
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
    }

    /** 保护规则改写完之后的显示值，作为歌词匹配的起点。 */
    static MatchIdentity displayed(String title, String artist) {
        return new MatchIdentity(title, artist);
    }

    /** 叠加用户确认过的修正；修正里为空（或只有空白）的字段保留原值，不把原字段抹掉。 */
    MatchIdentity corrected(String correctedTitle, String correctedArtist) {
        String nextTitle = isEmpty(correctedTitle) ? title : correctedTitle;
        String nextArtist = isEmpty(correctedArtist) ? artist : correctedArtist;
        return new MatchIdentity(nextTitle, nextArtist);
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    public String toString() {
        return "MatchIdentity{title='" + title + "', artist='" + artist + "'}";
    }
}
