package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import android.app.Activity;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * Keeps the Skip and Go live pills off the Classic controls. Those change size with the screen, the
 * orientation and the player's state, so the pills follow the real control row, not a fixed distance.
 */
final class PillPlacement {
    private PillPlacement() {
    }

    /** Bottom margin (px, within the player) that puts the pill just above the Classic control row. */
    static int aboveClassicControls(Activity activity, View pill, int fallback) {
        View player = activity.findViewById(R.id.playback_controls_fragment);
        View row = player != null ? player.findViewById(R.id.transport_row) : null;
        if (row == null || row.getHeight() == 0) {
            return fallback; // not laid out yet; the pills re-apply their margin while shown
        }
        // Layout position: ignores the slide/fade of the controls, so the pill doesn't move with them.
        Rect bounds = new Rect(0, 0, row.getWidth(), row.getHeight());
        ((ViewGroup) player).offsetDescendantRectToMyCoords(row, bounds);
        return bottomMargin(player.getHeight(), bounds.top, pill.getHeight(), fallback);
    }

    static int bottomMargin(int playerHeight, int rowTop, int pillHeight, int fallback) {
        int margin = rowTop > 0 && rowTop < playerHeight ? playerHeight - rowTop : fallback;
        return Math.max(0, Math.min(margin, playerHeight - pillHeight)); // never off the video
    }
}
