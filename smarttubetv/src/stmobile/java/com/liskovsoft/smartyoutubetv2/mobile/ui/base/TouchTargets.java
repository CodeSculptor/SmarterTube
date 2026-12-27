package com.liskovsoft.smartyoutubetv2.mobile.ui.base;

import android.graphics.Rect;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

/** Widens the touch area of a control that is drawn smaller than 48dp. */
public final class TouchTargets {
    private TouchTargets() {
    }

    /**
     * Makes {@code first} (joined with {@code second}, its neighbour in the same control) tappable
     * over at least 48x48dp of {@code parent}. A null {@code second} removes the area.
     */
    public static void expand(ViewGroup parent, View first, @Nullable View second) {
        if (second == null) {
            parent.setTouchDelegate(null);
            return;
        }
        parent.post(() -> {
            Rect area = new Rect();
            first.getDrawingRect(area);
            parent.offsetDescendantRectToMyCoords(first, area);
            Rect other = new Rect();
            second.getDrawingRect(other);
            parent.offsetDescendantRectToMyCoords(second, other);
            area.union(other);
            int min = Math.round(48 * parent.getResources().getDisplayMetrics().density);
            area.inset(-Math.max(0, (min - area.width()) / 2), -Math.max(0, (min - area.height()) / 2));
            parent.setTouchDelegate(new TouchDelegate(area, first));
        });
    }
}
