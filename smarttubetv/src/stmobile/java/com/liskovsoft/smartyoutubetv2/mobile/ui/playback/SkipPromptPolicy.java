package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

/** When the SponsorBlock Skip button (#188) is offered and when it is on screen. No Android, unit-tested. */
final class SkipPromptPolicy {
    /** How long the button stays over a clean picture; after that it comes and goes with the controls. */
    static final long SOLO_MS = 8_000;
    /** Seeks land slightly before the requested point; don't count that as leaving the segment. */
    private static final long START_SLACK_MS = 1_000;

    private SkipPromptPolicy() {
    }

    /** Whether the position is still in the segment, so the skip still makes sense. */
    static boolean isActive(long positionMs, long startMs, long endMs) {
        return positionMs >= startMs - START_SLACK_MS && positionMs < endMs;
    }

    /** @param shownForMs time since the button first appeared for this segment */
    static boolean isVisible(long shownForMs, boolean controlsShown) {
        return controlsShown || shownForMs < SOLO_MS;
    }
}
