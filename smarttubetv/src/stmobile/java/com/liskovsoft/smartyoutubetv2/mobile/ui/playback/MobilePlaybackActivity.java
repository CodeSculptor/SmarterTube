package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import android.app.PictureInPictureParams;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Rational;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.ImmersiveBars;
import com.liskovsoft.smartyoutubetv2.mobile.ui.miniplayer.MiniPlayerPolicy;
import com.liskovsoft.smartyoutubetv2.mobile.ui.miniplayer.MiniPlayerState;
import com.liskovsoft.smartyoutubetv2.mobile.ui.miniplayer.MiniPlayerTasks;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobilePlayerStylePrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;

/**
 * Phone playback host for the stmobile flavor.
 *
 * Reuses the shared {@link PlaybackActivity} (the whole player — engine, controls, PIP —
 * is kept intact) and adds the phone behaviors: screen orientation by video type (Shorts lock
 * portrait, regular videos rotate freely for the upright strip layout) and touch-friendly
 * overlay handling (a tap on the faded player only reveals the controls — see
 * {@link MobilePlaybackFragment#interceptPlayerTouch}).
 *
 * Known limitation: orientation is decided when the activity is created / re-entered, so a
 * single player session that crosses a Short/regular-video boundary (e.g. autoplay) keeps
 * the first video's orientation until the activity is recreated.
 */
public class MobilePlaybackActivity extends PlaybackActivity {
    private MobilePlaybackFragment mMobileFragment;
    // Full-screen button (#46): the orientation it forced, and a sensor watch that hands rotation
    // back to the device once the phone is physically turned to match.
    private int mForcedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private OrientationEventListener mOrientationWatch;
    // Hidden system bars (#47): how long a rotation takes to settle, and how long to wait before
    // hiding bars the system has shown again (so a ROM that keeps showing them isn't a tight loop).
    private static final long ROTATION_SETTLE_MS = 600;
    private static final long REHIDE_DELAY_MS = 300;
    private final Runnable mReassertFullscreen = this::reassertFullscreen;
    private final ImmersiveBars.OverVideo mSystemBars = new ImmersiveBars.OverVideo();

    /** Set once a player has been created in this process. */
    private static boolean sCreatedInProcess;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // The app died with the player open and Android is now rebuilding it: there is no video
        // to show, so leave for Home rather than sit on a blank player. There may be saved state
        // (killed in the background) or none (force-stopped, updated or crashed, then reopened
        // from Recents). Only a recreation within a living process can restore from saved state.
        boolean canRestore = savedInstanceState != null && sCreatedInProcess;
        sCreatedInProcess = true;
        super.onCreate(savedInstanceState);

        Fragment fragment =
                getSupportFragmentManager().findFragmentByTag(getString(R.string.playback_tag));
        if (fragment instanceof MobilePlaybackFragment) {
            mMobileFragment = (MobilePlaybackFragment) fragment;
        }

        applyOrientationForCurrentVideo();
        watchSystemBars();
        registerBackCallback();

        if (!canRestore && PlaybackPresenter.instance(this).getVideo() == null) {
            finishReally();
        }
    }

    // Called by MotherActivity.onCreate between applying the TV density and inflating the player.
    @Override
    protected void initTheme() {
        super.initTheme();
        applySystemFontSize();
    }

    // The density the player runs on, kept while it is in front; 0 otherwise.
    private float mFrontDensity;
    private float mFrontScaledDensity;

    /**
     * MotherActivity puts the cached TV metrics back on every call, which would undo
     * {@link #applySystemFontSize}. Same as in MobileActivity.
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

    /**
     * The player keeps the TV-derived density, which its controls are sized for, but that also
     * sets the text scale and so drops the system font size (#161). Put the font size back.
     */
    private void applySystemFontSize() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        metrics.scaledDensity = metrics.density * getResources().getConfiguration().fontScale;
    }

    private void holdDensity() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        mFrontDensity = metrics.density;
        mFrontScaledDensity = metrics.scaledDensity;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        mSlideUpPending = intent != null && intent.getBooleanExtra(MiniPlayerTasks.EXTRA_EXPAND, false);
        applyOrientationForCurrentVideo();
    }

    /**
     * Phone Back UX (issue #23): pressing Back leaves the video for good.
     *
     * The shared {@link PlaybackActivity#finish()} keeps the player engine alive on Back when
     * background audio is on (the phone default, {@code BACKGROUND_MODE_SOUND}) and navigates to
     * the player's "parent view". That left audio playing after Back and parked a still-running
     * player activity beneath the channel page — pressing Back on the channel then revealed the
     * live player again, a channel↔player loop. Here we instead stop playback and finish the
     * player ({@link #finishReally()}), so Back drops back to the previous screen with no lingering
     * audio and nothing to loop into.
     *
     * Left to the base class:
     * - PIP (either already in PIP, or the user picked {@code BACKGROUND_MODE_PIP}) — Back should
     *   enter/keep PIP, an explicit opt-in feature, not be hijacked into a stop.
     * - Home / lock-screen background audio — that runs through onUserLeaveHint/onStop, a different
     *   path that this override doesn't touch, so listening with the screen off still works.
     */
    @Override
    public void onBackPressed() {
        handleBack("onBackPressed");
    }

    /**
     * Back can arrive two ways: the legacy {@link #onBackPressed()}, or (predictive back, target
     * SDK 33+/Android 14+) the AndroidX dispatcher, which does NOT call a subclass's
     * onBackPressed override — it runs enabled callbacks and otherwise falls back to the
     * platform's own onBackPressed. Registering a callback makes both routes share this logic.
     */
    private void registerBackCallback() {
        mBackCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBack("dispatcher");
            }
        };
        getOnBackPressedDispatcher().addCallback(this, mBackCallback);
    }

    private OnBackPressedCallback mBackCallback;

    private void handleBack(String source) {
        boolean pipMode = getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_PIP;
        boolean inPip = isInPipMode();
        if (inPip) {
            Log.d(TAG_MINI, "Back(" + source + "): already in PiP window -> base");
            // The base class must run without this callback re-entering handleBack().
            mBackCallback.setEnabled(false);
            try {
                super.onBackPressed();
            } finally {
                mBackCallback.setEnabled(true);
            }
            return;
        }

        if (mMobileFragment != null && mMobileFragment.isUprightFullscreen()) {
            mMobileFragment.setUprightFullscreen(false); // Back leaves upright full-screen first
            return;
        }

        PlaybackPresenter presenter = PlaybackPresenter.instance(this);
        Video video = presenter.getVideo();
        boolean enabled = MobilePlayerStylePrefs.isMiniPlayerEnabled(this);
        boolean hasVideo = video != null;
        boolean shorts = video != null && video.isShorts;
        boolean engine = presenter.isEngineInitialized();
        boolean minimise = MiniPlayerPolicy.shouldMinimise(enabled, hasVideo, shorts, false, engine);
        if (!minimise && pipMode && !shorts) {
            // Mini-player off (or no live engine) with Background mode = PiP: the base class
            // enters PiP on Back, as it always did.
            Log.d(TAG_MINI, "Back(" + source + "): enabled=" + enabled + " bgModePip -> base (PiP)");
            mBackCallback.setEnabled(false);
            try {
                super.onBackPressed();
            } finally {
                mBackCallback.setEnabled(true);
            }
            return;
        }
        Log.d(TAG_MINI, "Back(" + source + "): enabled=" + enabled + " hasVideo=" + hasVideo
                + " shorts=" + shorts + " engineInit=" + engine + " bgMode="
                + getPlayerData().getBackgroundMode() + " -> " + (minimise ? "minimise" : "finishReally"));
        if (minimise) {
            minimise();
            return;
        }

        finishReally();
    }

    private static final String TAG_MINI = "MiniPlayer";

    /**
     * Mini-player (#96): park this player (it stays alive in its own task, engine blocked as for
     * PiP / background audio) and bring the browse task forward as it was left. The browse
     * screens then show the bar. With no browse task listed (opened by a link) Home is started.
     */
    private void minimise() {
        if (mSlidingDown) {
            return; // a second Back during the slide
        }
        MiniPlayerState.setMinimised(true);
        // A video opened from another app's link closes back to that app. Not once the person is in Home
        // with the mini-player: closing the bar would put the whole app away.
        getViewManager().enablePlayerOnlyMode(false);
        updateAutoEnterPip(); // parked: Home must not pop it up (#160)
        if (mMobileFragment != null) {
            mMobileFragment.blockEngine(true);
        }
        getViewManager().removeTop(this);
        slideDownThen(() -> {
            Log.d(TAG_MINI, "minimise(): fragment=" + (mMobileFragment != null)
                    + " browseTask=" + MiniPlayerTasks.hasBrowseTask(this));
            MiniPlayerTasks.bringBrowseForward(this);
            suppressSystemTransition();
        });
    }

    private static final long SLIDE_MS = 220;
    private boolean mSlidingDown;
    private boolean mSlideUpPending;

    /**
     * The system task animation (a sideways slide on Samsung / WM Shell) can't be replaced by an
     * app, so the player slides itself down off screen first, and the task switch then only shows
     * the browse screen arriving (#96).
     */
    private void slideDownThen(Runnable then) {
        View decor = getWindow().getDecorView();
        int height = decor.getHeight();
        if (height <= 0 || mSlidingDown) {
            then.run();
            return;
        }
        mSlidingDown = true;
        decor.animate().cancel();
        decor.animate().translationY(height).setDuration(SLIDE_MS)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(() -> {
                    mSlidingDown = false;
                    then.run();
                }).start();
    }

    /** Play the entry slide-up once, when the bar asked to expand (see onNewIntent / onResume). */
    private void slideUpIfRequested() {
        View decor = getWindow().getDecorView();
        decor.animate().cancel();
        int height = decor.getHeight();
        if (mSlideUpPending && height > 0) {
            decor.setTranslationY(height);
            decor.animate().translationY(0).setDuration(SLIDE_MS)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        } else {
            decor.setTranslationY(0);
        }
        mSlideUpPending = false;
    }

    private void resetSlide() {
        View decor = getWindow().getDecorView();
        decor.animate().cancel();
        decor.setTranslationY(0);
        mSlidingDown = false;
    }

    @SuppressWarnings("deprecation")
    private void suppressSystemTransition() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
            } else {
                overridePendingTransition(0, 0);
            }
        } catch (RuntimeException ignored) {
            // cosmetic only
        }
    }

    @Override
    protected void onStop() {
        Log.d(TAG_MINI, "player onStop: minimised=" + MiniPlayerState.isMinimised() + " finishing="
                + isFinishing() + " engineBlocked=" + PlaybackPresenter.instance(this).isEngineBlocked()
                + " engineInit=" + PlaybackPresenter.instance(this).isEngineInitialized());
        resetSlide(); // parked / stopped: never leave the player offset
        super.onStop();
    }

    @Override
    public void finish() {
        com.liskovsoft.smartyoutubetv2.mobile.diag.DiagLog.event("player", "finish via " + com.liskovsoft.smartyoutubetv2.mobile.diag.DiagLog.callers(6));
        super.finish();
    }

    @Override
    protected void onDestroy() {
        Log.d(TAG_MINI, "player onDestroy: minimised=" + MiniPlayerState.isMinimised() + " finishing=" + isFinishing());
        super.onDestroy();
    }

    /**
     * While minimised the app is not "left" in the Home sense: skip the base class's background
     * handling, which would pin this player as the screen the app reopens to.
     */
    @Override
    public void onUserLeaveHint() {
        if (MiniPlayerState.isMinimised()) {
            return;
        }
        super.onUserLeaveHint();

        // #160: with gesture navigation (Android 12+) the system takes the app Home itself and
        // ignores the late enterPictureInPictureMode() call the base class makes here (or enters
        // PiP only after onStop), and isInPictureInPictureMode() is still false when the base
        // class decides whether to keep the engine — so it was released and playback just stopped.
        // The window itself comes from auto-enter (see updateAutoEnterPip()); here we make sure the
        // engine survives the stop that follows.
        if (wantsPipOnHome() && !isFinishing() && mMobileFragment != null) {
            mMobileFragment.blockEngine(true);
            getViewManager().blockTop(this);
        }
    }

    /** Background mode is a pop-up and the "Home" shortcut is part of the chosen trigger. */
    private boolean wantsPipOnHome() {
        return Build.VERSION.SDK_INT >= 26
                && getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_PIP
                && getGeneralData().getBackgroundPlaybackShortcut() != GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK
                && !MiniPlayerState.isMinimised();
    }

    /**
     * #160: arm (or disarm) PiP auto-enter. On Android 12+ a gesture-navigation swipe to Home
     * enters PiP only for an activity that declared auto-enter; an explicit call from
     * onUserLeaveHint is too late. Kept in step with the settings every time the player resumes.
     */
    private void updateAutoEnterPip() {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        try {
            setPictureInPictureParams(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9))
                    .setAutoEnterEnabled(wantsPipOnHome())
                    .build());
        } catch (RuntimeException e) {
            Log.w(TAG_MINI, "auto-enter PiP params rejected: " + e.getMessage());
        }
    }

    private boolean mFinishingForReal;
    private boolean mPipDismissed;

    /**
     * Closing the player (Back with the mini-player off, bar close): the base class
     * relaunches the "parent view" from this activity. This task only holds the player, so that
     * launch would land the parent inside it. When a browse task exists, suppress the launch (see
     * {@link #startActivity}) and bring that task forward instead.
     *
     * <p>Closing the pop-up window is different (#180): the person has put the app away, so nothing
     * may be launched or brought forward, with or without a browse task.
     */
    @Override
    public void finishReally() {
        com.liskovsoft.smartyoutubetv2.mobile.diag.DiagLog.event("player", "finishReally via " + com.liskovsoft.smartyoutubetv2.mobile.diag.DiagLog.callers(6));
        Log.d(TAG_MINI, "finishReally(): browseTask=" + MiniPlayerTasks.hasBrowseTask(this));
        MiniPlayerState.setMinimised(false);
        mFinishingForReal = mPipDismissed || MiniPlayerTasks.hasBrowseTask(this);
        super.finishReally();
        if (mFinishingForReal && !mPipDismissed) {
            MiniPlayerTasks.bringBrowseForward(this);
        }
    }

    @Override
    public void startActivity(Intent intent, Bundle options) {
        if (mFinishingForReal
                && (intent.getComponent() == null
                    || !MobilePlaybackActivity.class.getName().equals(intent.getComponent().getClassName()))) {
            return;
        }
        super.startActivity(intent, options);
    }

    /**
     * PIP fix (#33): don't relaunch Home when the player drops into PIP.
     *
     * The shared base launches the parent activity here. On the phone, Home
     * ({@code MobileBrowseActivity}) is {@code singleTask} and already sits at the root of this
     * task, so it is revealed automatically the moment the player pins to a PIP window. Relaunching
     * it races with that task-pinning transition and can clear the player out of the task — the
     * player is destroyed, its engine released, and the pop-up shows Home instead of the video.
     *
     * We still do the one thing {@code startParentView} does that matters here: drop the player
     * from the ViewManager stack, so returning from PIP resolves correctly.
     */
    @Override
    protected void startParentViewOnPip() {
        getViewManager().removeTop(this);
    }

    /**
     * PIP audio-leak fix: stop playback when the PIP window is dismissed (the X).
     *
     * Entering PIP calls {@code blockEngine(true)} so the ExoPlayer survives the activity being
     * stopped — that's what keeps the video playing in the pop-up ({@code maybeReleasePlayer()}
     * deliberately no-ops while the engine is blocked). But closing the PIP window does NOT finish
     * this activity: the overridden {@link PlaybackActivity#finish()} treats a blocked engine as
     * "keep playing", so the activity just parks in the stopped state ({@code onStop} runs with
     * {@code isFinishing() == false} and no {@code onDestroy}) and the blocked engine keeps
     * playing audio behind the now-closed window.
     *
     * The reliable discriminator (verified on device) is the lifecycle state when PIP mode ends:
     * dismissing the window delivers {@code onPictureInPictureModeChanged(false)} while the activity
     * is only CREATED (stopped, not returning to the foreground); expanding PIP back to fullscreen
     * delivers it at STARTED/RESUMED. So on the dismiss case we unblock the engine and finish for
     * real ({@link #finishReally()} releases the now-unblocked player and tears the activity down,
     * leaving the rest of the app where it is, in the background).
     * Screen-off / Home background audio in {@code BACKGROUND_MODE_SOUND} never enters PIP, so this
     * path doesn't touch it.
     */
    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode);

        if (!isInPictureInPictureMode
                && !getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
            if (mMobileFragment != null) {
                mMobileFragment.blockEngine(false);
            }
            mPipDismissed = true;
            // The base close pops the top of the screen stack, and the player left it on the way
            // into PiP. Put it back so the screen under it is still where the app reopens.
            getViewManager().addTop(this);
            finishReally();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Back closes an open Modern settings / More videos sheet (#46). Caught here, before the
        // player's own key handling, which would otherwise treat Back as leaving the video.
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && mMobileFragment != null
                && mMobileFragment.isModernSheetOpen()) {
            if (event.getAction() == KeyEvent.ACTION_UP) {
                mMobileFragment.closeModernSheet();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // While the overlay is faded out its buttons are still hit-testable (Leanback hides by
        // alpha, not visibility) — consume the tap so it only reveals the controls instead of
        // pressing an invisible button.
        if (mMobileFragment != null && mMobileFragment.interceptPlayerTouch(event)) {
            return true;
        }

        return super.dispatchTouchEvent(event);
    }

    /**
     * Full-screen button (#46, Modern player styles): force landscape from portrait, or portrait
     * from landscape. Once the phone is physically turned to match, rotation goes back to the
     * sensor (if auto-rotate is on), so turning the phone back later works as usual. With
     * auto-rotate off, this button is the only way into landscape, and the forced orientation stays
     * until it's pressed again.
     */
    public void toggleFullscreen() {
        boolean portrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        if (mMobileFragment != null) {
            // Vertical video: upright full-screen instead of landscape bars (and back again).
            boolean vertical = mMobileFragment.isVideoVertical();
            VerticalFullscreenPolicy.Action action = VerticalFullscreenPolicy.onFullscreenButton(portrait,
                    vertical, mMobileFragment.isUprightFullscreen());
            Log.d("VerticalFs", "fullscreen tap: " + mMobileFragment.videoSizeDebug() + " vertical=" + vertical
                    + " portrait=" + portrait + " -> " + action);
            switch (action) {
                case ENTER_PORTRAIT_FULL:
                    mMobileFragment.setUprightFullscreen(true);
                    return;
                case EXIT_PORTRAIT_FULL:
                    mMobileFragment.setUprightFullscreen(false);
                    return;
                default:
                    break;
            }
        }
        mForcedOrientation = portrait
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        setRequestedOrientation(mForcedOrientation);
        watchForMatchingOrientation();
    }

    private void watchForMatchingOrientation() {
        stopOrientationWatch();
        if (!isAutoRotateOn()) {
            return; // rotation lock: keep the forced orientation
        }
        mOrientationWatch = new OrientationEventListener(this) {
            @Override
            public void onOrientationChanged(int degrees) {
                if (degrees == ORIENTATION_UNKNOWN) {
                    return;
                }
                boolean physicalLandscape = (degrees >= 60 && degrees <= 120) || (degrees >= 240 && degrees <= 300);
                boolean physicalPortrait = degrees <= 30 || degrees >= 330;
                boolean matches = mForcedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        ? physicalLandscape : physicalPortrait;
                if (matches) {
                    releaseForcedOrientation();
                }
            }
        };
        if (mOrientationWatch.canDetectOrientation()) {
            mOrientationWatch.enable();
        } else {
            mOrientationWatch = null;
        }
    }

    private void releaseForcedOrientation() {
        stopOrientationWatch();
        mForcedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        applyOrientationForCurrentVideo();
    }

    private void stopOrientationWatch() {
        if (mOrientationWatch != null) {
            mOrientationWatch.disable();
            mOrientationWatch = null;
        }
    }

    private boolean isAutoRotateOn() {
        return Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
    }

    /**
     * Hidden system bars over the player (#47): hide them again when focus comes back (shade or a
     * dialog closed) and after a rotation, which doesn't recreate this activity. See
     * {@link ImmersiveBars}. Not a MobileActivity, so this does what MobileActivity does there.
     */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            reapplyFullscreen();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        boolean isFront = mFrontDensity != 0;
        mFrontDensity = 0; // the font size may have changed
        super.onConfigurationChanged(newConfig);
        applySystemFontSize();
        if (isFront) {
            holdDensity();
        }
        reapplyFullscreen();
        // Again once the rotation has been laid out, and once it has settled: some ROMs (MIUI, a
        // Lenovo) show the status bar again as a rotation from portrait finishes.
        View decor = getWindow().getDecorView();
        decor.removeCallbacks(mReassertFullscreen);
        decor.post(mReassertFullscreen);
        decor.postDelayed(mReassertFullscreen, ROTATION_SETTLE_MS);
    }

    /**
     * Hide the bars again whenever the system reports them showing while the player has focus
     * (#47). Focus is lost while the notification shade or another screen is open, so those are
     * left alone. Bars peeking after a swipe aren't reported, so the swipe still works.
     */
    private void watchSystemBars() {
        View decor = getWindow().getDecorView();
        decor.setOnSystemUiVisibilityChangeListener(visibility -> {
            if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0 && hasWindowFocus()) {
                decor.removeCallbacks(mReassertFullscreen);
                decor.postDelayed(mReassertFullscreen, REHIDE_DELAY_MS);
            }
        });
    }

    void reapplyFullscreen() {
        if (!isInPipMode()) {
            mSystemBars.update(this, videoFillsScreen(), false);
        }
    }

    private void reassertFullscreen() {
        if (!isInPipMode()) {
            mSystemBars.update(this, videoFillsScreen(), true);
        }
    }

    /**
     * Landscape or upright full screen: the bars hide then even with Fullscreen mode off (#148).
     * Not in split screen, where a "landscape" window can be the top half of an upright phone.
     */
    boolean videoFillsScreen() {
        if (Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode()) {
            return false;
        }
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                || (mMobileFragment != null && mMobileFragment.isUprightFullscreen());
    }

    @Override
    protected void onPause() {
        mFrontDensity = 0;
        getWindow().getDecorView().animate().cancel(); // never leave a slide running while paused
        super.onPause();
        stopOrientationWatch();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySystemFontSize(); // super has re-applied the TV density
        holdDensity();
        MiniPlayerState.setMinimised(false); // expanded (bar tap, notification, new video)
        updateAutoEnterPip();
        slideUpIfRequested();
        reapplyFullscreen();
        if (mForcedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            watchForMatchingOrientation();
        }
    }

    void applyOrientationForCurrentVideo() {
        Video video = PlaybackPresenter.instance(this).getVideo();

        if (video != null && video.isShorts) {
            // Shorts are 9:16 — lock to portrait so they fill the screen.
            stopOrientationWatch();
            mForcedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            // Regular videos rotate freely: landscape = full-screen, upright = 16:9 strip with
            // the up-next panel below (MobilePlaybackFragment.applyMobileLayout). The manifest
            // lists "orientation" in configChanges, so rotation never recreates the activity
            // (no rebuffer) — the fragment just re-applies constraints.
            // A full-screen button press (#46) keeps its forced orientation across videos.
            setRequestedOrientation(mForcedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    ? mForcedOrientation : ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
        }
    }
}
