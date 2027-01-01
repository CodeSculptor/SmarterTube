package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PillPlacementTest {
    @Test
    public void sitsOnTopOfTheControlRow() {
        assertEquals(426, PillPlacement.bottomMargin(810, 384, 146, 335));
    }

    @Test
    public void usesTheFallbackWhenTheRowIsOutsideThePlayer() {
        assertEquals(335, PillPlacement.bottomMargin(810, 900, 146, 335));
        assertEquals(335, PillPlacement.bottomMargin(810, 0, 146, 335));
    }

    @Test
    public void neverLeavesTheVideo() {
        assertEquals(664, PillPlacement.bottomMargin(810, 60, 146, 335));
        assertEquals(0, PillPlacement.bottomMargin(100, 50, 146, 335));
    }
}
