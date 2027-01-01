package com.liskovsoft.smartyoutubetv2.mobile.ui.base;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.mobile.ui.miniplayer.MiniPlayerBar;

import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileThemePrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;

/**
 * Base for phone (stmobile) activities.
 *
 * Applies the AppCompat phone theme instead of MotherActivity's Leanback TV theme, and
 * restores the device's true display density (MotherActivity scales density for 10-foot
 * TV layouts, which makes everything tiny on a phone).
 *
 * Also forces the activity's {@link Configuration} uiMode bits to match the in-app
 * Theme pref. MotherActivity extends {@link androidx.fragment.app.FragmentActivity}
 * (not AppCompatActivity), so {@code AppCompatDelegate.setDefaultNightMode} does NOT
 * automatically drive uiMode/recreate here - we have to do it ourselves via
 * {@link #attachBaseContext}. SYSTEM leaves the inherited uiMode untouched (so the
 * system Settings -> Display -> Dark mode toggle still drives the app), LIGHT/DARK
 * force the corresponding bit.
 */
public abstract class MobileActivity extends MotherActivity {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(applyThemeOverride(newBase));
    }

    // The density this screen runs on, kept while it is in front; 0 otherwise.
    private float mFrontDensity;
    private float mFrontScaledDensity;

    /**
     * MotherActivity puts the cached TV density back on every call, which would undo
     * {@link #restoreRealDensity}, so that step is skipped here. Screens can share one set of
     * metrics, and the splash screen still does it while it closes behind us, so the screen in
     * front puts its own density back. Only that one: two live screens would fight over it.
     */
    @Override
    public Resources getResources() {
        Context base = getBaseContext();
        if (base == null) {
            return super.getResources();
        }
        Resources res = base.getResources();
        if (mFrontDensity != 0) {
            DisplayMetrics dm = res.getDisplayMetrics();
            if (dm.density != mFrontDensity || dm.scaledDensity != mFrontScaledDensity) {
                dm.density = mFrontDensity;
                dm.scaledDensity = mFrontScaledDensity;
            }
        }
        return res;
    }

    private Context applyThemeOverride(Context base) {
        if (base == null) {
            return null;
        }
        MobileThemePrefs.Mode mode = MobileThemePrefs.getMode(base);
        boolean pureBlack = MobileThemePrefs.isPureBlack(base);
        if (mode == MobileThemePrefs.Mode.SYSTEM && !pureBlack) {
            return base; // Inherit whatever uiMode the system gave us.
        }
        Configuration overrideConfig = new Configuration();
        if (pureBlack) {
            // Selects values-round-night (true-black colours). `round` is otherwise unused on
            // phones/tablets, and that directory only matches together with the night bit.
            // Clear the round bits first: a phone reports ROUND_NO, and NO|YES matches nothing.
            overrideConfig.screenLayout = (base.getResources().getConfiguration().screenLayout
                    & ~Configuration.SCREENLAYOUT_ROUND_MASK) | Configuration.SCREENLAYOUT_ROUND_YES;
        }
        if (mode == MobileThemePrefs.Mode.SYSTEM) {
            return base.createConfigurationContext(overrideConfig);
        }
        // setTo(empty) would clobber locale/density - createConfigurationContext merges
        // an empty config with the base, so we only set the bits we want to change.
        int nightBit = (mode == MobileThemePrefs.Mode.DARK)
                ? Configuration.UI_MODE_NIGHT_YES
                : Configuration.UI_MODE_NIGHT_NO;
        // Preserve non-night uiMode bits (e.g. UI_MODE_TYPE_NORMAL) from base.
        int baseUiMode = base.getResources().getConfiguration().uiMode
                & ~Configuration.UI_MODE_NIGHT_MASK;
        overrideConfig.uiMode = baseUiMode | nightBit;
        return base.createConfigurationContext(overrideConfig);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        restoreRealDensity();
        allowLandscapeOnTablets();
    }

    private MiniPlayerBar mMiniPlayerBar;

    /** Whether this screen shows the mini-player bar (#96) while a video is minimised. */
    protected boolean hostsMiniPlayer() {
        return false;
    }

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        if (hostsMiniPlayer()) {
            mMiniPlayerBar = MiniPlayerBar.attach(this);
        }
        // After the subclass's setContentView. A no-op unless the OS draws us edge-to-edge (#37).
        if (appliesSystemBarInsets()) {
            SystemBarInsets.apply(this, staysAboveKeyboard());
        }
    }

    /** Whether the content shrinks to stay above the on-screen keyboard. */
    protected boolean staysAboveKeyboard() {
        return false;
    }

    /** Whether {@link SystemBarInsets} pads this activity's content clear of the system bars. */
    protected boolean appliesSystemBarInsets() {
        return true;
    }

    /**
     * The content activities (browse/search/channel/sign-in) are locked to portrait in
     * the manifest - the right default on a phone. On a tablet (smallestWidth >= 600dp)
     * we want them to rotate so the {@code values-sw600dp-land} resources (4-column grids)
     * can apply. A runtime {@code setRequestedOrientation} overrides the manifest lock.
     *
     * Guarded on the activity actually being portrait-locked, so activities that opt into
     * {@code screenOrientation="behind"} (the settings dialog, playback) keep their own
     * orientation behaviour untouched.
     */
    private void allowLandscapeOnTablets() {
        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        if (isTablet && getRequestedOrientation() == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        restoreRealDensity();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        mFrontDensity = dm.density;
        mFrontScaledDensity = dm.scaledDensity;
        if (mMiniPlayerBar != null) {
            mMiniPlayerBar.onResume();
        }
        ImmersiveBars.apply(this); // #47: upstream's hide, with the swipe behaviour set first
        applyBarIconColors();
        // Register in the ViewManager activity stack (the TV LeanbackActivity does the same).
        // Without this the stack only tracks TV/Leanback activities, so the player's
        // startParentView() can't see a phone screen as its caller and falls back to Home.
        if (registersInViewStack()) {
            getViewManager().addTop(this);
        }
    }

    @Override
    protected void onPause() {
        mFrontDensity = 0;
        if (mMiniPlayerBar != null) {
            mMiniPlayerBar.onPause();
        }
        super.onPause();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // MotherActivity has just put the TV density back, which drops the system font size and
        // display size from every view inflated from now on. On a tablet that happens at start-up
        // too, as the portrait-locked screens turn to landscape (#161).
        boolean isFront = mFrontDensity != 0;
        mFrontDensity = 0; // may have changed
        restoreRealDensity();
        if (isFront) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            mFrontScaledDensity = dm.scaledDensity;
            mFrontDensity = dm.density;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // #47: the bars can come back while we're covered (shade, dialogs); hide them again.
        if (hasFocus) {
            ImmersiveBars.apply(this);
            applyBarIconColors();
        }
    }

    /**
     * Dark status and navigation bar icons on the light theme: nothing else asks for them, so
     * the default white icons vanished into the white background with Fullscreen mode off.
     */
    private void applyBarIconColors() {
        boolean light = hasThemedBarBackground()
                && (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        != Configuration.UI_MODE_NIGHT_YES
                && !GeneralData.instance(this).isFullscreenModeEnabled();
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(light);
        controller.setAppearanceLightNavigationBars(light);
    }

    /** False for screens whose system bars sit over video, which keeps the white icons. */
    protected boolean hasThemedBarBackground() {
        return true;
    }

    /**
     * Whether this activity is a navigation destination that belongs in the ViewManager's
     * activity stack. Transient overlays (the settings dialog) return {@code false}: adding them
     * makes them a Back target, so pressing Back on the player would relaunch the just-closed
     * dialog — the player's {@code finishReally() → startParentView()} walks this very stack and
     * would pop to the dialog sitting just under it. Mirrors TV, where AppDialogActivity extends
     * MotherActivity (no addTop), not LeanbackActivity.
     */
    protected boolean registersInViewStack() {
        return true;
    }

    @Override
    protected void initTheme() {
        setTheme(R.style.Theme_SmarterTube_Mobile);
    }

    protected void restoreRealDensity() {
        DisplayMetrics real = Resources.getSystem().getDisplayMetrics();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float scale = tabletUiScale();
        dm.density = real.density * scale;
        dm.scaledDensity = real.scaledDensity * scale;
        dm.densityDpi = Math.round(real.densityDpi * scale);
        // MotherActivity's cached TV metrics also carry the window size from app start, so a screen
        // built after a rotation sized its cards for the old orientation.
        DisplayMetrics window = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(window);
        dm.widthPixels = window.widthPixels;
        dm.heightPixels = window.heightPixels;
    }

    /**
     * The "UI size" setting, applied to the phone screens on tablets (#161): upstream only feeds
     * it into the TV density, which {@link #restoreRealDensity} throws away, so the setting did
     * nothing here. Enlarge only: values below 1 would take buttons under the minimum touch size.
     */
    private float tabletUiScale() {
        if (Resources.getSystem().getConfiguration().smallestScreenWidthDp < 600) {
            return 1f;
        }
        return Math.max(1f, MainUIData.instance(this).getUIScale());
    }
}
