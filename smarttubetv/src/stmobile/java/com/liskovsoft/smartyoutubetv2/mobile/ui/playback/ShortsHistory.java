package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Shorts watched in this player, oldest first, so that swiping back always returns to the one
 * seen before. The feed group and the playback queue don't always know it.
 */
final class ShortsHistory<T> {
    private static final int MAX = 100;

    private final List<String> mIds = new ArrayList<>();
    private final List<T> mItems = new ArrayList<>();
    private final Set<String> mSeen = new HashSet<>();
    private int mCursor = -1;
    private boolean mGoingBack;

    /** The next new video is one the viewer swiped back to. */
    void markBack() {
        mGoingBack = true;
    }

    /** A Short is now current. Safe to call repeatedly for the same one. */
    void visit(String id, T item) {
        mSeen.add(id);
        int index = mIds.lastIndexOf(id);

        if (index >= 0 && index == mCursor) {
            mItems.set(index, item);
            return; // same video again, a pending swipe back is still pending
        }

        if (index >= 0) { // returned to a watched one: the ones after it stay as the way forward (#158)
            mItems.set(index, item);
            mCursor = index;
        } else {
            if (mGoingBack) { // went back past the start of the history
                clear();
            }
            // A new Short after swiping back replaces the way forward.
            if (mCursor + 1 < mIds.size()) {
                mIds.subList(mCursor + 1, mIds.size()).clear();
                mItems.subList(mCursor + 1, mItems.size()).clear();
            }
            mIds.add(id);
            mItems.add(item);
            if (mIds.size() > MAX) {
                mIds.remove(0);
                mItems.remove(0);
            }
            mCursor = mIds.size() - 1;
        }

        mGoingBack = false;
    }

    /** The Short watched before the current one, or null. */
    T previous() {
        return mCursor < 1 ? null : mItems.get(mCursor - 1);
    }

    /**
     * The Short the viewer swiped back from, or null. Swiping forward again must return to it: the
     * feed's own idea of "next" is gone once the previous Short has been stripped of its links.
     */
    T next() {
        return mCursor < 0 || mCursor + 1 >= mItems.size() ? null : mItems.get(mCursor + 1);
    }

    /** Whether this Short has been current at any time, even if swiped back past since. */
    boolean seen(String id) {
        return mSeen.contains(id);
    }

    void clear() {
        mIds.clear();
        mItems.clear();
        mCursor = -1;
        mGoingBack = false;
    }
}
