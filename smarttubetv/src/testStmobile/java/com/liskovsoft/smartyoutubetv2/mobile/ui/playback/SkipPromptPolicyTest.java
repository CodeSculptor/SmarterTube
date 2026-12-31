package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SkipPromptPolicyTest {
    @Test
    public void offeredOnlyInsideTheSegment() {
        assertTrue(SkipPromptPolicy.isActive(60_000, 60_000, 90_000));
        assertTrue(SkipPromptPolicy.isActive(89_999, 60_000, 90_000));
        assertFalse(SkipPromptPolicy.isActive(90_000, 60_000, 90_000));
        assertFalse(SkipPromptPolicy.isActive(30_000, 60_000, 90_000));
    }

    @Test
    public void seekLandingJustBeforeTheStartKeepsTheOffer() {
        assertTrue(SkipPromptPolicy.isActive(59_500, 60_000, 90_000));
    }

    @Test
    public void showsAloneAtFirstThenOnlyWithTheControls() {
        assertTrue(SkipPromptPolicy.isVisible(0, false));
        assertFalse(SkipPromptPolicy.isVisible(SkipPromptPolicy.SOLO_MS, false));
        assertTrue(SkipPromptPolicy.isVisible(SkipPromptPolicy.SOLO_MS, true));
    }
}
