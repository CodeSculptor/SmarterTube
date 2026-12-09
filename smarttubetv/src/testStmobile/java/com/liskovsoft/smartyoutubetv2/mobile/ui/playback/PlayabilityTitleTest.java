package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.PlayabilityTitle;

import org.junit.Test;

public class PlayabilityTitleTest {
    @Test
    public void okNeverBecomesTitle() {
        assertNull(PlayabilityTitle.of("OK", false, false));
        assertNull(PlayabilityTitle.of("OK", true, false));
        assertNull(PlayabilityTitle.of(" ok ", false, true));
    }

    @Test
    public void playableResponseKeepsRealTitle() {
        assertNull(PlayabilityTitle.of("Some notice", false, true));
        assertNull(PlayabilityTitle.of(null, false, true));
        assertNull(PlayabilityTitle.of("", false, false));
    }

    @Test
    public void errorsAndUpcomingStillShowTheReason() {
        assertEquals("Video unavailable", PlayabilityTitle.of("Video unavailable", true, false));
        assertEquals("Age restricted", PlayabilityTitle.of("Age restricted", true, true));
        assertEquals("Premieres in 2 hours", PlayabilityTitle.of("Premieres in 2 hours", false, false));
    }
}
