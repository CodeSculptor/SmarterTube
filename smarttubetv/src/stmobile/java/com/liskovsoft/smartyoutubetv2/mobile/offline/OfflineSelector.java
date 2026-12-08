package com.liskovsoft.smartyoutubetv2.mobile.offline;

import java.util.List;

/**
 * Picks the streams to save. Only H.264 (video/mp4, avc1) and AAC (audio/mp4, mp4a.40) are
 * considered: every supported device decodes them, and YouTube offers them up to 1080p.
 */
public final class OfflineSelector {
    /** The "audio only" choice. */
    public static final int AUDIO_ONLY = 0;
    private static final int PREFERRED_AUDIO_ITAG = 140; // AAC-LC stereo

    private OfflineSelector() {}

    /** The tallest H.264 stream whose short side is at most {@code maxHeight}, or null. */
    public static OfflineStream video(List<OfflineStream> streams, int maxHeight) {
        OfflineStream best = null;
        for (OfflineStream s : streams) {
            if (!usable(s, "video/mp4", "avc1") || lines(s) > maxHeight) continue;
            if (best == null || lines(s) > lines(best) || (lines(s) == lines(best) && s.fps > best.fps)) {
                best = s;
            }
        }
        return best;
    }

    /** The original-language AAC track, preferring itag 140 without range compression; or null. */
    public static OfflineStream audio(List<OfflineStream> streams) {
        OfflineStream best = null;
        for (OfflineStream s : streams) {
            if (!usable(s, "audio/mp4", "mp4a.40")) continue;
            if (best == null || audioScore(s) > audioScore(best)) {
                best = s;
            }
        }
        return best;
    }

    /** "720p" counts the short side, so vertical videos compare correctly. */
    public static int lines(OfflineStream s) {
        if (s.width > 0 && s.height > 0) return Math.min(s.width, s.height);
        return s.height;
    }

    private static int audioScore(OfflineStream s) {
        int score = 0;
        if (s.language == null || s.language.contains("original")) score += 4;
        if (!s.drc) score += 2;
        if (s.itag == PREFERRED_AUDIO_ITAG) score += 1;
        return score;
    }

    private static boolean usable(OfflineStream s, String type, String codec) {
        return s.url != null && !s.url.isEmpty() && !s.otf && s.mimeType != null
                && s.mimeType.startsWith(type) && s.mimeType.contains(codec);
    }
}
