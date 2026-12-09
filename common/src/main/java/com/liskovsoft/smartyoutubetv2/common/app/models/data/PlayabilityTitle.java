package com.liskovsoft.smartyoutubetv2.common.app.models.data;

/**
 * The playability reason replaces a video's title so the user sees why it can't play. A response
 * for a playable video must never do that (seen on a phone: the title became "OK" after a reload
 * following a network drop).
 */
public final class PlayabilityTitle {
    private PlayabilityTitle() {
    }

    /**
     * @param reason     playability reason of the format response, may be null
     * @param unplayable the response says the video can't be played
     * @param hasMedia   the response carries something playable
     * @return the text to show instead of the title, or null to keep the real title
     */
    public static String of(String reason, boolean unplayable, boolean hasMedia) {
        if (reason == null || reason.trim().isEmpty() || "OK".equalsIgnoreCase(reason.trim())) {
            return null;
        }
        return !unplayable && hasMedia ? null : reason;
    }
}
