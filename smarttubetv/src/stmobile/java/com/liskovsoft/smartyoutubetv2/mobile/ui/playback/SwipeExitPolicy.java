package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

/**
 * Pure logic for swiping down on the video to leave full screen (#178). In landscape the sides
 * belong to the volume and brightness swipes (#48), so only the middle third leaves full screen;
 * upright full screen has no such swipes and takes the whole width. No Android dependencies.
 */
final class SwipeExitPolicy {
    /** How far down the finger must end up, matching the swipe up that enters full screen (#62). */
    static final float MIN_DISTANCE_DP = 48f;

    /** Whether a touch that goes down at {@code x} may become the exit swipe. */
    static boolean startsInZone(float x, int width, boolean landscape) {
        return !landscape || (x >= width / 3f && x <= width * 2 / 3f);
    }

    /** Judged when the finger lifts, so dragging back up calls it off. */
    static boolean isExit(float dx, float dy, float minDistance) {
        return dy > minDistance && dy > 2 * Math.abs(dx);
    }

    private SwipeExitPolicy() {}
}
