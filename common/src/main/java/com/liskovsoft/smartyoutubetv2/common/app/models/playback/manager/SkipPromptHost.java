package com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager;

/**
 * Optional player ability (#188): asks "skip this segment?" with a button of its own over the video.
 * Players that don't implement it (the TV ones) get the usual SponsorBlock dialog.
 */
public interface SkipPromptHost {
    /**
     * Offer the skip until the segment ends, the position leaves it or the video changes.
     * @return false if the button can't be shown right now, so the caller should use the dialog
     */
    boolean showSkipPrompt(String category, long startMs, long endMs, Runnable onSkip);
}
