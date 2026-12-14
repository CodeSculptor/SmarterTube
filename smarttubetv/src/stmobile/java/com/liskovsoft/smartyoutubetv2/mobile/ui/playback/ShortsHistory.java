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
    private boolean mGoingBack;

    /** The next new video is one the viewer swiped back to. */
    void markBack() {
        mGoingBack = true;
    }

    /** A Short is now current. Safe to call repeatedly for the same one. */
    void visit(String id, T item) {
        mSeen.add(id);
        int last = mIds.size() - 1;
        int index = mIds.lastIndexOf(id);

        if (index >= 0 && index == last) {
            mItems.set(index, item);
            return; // same video again, a pending swipe back is still pending
        }

        if (index >= 0) { // returned to an earlier one: forget what came after it
            mIds.subList(index + 1, mIds.size()).clear();
            mItems.subList(index + 1, mItems.size()).clear();
            mItems.set(index, item);
        } else {
            if (mGoingBack) { // went back past the start of the history
                clear();
            }
            mIds.add(id);
            mItems.add(item);
            if (mIds.size() > MAX) {
                mIds.remove(0);
                mItems.remove(0);
            }
        }

        mGoingBack = false;
    }

    /** The Short watched before the current one, or null. */
    T previous() {
        return mItems.size() < 2 ? null : mItems.get(mItems.size() - 2);
    }

    /** Whether this Short has been current at any time, even if swiped back past since. */
    boolean seen(String id) {
        return mSeen.contains(id);
    }

    void clear() {
        mIds.clear();
        mItems.clear();
        mGoingBack = false;
    }
}
