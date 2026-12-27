package com.liskovsoft.smartyoutubetv2.common.app.models.data;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;

/**
 * Splitting a tile's second title into channel, views and date.
 */
public class VideoAuthorTest {
    // As the home feed pads its items apart when signed out
    private static final String PAD = "  \u00A0  ";

    private static void assertSplit(String secondTitle, String... expected) {
        assertArrayEquals(expected, Video.splitSecondTitle(secondTitle));
    }

    @Test
    public void nbspInsideViewCountDoesNotSplit() {
        // Russian writes "11M" as two words joined by a non-breaking space
        assertSplit("Quantum Makers" + PAD + "11\u00A0\u043c\u043b\u043d" + PAD + "9 \u0434\u043d.",
                "Quantum Makers", "11\u00A0\u043c\u043b\u043d", "9 \u0434\u043d.");
    }

    @Test
    public void paddedEnglishTile() {
        assertSplit("Beta Squad" + PAD + "2.8M" + PAD + "1d ago", "Beta Squad", "2.8M", "1d ago");
    }

    @Test
    public void leadingDirectionMarksGiveNoEmptyItem() {
        assertSplit("\u200F\u202BName" + PAD + "1d", "Name", "1d");
    }

    @Test
    public void bulletedSubtitle() {
        assertSplit("Name \u2022 11\u00A0K", "Name ", " 11\u00A0K");
    }
}
