package com.liskovsoft.smartyoutubetv2.mobile.cast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** Run with: gradlew :smarttubetv:testStmobileDebugUnitTest */
public class CastPlaybackTest {

    private static LoungeProtocol.Event event(String json) {
        List<LoungeProtocol.Event> events = new LoungeProtocol.EventStreamParser().feed("[[1," + json + "]]\n");
        return events.get(0);
    }

    @Test
    public void nowPlayingSetsVideoPositionAndState() {
        CastPlayback p = new CastPlayback();
        assertTrue(p.apply(event("[\"nowPlaying\",{\"videoId\":\"abc\",\"currentTime\":\"10\",\"duration\":\"200\",\"state\":\"1\"}]"), 1_000));
        assertEquals("abc", p.videoId);
        assertEquals(10_000, p.positionMs);
        assertEquals(200_000, p.durationMs);
        assertTrue(p.isPlaying());
    }

    @Test
    public void positionAdvancesOnlyWhilePlayingAndClampsToDuration() {
        CastPlayback p = new CastPlayback();
        p.apply(event("[\"onStateChange\",{\"currentTime\":\"10\",\"duration\":\"12\",\"state\":\"1\"}]"), 1_000);
        assertEquals(10_500, p.positionAt(1_500));
        assertEquals(12_000, p.positionAt(60_000));

        p.apply(event("[\"onStateChange\",{\"currentTime\":\"10\",\"duration\":\"12\",\"state\":\"2\"}]"), 2_000);
        assertEquals(10_000, p.positionAt(9_000));
    }

    @Test
    public void volumeEventUpdatesVolumeOnly() {
        CastPlayback p = new CastPlayback();
        assertTrue(p.apply(event("[\"onVolumeChanged\",{\"volume\":\"42\",\"muted\":\"false\"}]"), 0));
        assertEquals(42, p.volume);
        assertEquals(-1, p.positionMs);
    }

    @Test
    public void unrelatedEventsAreIgnored() {
        CastPlayback p = new CastPlayback();
        assertFalse(p.apply(event("[\"noop\"]"), 0));
        assertFalse(p.apply(event("[\"loungeStatus\",{\"devices\":\"[]\"}]"), 0));
        assertFalse(p.apply(event("[\"onVolumeChanged\",{\"volume\":\"x\"}]"), 0));
    }

    @Test
    public void unknownPositionStaysUnknown() {
        assertEquals(-1, new CastPlayback().positionAt(5_000));
    }

    @Test
    public void optimisticPauseFreezesPosition() {
        CastPlayback p = new CastPlayback();
        p.reset("abc", 5_000, 0);
        p.assume(LoungeProtocol.STATE_PAUSED, p.positionAt(3_000), 3_000);
        assertEquals(8_000, p.positionAt(60_000));
    }
}
