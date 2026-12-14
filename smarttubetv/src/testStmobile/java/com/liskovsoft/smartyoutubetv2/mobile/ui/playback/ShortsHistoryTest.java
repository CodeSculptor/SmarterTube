package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

public class ShortsHistoryTest {
    private final ShortsHistory<String> mHistory = new ShortsHistory<>();

    private void visit(String id) {
        mHistory.visit(id, id);
    }

    private void back() {
        String target = mHistory.previous();
        mHistory.markBack();
        visit(target);
    }

    @Test
    public void nothingBeforeTheFirstShort() {
        assertNull(mHistory.previous());
        visit("a");
        visit("a");
        assertNull(mHistory.previous());
    }

    @Test
    public void swipingBackWalksTheWatchedShorts() {
        visit("a");
        visit("b");
        visit("c");
        back();
        assertEquals("a", mHistory.previous());
        back();
        assertNull(mHistory.previous());
        assertTrue(mHistory.seen("b")); // so the queue can't offer it as "previous"
        assertFalse(mHistory.seen("z"));
    }

    @Test
    public void goingBackPastTheStartDoesNotPingPong() {
        visit("b");
        mHistory.markBack();
        visit("b"); // repeated setVideo for the current one keeps the swipe pending
        visit("a");
        assertNull(mHistory.previous());
    }

    @Test
    public void forwardAgainAfterBack() {
        visit("a");
        visit("b");
        back();
        visit("c");
        assertEquals("a", mHistory.previous());
    }
}
