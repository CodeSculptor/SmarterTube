package com.liskovsoft.smartyoutubetv2.mobile.ui.main;

import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.os.Bundle;

import com.liskovsoft.smartyoutubetv2.common.app.views.AddDeviceView;
import com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView;
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ChannelUploadsView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ChannelView;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.views.SearchView;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;
import com.liskovsoft.smartyoutubetv2.common.app.views.SplashView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.app.views.WebBrowserView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.GeneralSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.ShareSheet;
import com.liskovsoft.smartyoutubetv2.mobile.ui.browse.MobileBrowseActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.channel.MobileChannelActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.channeluploads.MobileChannelUploadsActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.dialogs.MobileAppDialogActivity;
import com.liskovsoft.smartyoutubetv2.mobile.notifications.NotificationPollWorker;
import com.liskovsoft.smartyoutubetv2.mobile.stats.StatsReporter;
import com.liskovsoft.smartyoutubetv2.mobile.update.ApkInstaller;
import com.liskovsoft.smartyoutubetv2.mobile.ui.playback.MobilePlaybackActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileNotificationPrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobilePlayerStylePrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileThemePrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.search.MobileSearchActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.signin.MobileSignInActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.adddevice.AddDeviceActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.main.MainApplication;
import com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.webbrowser.WebBrowserActivity;

/**
 * Application class for the phone (stmobile) flavor.
 *
 * Overrides view routing so the phone build uses its own native portrait screens
 * ({@link MobileBrowseActivity}, {@link MobileSearchActivity}, ...) instead of the TV
 * Leanback ones. The remaining screens are reused from the TV code unchanged (later
 * phases will replace them in turn).
 */
public class MobileApplication extends MainApplication {
    /**
     * Re-applies the notifications-section default whenever the active account changes.
     *
     * The sidebar is per-account state ({@code AppPrefs.getSidebarData} is profile-keyed), and
     * SidebarService reloads it on every account switch — so a one-shot enable would only ever
     * reach the account active at boot. This listener fires after SidebarService has reloaded the
     * new account's sidebar (plain listeners run after it), re-adding the section for that account.
     * {@code enableSection} is idempotent, so this never duplicates. Held as a field because
     * AppPrefs keeps listeners in a WeakHashSet and would otherwise let it be collected.
     */
    private final AppPrefs.ProfileChangeListener mEnableNotificationsSection = () -> {
        SidebarService.instance(this).enableSection(MediaGroup.TYPE_NOTIFICATIONS, true);
        // Account switched: forget the previous account's seen uploads so the new account
        // seeds fresh (no cross-account false alerts) and re-evaluate the poll schedule.
        MobileNotificationPrefs.clearSeenIds(this);
        NotificationPollWorker.schedule(this);
    };

    private java.lang.ref.WeakReference<Activity> mForeground;
    private boolean mForegroundStopped;
    private boolean mSplashActive;
    private int mHomeTaskId = -1;

    @Override
    public void onCreate() {
        // Apply the persisted Theme choice (System / Light / Dark) before any activity
        // is created so the first frame uses the correct values/ vs values-night/ tokens
        // - avoids a recreate-flicker on cold start.
        MobileThemePrefs.apply(this);
        // YouTube's notifications inbox endpoint is dead (HTTP 400 -> "Can't load content"), so the
        // Notifications tab shows the uploads the upload-notifications poll has picked up instead.
        // Set before super.onCreate() so it's in place before BrowsePresenter is ever created.
        BrowsePresenter.sNotificationsSource = () -> MobileNotificationPrefs.getHistory(this);
        // Save crashes locally for the opt-in crash reports. Installed BEFORE super.onCreate() so
        // upstream's handler (MainApplication.setupGlobalExceptionHandler) wraps this one and the
        // exceptions it deliberately swallows are never recorded as crashes.
        StatsReporter.installCrashHandler(this);
        com.liskovsoft.smartyoutubetv2.mobile.diag.DiagLog.install(this);
        super.onCreate();

        // Opt-in anonymous usage heartbeat: at most once a day, whenever any screen starts.
        // No-op unless the user opted in (see StatsReporter).
        registerActivityLifecycleCallbacks(new ActivityStartedCallback() {
            @Override
            public void onActivityStarted(Activity activity) {
                StatsReporter.onForeground(activity);
            }
        });

        // Open the installer once an update downloaded in the app is ready.
        ApkInstaller.register(this);

        // Mini-player (#96): the player lives in its own task, so every screen it opens (dialogs,
        // channel, search) must start from the foreground activity to join that task. Track the
        // last resumed activity for ViewManager; shared code stays on its old path without this.
        registerActivityLifecycleCallbacks(new ActivityStartedCallback() {
            @Override
            public void onActivityStarted(Activity activity) {}

            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                if (activity instanceof SplashActivity) {
                    mSplashActive = true;
                } else if (activity instanceof MobileBrowseActivity) {
                    mHomeTaskId = activity.getTaskId();
                }
            }

            @Override
            public void onActivityResumed(Activity activity) {
                mForeground = new java.lang.ref.WeakReference<>(activity);
                mForegroundStopped = false;
            }

            @Override
            public void onActivityStopped(Activity activity) {
                if (mForeground != null && mForeground.get() == activity) {
                    mForegroundStopped = true;
                }
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
                if (activity instanceof SplashActivity) {
                    mSplashActive = false;
                }
                if (mForeground != null && mForeground.get() == activity) {
                    mForeground = null;
                }
            }
        });
        // Share opens the system share sheet, with its Copy button (#176). Upstream's TV chooser is
        // built around opening the link instead; that stays available as an extra entry.
        Utils.setShareIntentFactory(ShareSheet::create);

        ViewManager.instance(this).setForegroundActivityProvider(() -> {
            Activity a = mForeground != null ? mForeground.get() : null;
            if (a == null || a.isFinishing()) {
                return null;
            }
            // #120: relaunching from the launcher while the app sits in the background makes
            // SplashActivity start the default view from this stale, stopped activity. The system
            // refuses to bring a task to the front when the launching task isn't focused (seen on
            // Android 7/8), so the splash just falls back to the previous app. For the Home task,
            // skip the stale source: ViewManager then uses its NEW_TASK path, which brings the
            // existing task forward. A parked player's task keeps the source launch, because a
            // NEW_TASK launch of a screen opened over the player would not join that task.
            if (mForegroundStopped && mSplashActive && a.getTaskId() == mHomeTaskId) {
                return null;
            }
            return a;
        });

        // Always surface the YouTube notifications inbox as a phone nav-drawer tab, for every
        // account. The section is fully wired upstream but hidden by default
        // (SidebarService.initPinnedItems). Enable it for the account active now and re-enable on
        // every account switch via the listener below. stmobile-only — shared common code is
        // untouched, so the fork stays upstream-mergeable.
        SidebarService.instance(this).enableSection(MediaGroup.TYPE_NOTIFICATIONS, true);
        AppPrefs.instance(this).addListener(mEnableNotificationsSection);

        // Start (or, if the toggle is off, ensure-cancelled) the upload-notifications poll.
        // schedule() self-gates on MobileNotificationPrefs.isEnabled(); the worker no-ops when
        // signed out, so this is safe to call unconditionally on every cold start.
        NotificationPollWorker.schedule(this);

        // Must run before the *Once() defaults below: it tells a fresh install from an existing
        // one by whether those one-time flags have been written yet.
        choosePlayerStyleOnce();
        hideScreenDimmingButtonOnce();
        keepVideoSizeUnderDialogsOnce();
        defaultBackgroundPlaybackOnce();
        leaveScreenTimeoutToPhoneOnce();

        // Ticking a context-menu item in Settings > General just enables it (in its default slot)
        // instead of popping a "Position of …" picker after every tick — a TV-remote flow that
        // reads as broken on a touchscreen. Reordering stays under "Context menu sorting".
        GeneralSettingsPresenter.sAskMenuItemPosition = false;
    }

    /**
     * Default phones to background audio playback. Upstream defaults to BACKGROUND_MODE_DEFAULT,
     * which releases the player when the screen turns off — so locking the phone stops playback
     * and no lockscreen media controls appear. Phone users expect audio to keep playing, so we set
     * BACKGROUND_MODE_SOUND once. Done once so a user who deliberately changes it keeps their
     * choice. stmobile-only; shared common code is untouched, keeping the fork upstream-mergeable.
     */
    private void defaultBackgroundPlaybackOnce() {
        SharedPreferences prefs = getSharedPreferences("mobile_player_prefs", MODE_PRIVATE);
        if (!prefs.getBoolean("background_sound_defaulted", false)) {
            PlayerData.instance(this).setBackgroundMode(PlayerConstants.BACKGROUND_MODE_SOUND);
            prefs.edit().putBoolean("background_sound_defaulted", true).apply();
        }
    }

    /**
     * Leave dimming and sleeping to the phone (#145). Upstream's TV defaults draw a black overlay
     * over the app after a minute idle, which "Disable screensaver" doesn't affect, while that box
     * (ticked by default) keeps the screen awake for as long as the app is open. Turn both off:
     * the phone's own screen timeout then applies, and playing video still keeps the screen on.
     * A dimming timeout the user picked themselves is left alone. Done once so later choices stick.
     * stmobile-only; shared common code is untouched, keeping the fork upstream-mergeable.
     */
    private void leaveScreenTimeoutToPhoneOnce() {
        SharedPreferences prefs = getSharedPreferences("mobile_player_prefs", MODE_PRIVATE);
        if (!prefs.getBoolean("screen_timeout_defaulted", false)) {
            GeneralData generalData = GeneralData.instance(this);
            if (generalData.getScreensaverTimeoutMs() == 60 * 1_000) { // upstream's default
                generalData.setScreensaverTimeoutMs(GeneralData.SCREENSAVER_TIMEOUT_NEVER);
            }
            generalData.setScreensaverDisabled(false);
            prefs.edit().putBoolean("screen_timeout_defaulted", true).apply();
        }
    }

    /**
     * Hide the Screen Dimming player button on phones. It blacks the screen for audio-only /
     * battery saving with a TV remote, but on a phone it reads as a broken control (it just turns
     * the screen black) — and you can simply lock the phone instead. Done once so a user who
     * deliberately re-enables it in player settings keeps it. stmobile-only; shared common code
     * (the button is added by the TV {@code VideoPlayerGlue}) is untouched, keeping the fork
     * upstream-mergeable.
     */
    private void hideScreenDimmingButtonOnce() {
        SharedPreferences prefs = getSharedPreferences("mobile_player_prefs", MODE_PRIVATE);
        if (!prefs.getBoolean("screen_dimming_hidden", false)) {
            PlayerTweaksData.instance(this).setPlayerButtonDisabled(PlayerTweaksData.PLAYER_BUTTON_SCREEN_DIMMING);
            prefs.edit().putBoolean("screen_dimming_hidden", true).apply();
        }
    }

    /**
     * Pick the default phone player style once (#46). Fresh installs get the Modern style (phone-style
     * controls familiar to phone users); existing users keep the Classic SmartTube-style controls
     * they already know. An existing install is recognised by the one-time flags earlier versions
     * wrote to "mobile_player_prefs". The choice is stored, so later launches never change it.
     */
    private void choosePlayerStyleOnce() {
        if (MobilePlayerStylePrefs.isSet(this)) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences("mobile_player_prefs", MODE_PRIVATE);
        boolean existingInstall = prefs.contains("background_sound_defaulted")
                || prefs.contains("screen_dimming_hidden");
        MobilePlayerStylePrefs.setStyle(this, existingInstall
                ? MobilePlayerStylePrefs.Style.CLASSIC
                : MobilePlayerStylePrefs.Style.MODERN);
    }

    /**
     * Stop the player shrinking behind settings dialogs (#29). Upstream's "resize video to fit
     * dialog" zooms the video to ~63% and pins it to the left so a TV side-panel dialog doesn't
     * cover it; phone dialogs are bottom sheets or full screen, so in landscape it just leaves a
     * small video in the corner (#29), and in the portrait player opening Comments shrank the video
     * to the top-left with black space around it (#115). Turning on "Don't resize video to fit
     * dialog" skips it. Re-applied on every launch: the old one-shot flag left the zoom on for
     * anyone whose tweaks were reset/restored afterwards. stmobile-only; shared common code is
     * untouched, keeping the fork upstream-mergeable.
     */
    private void keepVideoSizeUnderDialogsOnce() {
        PlayerTweaksData tweaks = PlayerTweaksData.instance(this);
        if (!tweaks.isDontResizeVideoToFitDialogEnabled()) {
            tweaks.setDontResizeVideoToFitDialogEnabled(true);
        }
        getSharedPreferences("mobile_player_prefs", MODE_PRIVATE).edit()
                .putBoolean("dialog_resize_disabled", true).apply();
    }

    @Override
    protected void setupViewManager() {
        ViewManager viewManager = ViewManager.instance(this);

        viewManager.setRoot(MobileBrowseActivity.class);
        viewManager.register(SplashView.class, SplashActivity.class); // root activity, no parent
        viewManager.register(BrowseView.class, MobileBrowseActivity.class); // phone Home
        viewManager.register(PlaybackView.class, MobilePlaybackActivity.class, MobileBrowseActivity.class);
        viewManager.register(AppDialogView.class, MobileAppDialogActivity.class, MobilePlaybackActivity.class);
        viewManager.register(SearchView.class, MobileSearchActivity.class, MobileBrowseActivity.class);
        viewManager.register(SignInView.class, MobileSignInActivity.class, MobileBrowseActivity.class);
        viewManager.register(AddDeviceView.class, AddDeviceActivity.class, MobileBrowseActivity.class);
        viewManager.register(ChannelView.class, MobileChannelActivity.class, MobileBrowseActivity.class);
        viewManager.register(ChannelUploadsView.class, MobileChannelUploadsActivity.class, MobileBrowseActivity.class);
        viewManager.register(WebBrowserView.class, WebBrowserActivity.class, MobileBrowseActivity.class);
    }

    /** Lifecycle callbacks with empty defaults, so callers override only what they need. */
    private abstract static class ActivityStartedCallback implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
        @Override public void onActivityResumed(Activity activity) {}
        @Override public void onActivityPaused(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
        @Override public void onActivityDestroyed(Activity activity) {}
    }
}
