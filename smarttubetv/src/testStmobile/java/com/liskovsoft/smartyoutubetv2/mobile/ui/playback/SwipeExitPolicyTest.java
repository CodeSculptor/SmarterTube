package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SwipeExitPolicyTest {
    @Test
    public void landscapeSidesStayWithVolumeAndBrightness() {
        assertFalse(SwipeExitPolicy.startsInZone(700, 2400, true));
        assertTrue(SwipeExitPolicy.startsInZone(1200, 2400, true));
        assertFalse(SwipeExitPolicy.startsInZone(1700, 2400, true));
    }

    @Test
    public void uprightUsesTheWholeWidth() {
        assertTrue(SwipeExitPolicy.startsInZone(50, 1080, false));
        assertTrue(SwipeExitPolicy.startsInZone(1000, 1080, false));
    }

    @Test
    public void onlyAClearDownwardSwipeExits() {
        assertTrue(SwipeExitPolicy.isExit(20, 300, 100));
        assertFalse("too short", SwipeExitPolicy.isExit(0, 90, 100));
        assertFalse("upwards", SwipeExitPolicy.isExit(0, -300, 100));
        assertFalse("diagonal", SwipeExitPolicy.isExit(-200, 300, 100));
        assertFalse("dragged back up", SwipeExitPolicy.isExit(5, 10, 100));
    }
}
