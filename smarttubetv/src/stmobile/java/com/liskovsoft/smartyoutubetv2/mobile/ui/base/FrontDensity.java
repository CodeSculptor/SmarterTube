package com.liskovsoft.smartyoutubetv2.mobile.ui.base;

import android.content.res.Resources;
import android.util.DisplayMetrics;

import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;

/**
 * Undoes the TV density that {@code MotherActivity.getResources()} writes on every call.
 *
 * Phone screens skip that step for themselves, but screens can share one set of metrics, and the
 * splash screen still does it while it closes behind them: text inflated after that lost the system
 * font size. The screen in front remembers the density it last saw and puts it back when it finds
 * exactly the TV one instead. Other changes (the system re-applying the display's own) are kept.
 */
public final class FrontDensity {
    private boolean mActive;
    private float mDensity;
    private float mScaledDensity;

    /** The screen is in front and {@code res} has the density it wants. */
    public void start(Resources res) {
        remember(res.getDisplayMetrics());
        mActive = true;
    }

    /** The screen is no longer in front, or is about to set another density. */
    public void stop() {
        mActive = false;
    }

    public boolean isActive() {
        return mActive;
    }

    public Resources keep(Resources res) {
        if (mActive) {
            DisplayMetrics dm = res.getDisplayMetrics();
            DisplayMetrics tv = MotherActivity.getCachedDisplayMetrics();
            if (tv != null && dm.density == tv.density && dm.scaledDensity == tv.scaledDensity) {
                dm.density = mDensity;
                dm.scaledDensity = mScaledDensity;
            } else {
                remember(dm);
            }
        }
        return res;
    }

    private void remember(DisplayMetrics dm) {
        mDensity = dm.density;
        mScaledDensity = dm.scaledDensity;
    }
}
