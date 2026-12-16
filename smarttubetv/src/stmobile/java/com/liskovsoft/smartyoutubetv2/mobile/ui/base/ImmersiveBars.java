package com.liskovsoft.smartyoutubetv2.mobile.ui.base;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

/**
 * Keeps upstream's Fullscreen mode (bars hidden) in force on phone screens (#47).
 *
 * Upstream hides the status and navigation bars once, from MotherActivity.onResume. On a Redmi 9
 * (MIUI, Android 11) the bars came back over the landscape player and stayed, and the first tap
 * on a newly opened Settings screen did nothing (it only brought the bars back). Nothing hid
 * them again: rotation doesn't recreate the player (configChanges), and closing the notification
 * shade or a dialog returns focus without a resume.
 *
 * So the bars are hidden again on resume, whenever the window gets focus back, and after the
 * player rotates. The swipe-to-peek behaviour is set before hiding (upstream sets it after), so a
 * tap on the screen is never read as "show the bars".
 *
 * Upstream also asks for the cutout area by editing the window attributes in place, which only
 * reaches the window manager when something else updates the window; it is pushed explicitly
 * here so a hidden status bar doesn't leave an empty strip under the notch.
 *
 * The player also hides the bars while its video fills the screen with Fullscreen mode off
 * (#148); see {@link OverVideo}, which puts the window back as it was afterwards.
 */
public final class ImmersiveBars {
    private ImmersiveBars() {
    }

    public static void apply(Activity activity) {
        if (!isEnabled(activity)) {
            return;
        }

        hide(activity);
    }

    private static void hide(Activity activity) {
        // Upstream's own flags (and the legacy sticky-immersive path below API 30).
        Helpers.makeActivityFullscreen2(activity);

        if (Build.VERSION.SDK_INT < 30) {
            return;
        }

        Window window = activity.getWindow();
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());

        // Same condition as upstream's (API 30+ with a cutout).
        if (activity.getDisplay() != null && activity.getDisplay().getCutout() != null) {
            WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attrs);
        }
    }

    /**
     * Like {@link #apply}, for when the system has shown the bars again by itself (#47: on a Redmi
     * with MIUI and a Lenovo the status bar came back after the player rotated from portrait).
     *
     * Android skips a hide that doesn't change what the app asked for, and the app still "asks"
     * for hidden bars, so a plain re-hide does nothing there. On API 30+ the bars that really show
     * are asked for and then hidden again, which is a new request. Below API 30 the system clears
     * our flags when it shows the bars, so {@link #apply} already sends a change.
     */
    public static void reassert(Activity activity) {
        if (!isEnabled(activity)) {
            return;
        }

        apply(activity);
        rehideShowingBars(activity);
    }

    private static void rehideShowingBars(Activity activity) {
        if (Build.VERSION.SDK_INT < 30) {
            return;
        }

        Window window = activity.getWindow();
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(window.getDecorView());
        if (insets == null) {
            return;
        }

        // Bars peeking after a swipe don't count as visible here, so this doesn't fight a swipe.
        int showing = 0;
        if (insets.isVisible(WindowInsetsCompat.Type.statusBars())) {
            showing |= WindowInsetsCompat.Type.statusBars();
        }
        if (insets.isVisible(WindowInsetsCompat.Type.navigationBars())) {
            showing |= WindowInsetsCompat.Type.navigationBars();
        }
        if (showing == 0) {
            return;
        }

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.show(showing);
        controller.hide(showing);
    }

    private static boolean isEnabled(Activity activity) {
        return activity != null && !activity.isFinishing()
                && GeneralData.instance(activity).isFullscreenModeEnabled();
    }

    /**
     * The player's bars (#148): with Fullscreen mode on they are always hidden; with it off they
     * are hidden only while the video fills the screen, and come back afterwards.
     */
    public static final class OverVideo {
        private static final int TRANSLUCENT_BARS = WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION;

        // The window as it was before the bars were hidden for the video.
        private boolean mHidden;
        private int mSystemUiVisibility;
        private int mTranslucentFlags;
        private int mCutoutMode;

        /**
         * @param videoFillsScreen landscape or upright full screen
         * @param reassert the system may have shown the bars again by itself, see {@link #reassert}
         */
        public void update(Activity activity, boolean videoFillsScreen, boolean reassert) {
            if (activity == null || activity.isFinishing()) {
                return;
            }

            if (isEnabled(activity)) {
                if (reassert) {
                    ImmersiveBars.reassert(activity);
                } else {
                    apply(activity);
                }
            } else if (videoFillsScreen) {
                hideForVideo(activity);
                if (reassert) {
                    rehideShowingBars(activity);
                }
            } else if (mHidden) {
                restore(activity);
            }
        }

        private void hideForVideo(Activity activity) {
            Window window = activity.getWindow();

            if (!mHidden) {
                mHidden = true;
                mSystemUiVisibility = window.getDecorView().getSystemUiVisibility();
                mTranslucentFlags = window.getAttributes().flags & TRANSLUCENT_BARS;
                if (Build.VERSION.SDK_INT >= 28) {
                    mCutoutMode = window.getAttributes().layoutInDisplayCutoutMode;
                }
            }

            // Not upstream's hide here: Fullscreen mode off puts fitsSystemWindows on the views,
            // and translucent bars (from its theme, or upstream's flags) or LAYOUT_STABLE report
            // hidden bars as showing, which pads the video by the size of the missing bars.
            window.clearFlags(TRANSLUCENT_BARS);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

            if (Build.VERSION.SDK_INT >= 30) {
                WindowCompat.setDecorFitsSystemWindows(window, false);
                WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
                controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsetsCompat.Type.systemBars());

                WindowManager.LayoutParams attrs = window.getAttributes();
                attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(attrs);
            }
        }

        private void restore(Activity activity) {
            mHidden = false;
            Window window = activity.getWindow();
            View decor = window.getDecorView();

            window.setFlags(mTranslucentFlags, TRANSLUCENT_BARS);
            decor.setSystemUiVisibility(mSystemUiVisibility);

            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams attrs = window.getAttributes();
                attrs.layoutInDisplayCutoutMode = mCutoutMode;
                window.setAttributes(attrs);
            }

            if (Build.VERSION.SDK_INT >= 30) {
                WindowCompat.setDecorFitsSystemWindows(window, true);
                WindowCompat.getInsetsController(window, decor).show(WindowInsetsCompat.Type.systemBars());
            }

            ViewCompat.requestApplyInsets(decor);
        }
    }
}
