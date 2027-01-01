package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import android.view.accessibility.AccessibilityManager;
import android.os.Bundle;
import com.google.android.exoplayer2.source.MediaSource;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.ChatController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
import com.liskovsoft.smartyoutubetv2.common.app.views.LocalPlayer;
import com.liskovsoft.smartyoutubetv2.mobile.offline.OfflinePlayback;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build.VERSION;
import android.os.Build.VERSION_CODES;
import android.os.Handler;
import android.support.v4.media.session.MediaSessionCompat;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.NotificationState;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.ErrorFixerController;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.SkipPromptHost;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.PlaylistState;
import com.liskovsoft.smartyoutubetv2.mobile.cast.CastPicker;
import com.liskovsoft.smartyoutubetv2.mobile.notifications.MediaNotificationService;
import com.liskovsoft.smartyoutubetv2.mobile.ui.miniplayer.MiniPlayerState;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.CutoutGuard;
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.TextLinks;
import com.liskovsoft.smartyoutubetv2.mobile.ui.browse.MobileSettingsActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobilePlayerStylePrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.other.VideoPlayerGlue;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.disposables.Disposable;

/**
 * Phone player fragment: adds the upright/portrait layout on top of the shared
 * {@link PlaybackFragment}. Swapped in via the stmobile override of {@code fragment_playback.xml}
 * (the activity looks the fragment up by tag and only checks {@code instanceof PlaybackFragment},
 * so the TV code is untouched).
 *
 * In portrait with a regular (non-Shorts) video the player is constrained to a 16:9 strip at the
 * top and a below-video panel (title + description + channel/stats + up-next) fills the rest; in
 * landscape, for Shorts, and in PiP the player stays full-screen exactly like the TV build. While
 * in the strip the control rows are trimmed to the core actions ({@link
 * VideoPlayerGlue#setCompactControls}) — the full set returns in landscape. The up-next list
 * mirrors the same {@link VideoGroup}s the Leanback suggestions rows receive, and a row tap goes
 * through the standard {@link PlaybackPresenter#onSuggestionItemClicked(Video)} path.
 */
public class MobilePlaybackFragment extends PlaybackFragment implements LocalPlayer, SkipPromptHost {
    private ConstraintLayout mRoot;
    private LinearLayout mPanel;
    private TextView mTitleView;
    private TextView mExpandView;
    private TextView mDescriptionView;
    private TextView mInfoView;
    private ImageView mBellBtn;
    private LinearLayout mLinkCards;
    private String mLinkCardsKey;
    private Disposable mLinkCardsAction;
    /** Exact view count + absolute upload date, fetched with the avatar metadata (expanded view). */
    private String mExactViews;
    private String mUploadDate;
    private TextView mChannelView;
    private TextView mSubsView;
    private TextView mViewsView;
    private RecyclerView mUpNextList;
    private UpNextRowAdapter mUpNextAdapter;
    private boolean mStripMode;
    // Vertical-video upright full-screen (VerticalFullscreenPolicy): portrait without the strip.
    private boolean mUprightFullscreen;
    private int mVideoWidth;
    private int mVideoHeight;
    private int mLastFormatW;
    private int mLastFormatH;
    /** Applied layout: 0 = full-screen, 1 = regular 16:9 strip, 2 = Shorts 9:16 strip. */
    private int mLayoutState;
    /** Shorts strip sized from the available height and centred (wide portrait screens, #30). */
    private boolean mShortsFit;
    private String mLastVideoId;
    private VideoPlayerGlue mLastGlue;
    private boolean mLastCompact;

    // Shorts-specific chrome (action rail + back button + info bar below video).
    private View mShortsActionRail;
    private ImageButton mShortsBackBtn;
    private LinearLayout mShortsInfoBar;
    private TextView mShortsTitleView;
    private TextView mShortsChannelView;
    // Portrait meta-block like/dislike buttons (TextViews showing thumb + count) and channel avatar.
    private TextView mPortraitLikeBtn;
    private TextView mPortraitDislikeBtn;
    private TextView mPortraitSubscribeBtn;
    private ImageView mPortraitAvatarView;
    // Independent metadata fetch for the avatar — must NOT use the shared
    // MediaServiceManager singleton, whose single disposable is constantly disposed by the
    // player's own metadata loads (which would cancel our avatar request before it resolves).
    private Disposable mAvatarAction;
    private String mAvatarVideoId;

    // Action rail buttons — resolved lazily from within the included layout.
    private ImageView mShortsLikeBtn;
    private TextView mShortsLikeCount;
    private ImageView mShortsDislikeBtn;
    private ImageView mShortsCommentsBtn;
    private TextView mShortsCommentsCount;
    private ImageView mShortsChannelBtn;

    // Centred play/pause indicator (Shorts only — visual only, not a button).
    private ImageView mShortsPlayPauseBtn;

    // Bottom navigation bar and "You" profile sheet (Shorts only).
    private View mShortsNavBar;
    private View mShortsProfileScrim;
    private LinearLayout mShortsProfileSheet;

    // "Save to playlist" panel (Shorts only).
    private View mShortsPlaylistScrim;
    private LinearLayout mShortsPlaylistSheet;
    private ScrollView mShortsPlaylistScroll;
    private LinearLayout mShortsPlaylistList;
    private TextView mShortsPlaylistEmpty;
    private Disposable mPlaylistsAction;
    private String mPlaylistsVideoId;

    // Full-page swipe pager: all views that translate together as one Shorts page.
    // Nav bar is intentionally excluded — it stays fixed at the bottom like YT Shorts.
    private View[] mVideoPageViews;
    // Filmstrip posters: full-screen thumbnails of the prev/next Short, parked one screen above
    // / below and slid in with the drag so the adjacent video is visible while scrolling.
    private ImageView mShortsNextPoster;
    private ImageView mShortsPrevPoster;
    // +1 = swipe-up / next, -1 = swipe-down / prev, 0 = no pending animation.
    private int mLastSwipeDirection;
    private final ShortsHistory<Video> mShortsHistory = new ShortsHistory<>();

    // Raw touch drag tracking for the Shorts pager (ACTION_DOWN/MOVE/UP in interceptPlayerTouch).
    private float   mSwipeRawStartY;
    private float   mSwipeRawStartX;
    private long    mTouchDownTime;
    // Double-tap to like: a single tap waits one double-tap window for a second tap before it
    // toggles pause. mLastShortsTapTime also chains further quick taps into more hearts.
    private long    mLastShortsTapTime;
    private final Runnable mPendingShortsTap = () -> {
        onShortsTap();
        revealShortsChrome();
    };
    private boolean mShortsSwipeDragging;
    private int     mDragThresholdPx; // initialised to 15dp in initShortsViews
    // Non-Shorts: the current gesture started on empty video while the controls were showing.
    private boolean mOverlayTapCandidate;

    // While committing a swipe, the incoming poster stays on screen covering the (loading) surface
    // until the new video is actually rendering — eliminates the black flash. A timeout is the
    // safety net in case the play signal never arrives (e.g. unplayable video).
    private boolean mAwaitingShortsFrame;
    private boolean mAwaitingShortsLoop;  // true while covering a PLAYBACK_MODE_ONE loop-restart
    private String  mSwipeFromVideoId;
    private static final int SHORTS_FRAME_POLL_MS = 50;
    private static final int SHORTS_FRAME_TIMEOUT_MS = 2500;
    // Tint applied to the rail like/dislike icon when active (YouTube blue).
    /** Room kept above the nav bar for the Shorts seek bar (and its thumb). */
    private static final int SHORTS_SEEK_BAR_CLEARANCE_DP = 14;
    private static final int SHORTS_ACTIVE_TINT = 0xFF3EA6FF;
    // Height kept below a fitted Shorts strip for the info bar (padding + 2-line title + channel).
    private static final int SHORTS_INFO_BAR_RESERVE_DP = 112;

    // Held so we can re-send the lockscreen notification when the video changes.
    private MediaSessionCompat.Token mSessionToken;

    // Auto-hide for the Shorts overlay chrome (rail + back button).
    private final Handler mChromeHandler = new Handler();

    // Player style (#46): Classic / Modern / Tap to pause, re-read on every resume.
    private MobilePlayerStylePrefs.Style mStyle = MobilePlayerStylePrefs.Style.CLASSIC;
    private MobilePlayerStylePrefs.Style mLastStyle;
    // Phone-style controls for the Modern and Tap to pause styles.
    private ModernPlayerChrome mModernChrome;
    private GoLiveButton mGoLive; // #151
    private SkipPrompt mSkipPrompt; // #188
    private View mSettingsBtn;
    private View mFullscreenBtn;
    private boolean mResumeAfterSettings;
    // Tap to pause: our own tap detector while the controls are hidden (single tap = play/pause,
    // double tap = seek), replacing upstream's tickle-on-touch-down there.
    private GestureDetector mTapDetector;
    // Lets our own "resume → hide the controls" through the paused-controls hold in hideControlsOverlay.
    private boolean mForceHideControls;
    // Swipe gestures in the landscape player (#48): volume right, brightness left.
    private SwipeGestures mSwipe;
    private boolean mSwipeEnabled;
    // Controls showing (Modern styles): this touch may still become the swipe down that leaves full screen (#178).
    private boolean mExitSwipeCandidate;
    private boolean mHoldSpeedEnabled = true;
    private HoldSpeed mHoldSpeed;
    // Pinch to zoom in the landscape player (#85): fit <-> fill via the player's resize mode.
    private PinchZoom mPinch;
    // Set once a pinch changed the resize mode, so leaving the landscape player puts the saved one back.
    // Set while SwipeGestures replays a held touch through the normal path, so it isn't re-captured.
    private boolean mReplayingTouch;
    // Display-cutout bands that cover the ends of an edge (#47, see CutoutGuard).
    private androidx.core.graphics.Insets mCutoutBands = androidx.core.graphics.Insets.NONE;
    private int mStatusBarTop;
    // Hides the Shorts chrome (action rail + back button + seek bar). Only ever scheduled when
    // the auto-hide setting is on, so firing always means "hide now".
    private final Runnable mHideShortsChr = () -> setShortsChrome(false);

    /**
     * Suggestion groups in arrival order. In strip mode the Leanback suggestion rows are kept out
     * of the rows adapter entirely (they render inside the 16:9 strip and their cards remain
     * hit-testable under the video), so this cache replays them into the rows when the player
     * returns to full-screen.
     */
    private final List<VideoGroup> mSuggestionGroups = new ArrayList<>();

    /** Resumes from the same position when the network returns after a drop. See NetworkResumeHelper. */
    private final NetworkResumeHelper mNetworkResume = new NetworkResumeHelper(new NetworkResumeHelper.Host() {
        @Override public Context getContext() { return MobilePlaybackFragment.this.getContext(); }
        @Override public boolean isEngineActive() { return isEngineInitialized() && !isPlayingLocal(); }
        @Override public boolean getPlayWhenReady() { return isEngineInitialized() && MobilePlaybackFragment.this.getPlayWhenReady(); }
        @Override public boolean isPlaying() { return isEngineInitialized() && MobilePlaybackFragment.this.isPlaying(); }
        @Override public boolean isErrorSkipped() { return ErrorFixerController.isErrorSkippedOffline(); }
        @Override public void pause() { MobilePlaybackFragment.this.setPlayWhenReady(false); }
        @Override public void restartEngine() { MobilePlaybackFragment.this.restartEngine(); }
        @Override public void showHint(int stringResId) {
            Context ctx = MobilePlaybackFragment.this.getContext();
            if (ctx != null) MessageHelpers.showMessage(ctx, ctx.getString(stringResId));
        }
    });

    @Override
    public void onStart() {
        super.onStart();
        mNetworkResume.start();
    }

    @Override
    public void setPlayWhenReady(boolean play) {
        if (play) {
            mNetworkResume.onPlayRequested(); // offline hint / revive a player that died offline
        }
        super.setPlayWhenReady(play);
    }

    @Override
    public void onDestroy() {
        // Not onStop: background audio / mini-player must keep recovering while stopped.
        mNetworkResume.stop();
        super.onDestroy();
    }

    @Override
    public void onResume() {
        super.onResume();
        // PiP across lock/unlock (#69): the shared onResume clears the engine block, but unlocking
        // the phone resumes this fragment while the PiP window is still up, so the next lock's
        // onStop released the player and the video stopped. Keep the block while in PiP;
        // onPIPChanged drops it when the window expands back to the app.
        if (isInPIPMode()) {
            blockEngine(true);
        }
        // Returning from another screen (e.g. the channel page opened from a Short) can leave the
        // Leanback overlay re-shown and the chrome stale. Invalidate the cached layout state so
        // applyMobileLayout does a full re-apply (ratio + control/decor visibility + chrome)
        // instead of early-returning because the state looks unchanged.
        mLayoutState = -1;
        // The player style may have changed in Settings while we were away (#46).
        mStyle = MobilePlayerStylePrefs.getStyle(requireContext());
        mSwipeEnabled = MobilePlayerStylePrefs.isSwipeGesturesEnabled(requireContext());
        mHoldSpeedEnabled = MobilePlayerStylePrefs.isHoldSpeedEnabled(requireContext());
        applyMobileLayout();
        if (mModernChrome != null) mModernChrome.start();
        if (mGoLive != null) mGoLive.start();
        if (mSkipPrompt != null) mSkipPrompt.start();
        updateSettingsButton();
        if (mResumeAfterSettings) {
            // Back from the Settings screen that openAppSettings() paused us for.
            mResumeAfterSettings = false;
            setPlayWhenReady(true);
        }
    }

    /**
     * Pause, open the app's Settings screen over the player, and resume when the user comes back
     * (onResume). Entry points: the Modern gear sheet, the Classic portrait panel's gear, and the
     * Shorts "You" sheet.
     */
    void openAppSettings() {
        mResumeAfterSettings = getPlayWhenReady();
        setPlayWhenReady(false);
        MobileSettingsActivity.start(requireActivity(), true);
    }

    /**
     * "Play on TV": send the current video and position to a SmartTube TV, then pause here (only once the
     * TV has it, so a failed connect leaves this player running). Already casting: reopens the remote screen.
     */
    void playOnTv() {
        Video video = getVideo();
        if (video == null || video.videoId == null) {
            return;
        }
        long position = getPositionMs();
        CastPicker.show(requireActivity(), video.videoId, video.getTitle(), position, () -> setPlayWhenReady(false));
    }

    /** Classic has no gear sheet, so its portrait panel carries the Settings shortcut. */
    private void updateSettingsButton() {
        if (mSettingsBtn != null) {
            mSettingsBtn.setVisibility(mStyle.isModern() ? View.GONE : View.VISIBLE);
        }
        if (mFullscreenBtn != null) {
            mFullscreenBtn.setVisibility(mStyle.isModern() ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    protected void onMediaSessionCreated(MediaSessionCompat session) {
        mSessionToken = session != null ? session.getSessionToken() : null;
        Context ctx = getContext();
        if (ctx == null) return;
        if (session != null) {
            // Tapping the notification (or the lockscreen / carousel player) reopens the player.
            session.setSessionActivity(MediaNotificationService.createActivityIntent(ctx));
            MediaNotificationService.start(ctx, mSessionToken);
        } else {
            // Session released: drop the notification rather than leave a dead, control-less card.
            MediaNotificationService.stop(ctx);
        }
    }

    /** Mini-player (#96): log engine blocking so a failed minimise can be read from logcat. */
    @Override
    public void blockEngine(boolean block) {
        super.blockEngine(block);
        android.util.Log.d("MiniPlayer", "blockEngine(" + block + ") minimised="
                + MiniPlayerState.isMinimised());
    }

    /**
     * Mini-player (#96): never release the engine while the player is minimised, whatever the
     * block flag says (the flag is cleared by several unrelated resume paths).
     */
    @Override
    public void maybeReleasePlayer() {
        boolean minimised = MiniPlayerState.isMinimised();
        android.util.Log.d("MiniPlayer", "maybeReleasePlayer(): minimised=" + minimised
                + " blocked=" + isEngineBlocked() + (minimised ? " -> kept" : ""));
        if (minimised) {
            return;
        }
        super.maybeReleasePlayer();
    }

    @Override
    public void onPause() {
        super.onPause();
        mChromeHandler.removeCallbacks(mHideShortsChr);
        mChromeHandler.removeCallbacks(mPendingShortsTap);
        mChromeHandler.removeCallbacks(mShortsFramePoll);
        mChromeHandler.removeCallbacks(mShortsFrameTimeout);
        mChromeHandler.removeCallbacks(mShortsLoopPoll);
        mChromeHandler.removeCallbacks(mShortsLoopTimeout);
        if (mModernChrome != null) mModernChrome.stop();
        if (mGoLive != null) mGoLive.stop();
        if (mSkipPrompt != null) mSkipPrompt.stop();
        if (mHoldSpeed != null) mHoldSpeed.release();
        mAwaitingShortsFrame = false;
        mAwaitingShortsLoop = false;
    }

    // ---- Live chat (read-only) -------------------------------------------------------------

    private final MobileLiveChat mLiveChat = new MobileLiveChat();
    /** Survives the fragment being destroyed by the mini-player, so the chat can be re-attached. */
    private static ChatReceiver sLiveChatReceiver;
    private boolean mLiveChatEntry;

    /** ChatController hands us the chat feed; the phone shows it in its own panel, not the TV overlay. */
    @Override
    public void setChatReceiver(ChatReceiver chatReceiver) {
        sLiveChatReceiver = chatReceiver;
        initPanelViews();
        mLiveChat.bind(getActivity());
        mLiveChat.setReceiver(chatReceiver);
        updateLiveChatEntryLabel();
        applyMobileLayout();
    }

    @Override
    public void onDestroyView() {
        mLiveChat.release();
        // Keep the receiver while the view is merely recreated or minimised: ChatController keeps
        // feeding it and never re-sends it. Drop it only when the player is really being left.
        Activity activity = getActivity();
        if (!MiniPlayerState.isMinimised() && (activity == null || activity.isFinishing())) {
            sLiveChatReceiver = null;
        }
        super.onDestroyView();
    }

    /** Where the chat shows for the current layout; called from applyMobileLayout. */
    private void applyLiveChatLayout(boolean portraitPanel, boolean strip, boolean inPip, boolean hasVideo) {
        mLiveChat.bind(getActivity());
        if (!mLiveChat.isActive() && sLiveChatReceiver != null && !MiniPlayerState.isMinimised()) {
            mLiveChat.setReceiver(sLiveChatReceiver); // re-expanded from the mini-player
        }
        mLiveChat.layout(portraitPanel, hasVideo && !strip && !inPip,
                inPip || MiniPlayerState.isMinimised());
    }

    /** Live streams with chat turn the Comments card into a chat toggle; no chat + live = hide it. */
    private void updateLiveChatEntry(MediaItemMetadata metadata) {
        Activity activity = getActivity();
        View card = activity != null ? activity.findViewById(R.id.mobile_video_comments_card) : null;
        TextView title = activity != null ? activity.findViewById(R.id.mobile_video_comments_title) : null;
        if (card == null || title == null) {
            return;
        }
        boolean hasChat = metadata != null && metadata.getLiveChatKey() != null;
        mLiveChatEntry = hasChat;
        title.setText(hasChat ? R.string.mobile_player_live_chat : R.string.mobile_player_comments);
        card.setVisibility(metadata != null && metadata.isLive() && !hasChat ? View.GONE : View.VISIBLE);
        updateLiveChatEntryLabel();
    }

    private void updateLiveChatEntryLabel() {
        Activity activity = getActivity();
        TextView arrow = activity != null ? activity.findViewById(R.id.mobile_video_comments_arrow) : null;
        if (arrow != null) {
            arrow.setText(!mLiveChatEntry ? "›" : getString(mLiveChat.isActive()
                    ? R.string.mobile_live_chat_hide : R.string.mobile_live_chat_show));
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyMobileLayout();
    }

    /**
     * The feed's Shorts badge is only a hint: YouTube also tags landscape clips as Shorts. The
     * portrait-locked 9:16 Shorts layout crops those and puts the nav bar over the picture, so once
     * the real frame size is known a landscape "Short" is demoted to a regular video.
     */
    @Override
    protected void onVideoSizeChanged(int width, int height) {
        super.onVideoSizeChanged(width, height);
        mVideoWidth = width;
        mVideoHeight = height;
        if (mUprightFullscreen && !isVideoVertical()) {
            setUprightFullscreen(false);
        }

        Video video = PlaybackPresenter.instance(getContext()).getVideo();
        if (video != null && video.isShorts && width > height) {
            video.isShorts = false;
            Activity activity = getActivity();
            if (activity instanceof MobilePlaybackActivity) {
                ((MobilePlaybackActivity) activity).applyOrientationForCurrentVideo();
            }
            applyMobileLayout();
        }
    }

    /**
     * The forced aspect ratio is sticky: VideoLoaderController only refreshes it for DASH formats,
     * so a Short that arrives after a landscape video (or one that loads without DASH formats)
     * kept the previous 16:9 and was stretched into a wide strip in the middle of the Shorts
     * layout. A Short always follows its own frame size (ratio 0 = use the decoded size), whatever
     * the user's global aspect-ratio setting says.
     */
    @Override
    public void setAspectRatio(float ratio) {
        Video video = PlaybackPresenter.instance(getContext()).getVideo();
        super.setAspectRatio(video != null && video.isShorts ? PlayerData.ASPECT_RATIO_DEFAULT : ratio);
    }

    @Override
    public void onPIPChanged(boolean isInPIP) {
        super.onPIPChanged(isInPIP);
        // Expanded back to the app (at least STARTED; a dismissed window arrives while only
        // CREATED and MobilePlaybackActivity finishes the player): drop the PiP block (#69).
        if (!isInPIP && getActivity() != null && getActivity().getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            blockEngine(false);
        }
        applyMobileLayout();
    }

    public boolean isVideoVertical() {
        int fw = 0;
        int fh = 0;
        try {
            // On-demand size from the player's selected format: unlike the cached callback size,
            // a setVideo()/glue-rebuild ordering can't wipe it.
            FormatItem format = getVideoFormat();
            if (format != null) {
                fw = format.getWidth();
                fh = format.getHeight();
            }
        } catch (RuntimeException ignored) {
            // engine not ready: fall back to the callback size
        }
        mLastFormatW = fw;
        mLastFormatH = fh;
        return VerticalFullscreenPolicy.isVertical(fw, fh, mVideoWidth, mVideoHeight);
    }

    /** For the fullscreen-tap debug log. */
    public String videoSizeDebug() {
        return "format=" + mLastFormatW + "x" + mLastFormatH + " callback=" + mVideoWidth + "x" + mVideoHeight;
    }

    public boolean isUprightFullscreen() {
        return mUprightFullscreen;
    }

    public void setUprightFullscreen(boolean on) {
        if (mUprightFullscreen != on) {
            mUprightFullscreen = on;
            applyMobileLayout();
        }
    }

    @Override
    public void setVideo(Video video) {
        super.setVideo(video);
        OfflinePlayback.removeArtwork(this, video);
        mVideoWidth = 0; // new video: size unknown until its first frame size arrives
        mVideoHeight = 0;
        mUprightFullscreen = false;

        // Drop the aspect ratio left over from the previous video (see setAspectRatio): a Short
        // follows its own frame size, a regular video goes back to the user's setting.
        if (video != null && getView() != null) {
            super.setAspectRatio(video.isShorts ? PlayerData.ASPECT_RATIO_DEFAULT
                    : PlayerData.instance(getContext()).getAspectRatio());
        }

        if (video != null) {
            if (video.isShorts && video.videoId != null) {
                mShortsHistory.visit(video.videoId, video);
            } else {
                mShortsHistory.clear();
            }
        }

        if (initPanelViews()) {
            bindHeader(video);
        }
        applyMobileLayout();

        // Keep the lockscreen notification header in sync with the current video.
        // The MediaSession persists across video changes, so onMediaSessionCreated isn't
        // re-fired — re-send it here so MediaNotificationService rebuilds from the
        // new PlaybackPresenter.getVideo() value.
        if (mSessionToken != null && video != null) {
            Context ctx = getContext();
            if (ctx != null) {
                MediaNotificationService.start(ctx, mSessionToken);
            }
        }

        // Committed Short arrived: the exit animation parked the incoming poster at screen-centre
        // showing this video's thumbnail. Snap the live surface back to centre *underneath* the
        // poster and keep the poster up — it covers the load until the video actually renders
        // (see awaitShortsFrame), so there's no black flash.
        if (mLayoutState == 2 && mLastSwipeDirection != 0) {
            resetPageViewsToZero();
            ImageView keep = mLastSwipeDirection > 0 ? mShortsNextPoster : mShortsPrevPoster;
            ImageView drop = mLastSwipeDirection > 0 ? mShortsPrevPoster : mShortsNextPoster;
            if (drop != null) {
                drop.animate().cancel();
                drop.setVisibility(View.INVISIBLE);
                drop.setImageDrawable(null);
            }
            if (keep != null) {
                keep.animate().cancel();
                keep.setTranslationY(0); // hold centred, covering the loading surface
            }
            mLastSwipeDirection = 0;
        }
    }

    // ---- Saved (offline) videos ------------------------------------------------------------

    @Override
    public boolean openLocal(Video video) {
        Context context = getContext();
        MediaSource source = context != null ? OfflinePlayback.source(context, video.videoId) : null;
        if (source == null) {
            return false;
        }
        openLocalSource(source);
        if (mModernChrome != null) mModernChrome.loadStoryboard(null, 0);
        showProgressBar(false);
        clearSuggestions();
        // The previous video's comments and chat would otherwise stay attached to this one
        PlaybackPresenter presenter = PlaybackPresenter.instance(context);
        CommentsController comments = presenter.getController(CommentsController.class);
        if (comments != null) comments.onMetadata(null);
        ChatController chat = presenter.getController(ChatController.class);
        if (chat != null) chat.onMetadata(null);
        updateLiveChatEntry(null);
        applyLocalPanel(true); // the line above brings the comments card back
        // Lift the cover over the last video's frame (the online loader does this after it opens)
        showBackground(null);
        OfflinePlayback.showArtwork(this, video.videoId);
        return true;
    }

    @Override
    public void onLocalError() {
        showProgressBar(false);
        showOverlay(true);
        Context context = getContext();
        if (context != null) {
            MessageHelpers.showLongMessage(context, context.getString(R.string.mobile_offline_damaged));
        }
    }

    private boolean isPlayingLocal() {
        Video video = getVideo();
        return video != null && video.isLocal;
    }

    /** Actions under the video that need the network are hidden for a saved copy. */
    private void applyLocalPanel(boolean local) {
        Activity activity = getActivity();
        if (activity == null) return;
        int visibility = local ? View.GONE : View.VISIBLE;
        for (int id : new int[]{R.id.mobile_video_like_btn, R.id.mobile_video_dislike_btn,
                R.id.mobile_video_subscribe_btn, R.id.mobile_video_save_btn,
                R.id.mobile_video_queue_btn, R.id.mobile_video_comments_card}) {
            View view = activity.findViewById(id);
            if (view != null) view.setVisibility(visibility);
        }
    }

    private void bindHeader(Video video) {
        if (video == null) {
            return;
        }
        applyLocalPanel(video.isLocal);

        // New video: start with the description collapsed (but don't collapse on the periodic
        // metadata refreshes of the same video).
        if (!TextUtils.equals(mLastVideoId, video.videoId)) {
            mLastVideoId = video.videoId;
            mExactViews = null;
            mUploadDate = null;
            setDescriptionExpanded(false);
            updateLiveChatEntry(null);
            loadAvatar(video);
        }

        mTitleView.setText(video.getTitleFull() != null ? video.getTitleFull() : "");
        if (mModernChrome != null) mModernChrome.bindVideo(video);
        mDescriptionView.setText(TextLinks.linkify(requireContext(), video.description,
                ms -> setPositionMs(ms)));
        mExpandView.setVisibility(TextUtils.isEmpty(video.description) ? View.GONE : View.VISIBLE);
        refreshInfoLine(video);
        updateBellButton(video);
        loadLinkCards(video);

        mChannelView.setText(video.getAuthor() != null ? video.getAuthor() : "");
        mSubsView.setText(video.subscriberCount != null ? video.subscriberCount : "");
        mViewsView.setText(extractViews(video));
        // The stats line under the title carries views now (YouTube parity).
        mViewsView.setVisibility(View.GONE);
        if (mPortraitLikeBtn != null) {
            mPortraitLikeBtn.setText(video.likeCount != null
                    ? Helpers.THUMB_UP + " " + video.likeCount : Helpers.THUMB_UP);
            mPortraitLikeBtn.setContentDescription(video.likeCount != null
                    ? getString(R.string.mobile_a11y_like_count, video.likeCount)
                    : getString(R.string.mobile_player_like));
        }
        if (mPortraitDislikeBtn != null) {
            mPortraitDislikeBtn.setText(video.dislikeCount != null
                    ? Helpers.THUMB_DOWN + " " + video.dislikeCount : Helpers.THUMB_DOWN);
            mPortraitDislikeBtn.setContentDescription(video.dislikeCount != null
                    ? getString(R.string.mobile_a11y_dislike_count, video.dislikeCount)
                    : getString(R.string.mobile_player_dislike));
        }

        bindShortsChrome(video);
    }

    /**
     * Fetch the channel avatar for the portrait meta block. Uses an independent subscription on the
     * media service so it survives the player's own constant metadata loads (the shared
     * {@link MediaServiceManager} singleton disposes its single in-flight request on every call).
     */
    private void loadAvatar(Video video) {
        if (video == null || video.videoId == null) {
            return;
        }

        // Clear the stale portrait avatar while the new one loads. The Shorts rail channel button
        // keeps its default icon until the avatar arrives (it's always a visible action button).
        if (mPortraitAvatarView != null) mPortraitAvatarView.setVisibility(View.GONE);
        if (mShortsChannelBtn != null) mShortsChannelBtn.setImageResource(R.drawable.ic_shorts_channel);
        mAvatarVideoId = video.videoId;
        RxHelper.disposeActions(mAvatarAction);
        if (video.isLocal) {
            return;
        }

        MediaItemService itemService = YouTubeServiceManager.instance().getMediaItemService();
        if (itemService == null) {
            return;
        }

        final String fetchId = video.videoId;
        mAvatarAction = RxHelper.execute(
                video.mediaItem != null
                        ? itemService.getMetadataObserve(video.mediaItem)
                        : itemService.getMetadataObserve(video.videoId, video.getPlaylistId(),
                                video.playlistIndex, video.playlistParams),
                (MediaItemMetadata metadata) -> {
                    if (!isAdded() || !TextUtils.equals(fetchId, mAvatarVideoId)) return;
                    if (metadata != null) {
                        updateLiveChatEntry(metadata);
                        mExactViews = metadata.getViewCount();
                        mUploadDate = metadata.getPublishedDate();
                        refreshInfoLine(PlaybackPresenter.instance(getContext()).getVideo());
                    }
                    String url = metadata != null ? metadata.getAuthorImageUrl() : null;
                    if (url == null || url.isEmpty()) return;
                    if (mPortraitAvatarView != null) {
                        Glide.with(MobilePlaybackFragment.this).load(url).circleCrop()
                                .into(mPortraitAvatarView);
                        mPortraitAvatarView.setVisibility(View.VISIBLE);
                    }
                    if (mShortsChannelBtn != null) {
                        // The Shorts rail channel button doubles as the channel avatar.
                        Glide.with(MobilePlaybackFragment.this).load(url).circleCrop()
                                .into(mShortsChannelBtn);
                    }
                },
                error -> {});
    }

    private void bindShortsChrome(Video video) {
        if (mShortsTitleView != null) {
            mShortsTitleView.setText(video.getTitleFull() != null ? video.getTitleFull() : "");
        }
        if (mShortsChannelView != null) {
            mShortsChannelView.setText(video.getAuthor() != null ? video.getAuthor() : "");
        }
        if (mShortsLikeCount != null) {
            mShortsLikeCount.setText(video.likeCount != null ? video.likeCount : "");
        }
        // Reflect the like/dislike state if metadata is already known (async updates come through
        // the setButtonState override).
        syncLikeDislikeTint();
    }

    /** Tint the rail like/dislike icons to match the current button state. */
    private void syncLikeDislikeTint() {
        boolean liked    = getButtonState(R.id.action_thumbs_up)   == PlayerUI.BUTTON_ON;
        boolean disliked = getButtonState(R.id.action_thumbs_down) == PlayerUI.BUTTON_ON;
        if (mShortsLikeBtn    != null) tintRailButton(mShortsLikeBtn,    liked);
        if (mShortsDislikeBtn != null) tintRailButton(mShortsDislikeBtn, disliked);
        tintPortraitButton(mPortraitLikeBtn,    liked);
        tintPortraitButton(mPortraitDislikeBtn, disliked);
        syncPortraitSubscribe(getButtonState(R.id.action_subscribe) == PlayerUI.BUTTON_ON);
    }

    private void syncPortraitSubscribe(boolean subscribed) {
        if (mPortraitSubscribeBtn != null) {
            mPortraitSubscribeBtn.setText(subscribed ? R.string.subscribed_to_channel : R.string.action_subscribe);
            mPortraitSubscribeBtn.setTextColor(subscribed ? 0xFFAAAAAA : 0xFFFFFFFF);
        }
        updateBellButton(PlaybackPresenter.instance(getContext()).getVideo());
    }

    private void tintPortraitButton(TextView btn, boolean active) {
        if (btn != null) {
            btn.setTextColor(active ? SHORTS_ACTIVE_TINT : 0xFFAAAAAA);
            btn.setSelected(active); // read out by screen readers; colour alone isn't
        }
    }

    private void tintRailButton(ImageView btn, boolean active) {
        btn.setSelected(active);
        if (active) {
            btn.setColorFilter(SHORTS_ACTIVE_TINT);
        } else {
            btn.clearColorFilter();
        }
    }

    private int currentButtonState(int buttonId) {
        return getButtonState(buttonId) == PlayerUI.BUTTON_ON ? PlayerUI.BUTTON_ON : PlayerUI.BUTTON_OFF;
    }

    /** Mirror Leanback button-state changes (metadata load + click toggles) onto the rail icons. */
    @Override
    public void setButtonState(int buttonId, int buttonState) {
        super.setButtonState(buttonId, buttonState);
        boolean active = buttonState == PlayerUI.BUTTON_ON;
        if (buttonId == R.id.action_thumbs_up) {
            if (mShortsLikeBtn    != null) tintRailButton(mShortsLikeBtn,    active);
            tintPortraitButton(mPortraitLikeBtn, active);
        } else if (buttonId == R.id.action_thumbs_down) {
            if (mShortsDislikeBtn    != null) tintRailButton(mShortsDislikeBtn,    active);
            tintPortraitButton(mPortraitDislikeBtn, active);
        } else if (buttonId == R.id.action_subscribe) {
            syncPortraitSubscribe(active);
        }
        if (mModernChrome != null) mModernChrome.update();
    }

    /** Views/date: the first non-author segment of "Author • views • date". */
    private String extractViews(Video video) {
        String second = Helpers.toString(video.getSecondTitle());
        String author = video.getAuthor();
        if (second != null) {
            for (String segment : second.split(Video.TERTIARY_TEXT_DELIM)) {
                segment = segment.trim();
                if (!segment.isEmpty() && (author == null || !segment.equals(author.trim()))) {
                    return segment;
                }
            }
        }
        return "";
    }

    private void setDescriptionExpanded(boolean expanded) {
        if (mDescriptionView != null) {
            mDescriptionView.setVisibility(expanded ? View.VISIBLE : View.GONE);
            mExpandView.setText(expanded ? "▴" : "▾");
            if (mLinkCards != null) {
                mLinkCards.setVisibility(expanded && mLinkCards.getChildCount() > 0 ? View.VISIBLE : View.GONE);
            }
            refreshInfoLine(PlaybackPresenter.instance(getContext()).getVideo());
        }
    }

    private static String[] secondTitleParts(CharSequence secondTitle) {
        if (secondTitle == null) {
            return new String[0];
        }
        return secondTitle.toString().replace(Video.TERTIARY_TEXT_DELIM + " LIVE", "")
                .split(Video.TERTIARY_TEXT_DELIM);
    }

    /**
     * Stats line under the title. Collapsed: "31k views  20 hr ago  #tag". Expanded: exact view
     * count + absolute upload date + up to three hashtags, as YouTube shows them. Listing cards
     * order the second title author, views, age; the metadata one is author, age, views.
     */
    private void refreshInfoLine(Video video) {
        if (mInfoView == null || video == null) {
            return;
        }

        boolean expanded = mDescriptionView != null && mDescriptionView.getVisibility() == View.VISIBLE;
        String views = null;
        String age = null;

        String[] card = secondTitleParts(video.getSecondTitle());
        int a = card.length < 4 ? 0 : 1; // leading label (4K, Stream...) shifts the author
        if (card.length >= a + 3) {
            views = card[a + 1].trim();
            age = card[a + 2].trim();
        } else {
            String[] meta = secondTitleParts(video.getSecondTitleFull());
            int m = meta.length < 4 ? 0 : 1;
            if (meta.length >= m + 3) {
                age = meta[m + 1].trim();
                views = meta[m + 2].trim();
            }
        }
        if (views == null || views.isEmpty()) {
            views = extractViews(video);
        }

        if (expanded) {
            if (!TextUtils.isEmpty(mExactViews)) views = mExactViews;
            if (!TextUtils.isEmpty(mUploadDate)) age = mUploadDate;
        }

        StringBuilder sb = new StringBuilder();
        for (String part : new String[]{views, age, TextLinks.hashtags(video.description, expanded ? 3 : 1)}) {
            if (!TextUtils.isEmpty(part)) {
                if (sb.length() > 0) sb.append("   ");
                sb.append(part);
            }
        }

        mInfoView.setText(TextLinks.linkify(requireContext(), sb, null));
        mInfoView.setVisibility(sb.length() > 0 ? View.VISIBLE : View.GONE);
    }

    /**
     * YouTube-app style cards for videos linked from the description: thumbnail, title and
     * "YouTube - channel - age". Metadata comes from an independent subscription (see loadAvatar);
     * a link whose lookup fails simply gets no card (the link in the text still works).
     */
    private void loadLinkCards(Video video) {
        if (mLinkCards == null || video == null) {
            return;
        }
        String key = video.videoId + "|" + (video.description != null ? video.description.hashCode() : 0);
        if (key.equals(mLinkCardsKey)) {
            return;
        }
        mLinkCardsKey = key;
        RxHelper.disposeActions(mLinkCardsAction);
        mLinkCards.removeAllViews();
        mLinkCards.setVisibility(View.GONE);

        MediaItemService itemService = YouTubeServiceManager.instance().getMediaItemService();
        if (itemService == null) {
            return;
        }
        for (String[] link : TextLinks.youtubeVideoLinks(video.description, 3)) {
            if (TextUtils.equals(link[1], video.videoId)) {
                continue; // link to the video being watched
            }
            final String url = link[0];
            final String id = link[1];
            final String forKey = key;
            RxHelper.execute(itemService.getMetadataObserve(id, null, -1, null),
                    (MediaItemMetadata md) -> {
                        if (!isAdded() || mLinkCards == null || !forKey.equals(mLinkCardsKey)
                                || md == null || TextUtils.isEmpty(md.getTitle())) {
                            return;
                        }
                        View card = LayoutInflater.from(getContext())
                                .inflate(R.layout.mobile_link_card, mLinkCards, false);
                        ((TextView) card.findViewById(R.id.link_card_title)).setText(md.getTitle());
                        String[] parts = secondTitleParts(md.getSecondTitle());
                        String age = parts.length >= 3 ? parts[1].trim() : null;
                        StringBuilder sub = new StringBuilder("YouTube");
                        if (!TextUtils.isEmpty(md.getAuthor())) sub.append(" \u2022 ").append(md.getAuthor());
                        if (!TextUtils.isEmpty(age)) sub.append(" \u2022 ").append(age);
                        ((TextView) card.findViewById(R.id.link_card_sub)).setText(sub);
                        Glide.with(MobilePlaybackFragment.this)
                                .load("https://i.ytimg.com/vi/" + id + "/mqdefault.jpg")
                                .into((ImageView) card.findViewById(R.id.link_card_thumb));
                        card.setOnClickListener(v -> TextLinks.openUrl(requireContext(), url));
                        mLinkCards.addView(card);
                        mLinkCards.setVisibility(mDescriptionView.getVisibility() == View.VISIBLE
                                ? View.VISIBLE : View.GONE);
                    },
                    error -> {});
        }
    }

    private void updateBellButton(Video video) {
        if (mBellBtn == null) {
            return;
        }
        boolean show = video != null && video.notificationStates != null
                && !video.notificationStates.isEmpty()
                && getButtonState(R.id.action_subscribe) == PlayerUI.BUTTON_ON;
        mBellBtn.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** All / Personalised / None picker, the same options the channel page bell offers. */
    private void showBellDialog() {
        Video video = PlaybackPresenter.instance(getContext()).getVideo();
        Activity activity = getActivity();
        if (video == null || activity == null || video.notificationStates == null
                || video.notificationStates.isEmpty()) {
            return;
        }
        final List<NotificationState> states = video.notificationStates;
        String[] titles = new String[states.size()];
        int checked = -1;
        for (int i = 0; i < states.size(); i++) {
            NotificationState s = states.get(i);
            titles[i] = s.getTitle() != null ? s.getTitle() : "";
            if (s.isSelected()) checked = i;
        }
        final int[] selected = {checked};
        new android.app.AlertDialog.Builder(activity)
                .setSingleChoiceItems(titles, checked, (dialog, which) -> selected[0] = which)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    if (selected[0] >= 0 && selected[0] < states.size()) {
                        MediaServiceManager.instance().setNotificationState(states.get(selected[0]),
                                e -> MessageHelpers.showMessage(activity,
                                        activity.getString(R.string.mobile_notifications_update_failed)));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void updateSuggestions(VideoGroup group) {
        // In strip mode (and in the Modern styles, which have More videos instead) the rows stay
        // empty — see mSuggestionGroups.
        if (!mStripMode && !mStyle.isModern()) {
            super.updateSuggestions(group);
        }

        if (group != null && group.getAction() == VideoGroup.ACTION_SYNC) {
            // Percent-watched refresh of existing items: redraw the up-next watched bars.
            if (mUpNextAdapter != null) {
                mUpNextAdapter.sync(group.getVideos());
            }
            return;
        }

        if (group == null || group.isEmpty()) {
            return;
        }

        mSuggestionGroups.add(group);

        // Chapters get their own labelled strip at the top of the list (tap = seek).
        if (group.isChapters()) {
            if (initPanelViews()) {
                mUpNextAdapter.setChapters(group.getVideos());
            }
            return;
        }

        // Shorts shelves are rows-only content — the panel is a plain up-next list.
        if (group.isShorts()) {
            return;
        }

        if (initPanelViews()) {
            if (group.getAction() == VideoGroup.ACTION_REPLACE) {
                mUpNextAdapter.clear();
            }
            mUpNextAdapter.appendVideos(filterCurrent(group.getVideos()));
        }
    }

    @Override
    public void removeSuggestions(VideoGroup group) {
        super.removeSuggestions(group);

        if (group != null) {
            mSuggestionGroups.remove(group);
            if (initPanelViews()) {
                mUpNextAdapter.remove(group.getVideos());
            }
        }
    }

    @Override
    public void clearSuggestions() {
        super.clearSuggestions();

        mSuggestionGroups.clear();
        if (initPanelViews()) {
            mUpNextAdapter.clear();
        }
    }

    /** The suggestions usually lead with the video that is already playing — skip it. */
    private List<Video> filterCurrent(List<Video> videos) {
        Video current = PlaybackPresenter.instance(getContext()).getVideo();
        if (videos == null || current == null || current.videoId == null) {
            return videos;
        }

        List<Video> result = new ArrayList<>(videos.size());
        for (Video video : videos) {
            if (video != null && !current.videoId.equals(video.videoId)) {
                result.add(video);
            }
        }
        return result;
    }

    @Override
    public void onDispatchTouchEvent(MotionEvent event) {
        // Touches below the 16:9 player strip belong to the up-next panel — ignore them.
        View playerView = getView();
        if (mStripMode && playerView != null && event.getY() > playerView.getBottom()) {
            return;
        }
        // In Shorts mode all touch is managed by interceptPlayerTouch (drag pager + tap-toggle).
        // Returning here prevents Leanback's double-tap seek from firing in Shorts.
        if (mLayoutState == 2) {
            return;
        }
        super.onDispatchTouchEvent(event);
    }

    /**
     * Touch fix for the faded overlay: Leanback "hides" the controls by fading them out, leaving
     * every button VISIBLE and hit-testable (fine on TV — no touchscreen). A tap on the supposedly
     * empty video could press an invisible control. In Shorts mode this also drives the vertical
     * pager drag and the tap-to-toggle play/pause behavior.
     * Called from the activity's dispatchTouchEvent; returns true to consume the event.
     */
    public boolean interceptPlayerTouch(MotionEvent event) {
        View playerView = getView();
        if (playerView == null) return false;

        // Modern styles' settings / More videos sheet: the card takes its own touches, a tap outside closes it.
        if (mModernChrome != null && mModernChrome.isSheetOpen()) {
            return mModernChrome.handleSheetTouch(event);
        }

        // SponsorBlock Skip button (#188): works with the controls hidden too, ahead of every gesture.
        if (mSkipPrompt != null && !mReplayingTouch && mSkipPrompt.handleTouch(event)) {
            return true;
        }

        // Press and hold: 2x while held. Watches first; once it fires it owns the gesture.
        if (mHoldSpeed != null && mLayoutState != 2 && !mReplayingTouch
                && mHoldSpeed.handle(event, event.getActionMasked() == MotionEvent.ACTION_DOWN
                        && holdSpeedCanStart(event, playerView))) {
            return true;
        }

        // Shorts: all touch is managed here (drag pager + tap-to-toggle).
        if (mLayoutState == 2) {
            return handleShortsTouchEvent(event);
        }

        // Portrait strip (#62): in the phone-style (Modern / Tap to pause) players a swipe up on
        // the video goes full-screen, like the YouTube app. Classic has the panel button instead.
        if (mLayoutState == 1 && mStyle.isModern() && handleStripSwipeUp(event, playerView)) {
            return true;
        }

        // Pinch to zoom (#85): watches every touch in the landscape player; at the second finger the
        // pinch takes the gesture over and whatever the first finger started is cancelled.
        if (mPinch != null && !mReplayingTouch) {
            if (mPinch.isActive()) {
                return mPinch.handle(event);
            }
            if (pinchCanWatch() && mPinch.watch(event)) {
                cancelForPinch(event);
                return true;
            }
        }

        // Full-screen swipe gestures: a touch that may become a volume/brightness swipe (#48) or the
        // swipe down that leaves full screen (#178) is held back, then either swiped or replayed
        // through the paths below.
        if (mSwipe != null && !mReplayingTouch) {
            if (mSwipe.isActive()) {
                return mSwipe.handle(event, this::replayTouch);
            }
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && swipeCanStart(event, playerView)) {
                return mSwipe.start(event, playerView,
                        SwipeExitPolicy.startsInZone(event.getX(), playerView.getWidth(), isLandscape())
                                ? this::leaveFullscreen : null);
            }
        }

        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mExitSwipeCandidate = false;
        }

        // Non-Shorts, controls showing: a tap on empty video hides them (#39).
        if (isOverlayShown()) return handleOverlayShownTouch(event, playerView);

        // Non-Shorts: original phantom-tap guard.
        if (event.getY() > playerView.getBottom()) return false;
        // Tap to pause style (#46): a tap plays/pauses and a double tap seeks, via our own detector
        // (upstream's path shows the controls on touch-down, before a tap can be told apart).
        if (mStyle.tapTogglesPlayback() && mTapDetector != null) {
            mTapDetector.onTouchEvent(event);
            return true;
        }
        onDispatchTouchEvent(event); // overlay tickle + double-tap seek
        return true;
    }

    private float mStripDownX;
    private float mStripDownY;
    private boolean mStripDownInVideo;

    /**
     * Watches touches on the 16:9 strip without consuming them (taps keep working); a clear
     * upward swipe that started on the video enters full-screen (#62). Returns true only for the
     * ACTION_UP that completes such a swipe.
     */
    private boolean handleStripSwipeUp(MotionEvent event, View playerView) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mStripDownX = event.getX();
                mStripDownY = event.getY();
                mStripDownInVideo = !isInPipMode() && event.getY() <= playerView.getBottom();
                return false;
            case MotionEvent.ACTION_UP: {
                boolean candidate = mStripDownInVideo;
                mStripDownInVideo = false;
                if (!candidate) return false;
                float dy = event.getY() - mStripDownY;
                float dx = event.getX() - mStripDownX;
                float minDy = 48 * getResources().getDisplayMetrics().density;
                if (-dy > minDy && -dy > 2 * Math.abs(dx)
                        && getActivity() instanceof MobilePlaybackActivity) {
                    ((MobilePlaybackActivity) getActivity()).toggleFullscreen();
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_CANCEL:
                mStripDownInVideo = false;
                return false;
            default:
                return false;
        }
    }

    /**
     * With the controls hidden, swipes start only in the full-screen player: volume, brightness and
     * exit in landscape, exit alone in upright full screen.
     */
    private boolean swipeCanStart(MotionEvent down, View playerView) {
        if (isOverlayShown() || !inSwipeArea(down, playerView)) {
            return false;
        }
        if (SwipeExitPolicy.startsInZone(down.getX(), playerView.getWidth(), isLandscape())) {
            return true;
        }
        // "Volume only": the left side behaves as if swipes were off.
        return down.getX() >= playerView.getWidth() / 2f
                || MobilePlayerStylePrefs.isBrightnessSwipeEnabled(requireContext());
    }

    /**
     * On the full-screen video with swipes on, and not near an edge, where the system's own swipes
     * (notification shade, back gesture) live.
     */
    private boolean inSwipeArea(MotionEvent down, View playerView) {
        if (!mSwipeEnabled || mLayoutState != 0 || isInPipMode() || !(isLandscape() || mUprightFullscreen)) {
            return false;
        }
        float density = getResources().getDisplayMetrics().density;
        float edgeX = 32 * density;
        float edgeY = 48 * density;
        return down.getX() > edgeX && down.getX() < playerView.getWidth() - edgeX
                && down.getY() > edgeY && down.getY() < playerView.getHeight() - edgeY;
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /** Same as the full-screen button: back to the upright player with the panel below. */
    private void leaveFullscreen() {
        if (getActivity() instanceof MobilePlaybackActivity) {
            ((MobilePlaybackActivity) getActivity()).toggleFullscreen();
        }
    }

    /** Pinch to zoom works in the landscape full-screen player, controls showing or not. */
    private boolean pinchCanWatch() {
        return mLayoutState == 0 && !isInPipMode()
                && getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /**
     * A pinch just began: a held swipe is dropped (its DOWN never reached anything else);
     * otherwise the normal path and the view tree (controls showing: buttons, seek bar), which
     * have seen the first finger, get a CANCEL so no tap, double-tap seek or button press comes
     * out of it.
     */
    private void cancelForPinch(MotionEvent event) {
        if (mSwipe != null && mSwipe.isActive()) {
            mSwipe.cancel();
            return;
        }
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        replayTouch(cancel);
        requireActivity().getWindow().superDispatchTouchEvent(cancel);
        cancel.recycle();
    }

    /** A hold may start on the video itself, not on a visible control. */
    private boolean holdSpeedCanStart(MotionEvent down, View playerView) {
        boolean onVideo = down.getY() <= playerView.getBottom()
                && !(isOverlayShown() && hitsPlayerControl(requireActivity().getWindow().getDecorView(),
                        down.getRawX(), down.getRawY(), playerView.getWidth() * playerView.getHeight() / 2));
        return HoldSpeedPolicy.canWatch(mHoldSpeedEnabled, mLayoutState == 2, isInPipMode(),
                getPlayWhenReady(), onVideo);
    }

    private final HoldSpeed.Host mHoldSpeedHost = new HoldSpeed.Host() {
        @Override public float getSpeed() { return MobilePlaybackFragment.this.getSpeed(); }
        @Override public void setSpeed(float speed) { MobilePlaybackFragment.this.setSpeed(speed); }
        @Override public void onHoldStarted(MotionEvent down) { cancelForPinch(down); }
    };

    /** PinchZoom's target: the video view (the aspect-ratio frame holding the surface). */
    private final PinchZoom.Target mPinchTarget = () -> getView() != null ? getView().findViewById(R.id.surface_root) : null;

    /** Leaving the landscape player: back to the whole picture. */
    private void resetPinchZoom() {
        if (mPinch != null) {
            mPinch.reset(false);
        }
    }

    /** SwipeGestures hands back a touch that wasn't a swipe: run it through the normal path. */
    private boolean replayTouch(MotionEvent event) {
        mReplayingTouch = true;
        try {
            return interceptPlayerTouch(event);
        } finally {
            mReplayingTouch = false;
        }
    }

    /**
     * Tap to pause style: pausing brings up the controls (their centre button then shows ▶);
     * resuming hides them and flashes the play icon, like the Shorts player.
     */
    void togglePlaybackFromTap() {
        boolean play = !getPlayWhenReady();
        setPlayWhenReady(play);
        if (play) {
            mForceHideControls = true;
            hideControlsOverlay(true);
            mForceHideControls = false;
            showShortsPlayPauseIcon(true);
        } else {
            showControlsOverlay(true);
        }
    }

    /** Tap to pause style: a double tap seeks back (left half) or forward (right half). */
    private void seekFromDoubleTap(MotionEvent e) {
        View playerView = getView();
        if (playerView == null) return;
        long step = PlayerData.instance(getContext()).getSeekIncrementMs();
        long target = e.getX() < playerView.getWidth() / 2f
                ? Math.max(0, getPositionMs() - step)
                : Math.min(getDurationMs(), getPositionMs() + step);
        setPositionMs(target);
        // Show the seek bar briefly so the jump is visible; it auto-hides while playing.
        tickle();
    }

    /**
     * Controls showing (non-Shorts): everything is dispatched normally so the Leanback buttons, seek
     * bar and suggestion cards keep working, except a quick tap that started on empty video. That
     * tap hides the controls, as phone players do. Leanback on its own never hides on a tap: the
     * touch lands on the transparent overlay grid, and the double-tap adapter is off while the
     * overlay shows.
     */
    private boolean handleOverlayShownTouch(MotionEvent event, View playerView) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mOverlayTapCandidate = event.getY() <= playerView.getBottom()
                        && !hitsPlayerControl(requireActivity().getWindow().getDecorView(),
                                event.getRawX(), event.getRawY(),
                                playerView.getWidth() * playerView.getHeight() / 2);
                // Not in Classic, where dragging scrolls the Leanback rows.
                mExitSwipeCandidate = mOverlayTapCandidate && mStyle.isModern() && inSwipeArea(event, playerView)
                        && SwipeExitPolicy.startsInZone(event.getX(), playerView.getWidth(), isLandscape());
                mSwipeRawStartX = event.getX();
                mSwipeRawStartY = event.getY();
                mTouchDownTime = android.os.SystemClock.uptimeMillis();
                return false;

            case MotionEvent.ACTION_POINTER_DOWN:
                mExitSwipeCandidate = false;
                return false;

            case MotionEvent.ACTION_MOVE:
                if (mOverlayTapCandidate
                        && (Math.abs(event.getX() - mSwipeRawStartX) > mDragThresholdPx
                            || Math.abs(event.getY() - mSwipeRawStartY) > mDragThresholdPx)) {
                    mOverlayTapCandidate = false; // a drag (e.g. scrolling the rows), not a tap
                }
                return false;

            case MotionEvent.ACTION_UP: {
                boolean tap = mOverlayTapCandidate
                        && android.os.SystemClock.uptimeMillis() - mTouchDownTime < 350;
                mOverlayTapCandidate = false;
                boolean exit = mExitSwipeCandidate
                        && SwipeExitPolicy.isExit(event.getX() - mSwipeRawStartX, event.getY() - mSwipeRawStartY,
                                SwipeExitPolicy.MIN_DISTANCE_DP * getResources().getDisplayMetrics().density);
                mExitSwipeCandidate = false;
                if (!tap && !exit) return false;
                // Consume the UP (so no double-tap/tickle logic sees a stray UP and re-shows the
                // controls), but cancel the gesture in the view tree to clear any pressed state.
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                requireActivity().getWindow().superDispatchTouchEvent(cancel);
                cancel.recycle();
                if (exit) {
                    leaveFullscreen();
                } else if (mStyle.tapTogglesPlayback()) {
                    togglePlaybackFromTap(); // Tap to pause style: toggle instead of hiding
                } else {
                    hideControlsOverlay(true);
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                mOverlayTapCandidate = false;
                mExitSwipeCandidate = false;
                return false;
        }
        return false;
    }

    /**
     * Whether a visible player control sits under the raw point: a clickable view or a focusable
     * leaf (the Leanback action buttons, seek bar, suggestion cards and the back button). Views at
     * least {@code containerArea} in size are treated as containers, not controls, so a
     * full-screen clickable host can't swallow every tap.
     */
    private boolean hitsPlayerControl(View v, float rawX, float rawY, int containerArea) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() == 0f
                || !viewContainsRaw(v, rawX, rawY)) {
            return false;
        }
        boolean isGroup = v instanceof ViewGroup;
        boolean interactive = v.isClickable() || v.isLongClickable() || (!isGroup && v.isFocusable());
        if (interactive && v.getWidth() * v.getHeight() < containerArea) {
            return true;
        }
        if (isGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hitsPlayerControl(group.getChildAt(i), rawX, rawY, containerArea)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleShortsTouchEvent(MotionEvent event) {
        // Profile sheet open: taps on the sheet reach its row / handle listeners; a tap anywhere
        // else dismisses it. The pager and play-toggle stay disabled while the sheet is up.
        if (mShortsProfileSheet != null && mShortsProfileSheet.getVisibility() == View.VISIBLE) {
            if (viewContainsRaw(mShortsProfileSheet, event.getRawX(), event.getRawY())) {
                return false; // let the sheet handle it
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                closeShortsProfileSheet();
            }
            return true; // consume everything outside the sheet
        }

        // Same treatment for the "Save to playlist" panel.
        if (mShortsPlaylistSheet != null && mShortsPlaylistSheet.getVisibility() == View.VISIBLE) {
            if (viewContainsRaw(mShortsPlaylistSheet, event.getRawX(), event.getRawY())) {
                return false; // let the sheet handle it (including its internal scroll)
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                closeShortsPlaylistSheet();
            }
            return true; // consume everything outside the sheet
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mSwipeRawStartY = event.getY();
                mSwipeRawStartX = event.getX();
                mTouchDownTime = android.os.SystemClock.uptimeMillis();
                mShortsSwipeDragging = false;
                return false; // let DOWN propagate so button OnClickListeners still work

            case MotionEvent.ACTION_MOVE: {
                float dy = event.getY() - mSwipeRawStartY;
                if (!mShortsSwipeDragging && Math.abs(dy) > mDragThresholdPx) {
                    mShortsSwipeDragging = true;
                    mChromeHandler.removeCallbacks(mPendingShortsTap);
                    mChromeHandler.removeCallbacks(mHideShortsChr);
                    setShortsChrome(false);
                    // Abandon any in-flight transition from a previous swipe before starting fresh.
                    mAwaitingShortsFrame = false;
                    mChromeHandler.removeCallbacks(mShortsFramePoll);
                    mChromeHandler.removeCallbacks(mShortsFrameTimeout);
                    prepareShortsPosters(); // load prev/next thumbnails for the filmstrip
                }
                if (mShortsSwipeDragging) {
                    setShortsPageTranslation(dy);
                    return true;
                }
                return false;
            }

            case MotionEvent.ACTION_UP: {
                if (mShortsSwipeDragging) {
                    mShortsSwipeDragging = false;
                    onShortsSwipeReleased(event.getY() - mSwipeRawStartY);
                    return true;
                }
                float dY = Math.abs(event.getY() - mSwipeRawStartY);
                float dX = Math.abs(event.getX() - mSwipeRawStartX);
                long dur = android.os.SystemClock.uptimeMillis() - mTouchDownTime;
                if (dY < mDragThresholdPx && dX < mDragThresholdPx && dur < 350) {
                    if (touchHitsButton(event.getRawX(), event.getRawY())) {
                        return false; // let normal dispatch fire the button's onClick
                    }
                    onShortsTapUp(event.getRawX(), event.getRawY());
                    return true;
                }
                return false;
            }

            case MotionEvent.ACTION_CANCEL:
                if (mShortsSwipeDragging) {
                    mShortsSwipeDragging = false;
                    animateShortsPageTo(0, this::hideShortsPosters);
                }
                return false;
        }
        return false;
    }

    private boolean touchHitsButton(float rawX, float rawY) {
        return viewContainsRaw(mShortsActionRail, rawX, rawY)
            || viewContainsRaw(mShortsBackBtn, rawX, rawY)
            || viewContainsRaw(mShortsNavBar, rawX, rawY)
            || (mShortsProfileSheet != null
                && mShortsProfileSheet.getVisibility() == View.VISIBLE
                && viewContainsRaw(mShortsProfileSheet, rawX, rawY))
            || (mShortsPlaylistSheet != null
                && mShortsPlaylistSheet.getVisibility() == View.VISIBLE
                && viewContainsRaw(mShortsPlaylistSheet, rawX, rawY));
    }

    private boolean viewContainsRaw(View v, float rawX, float rawY) {
        if (v == null || v.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + v.getWidth()
            && rawY >= loc[1] && rawY <= loc[1] + v.getHeight();
    }

    /** Re-evaluate and apply strip vs full-screen layout. Safe to call at any time. */
    public void applyMobileLayout() {
        if (!initPanelViews()) {
            return;
        }

        boolean portrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        Video video = PlaybackPresenter.instance(getContext()).getVideo();
        boolean isShorts = video != null && video.isShorts;
        boolean inPip = isInPipMode();

        // Strip mode now also covers Shorts: the player becomes a top-aligned aspect-ratio strip
        // instead of a vertically-centered full-screen surface. Regular videos get a 16:9 strip with
        // the up-next panel below; a Short gets a 9:16 strip with the Shorts info bar + action rail.
        mUprightFullscreen = VerticalFullscreenPolicy.stillValid(mUprightFullscreen, portrait, isShorts,
                isVideoVertical());
        boolean strip = portrait && !inPip && video != null && !mUprightFullscreen;
        boolean showPanel = strip && !isShorts;
        String ratio = isShorts ? "H,9:16" : "H,16:9";

        syncCompactControls(strip);

        applyOverlayDecorVisibility(strip);

        // Upright full screen starts and ends here without a rotation (#148).
        if (getActivity() instanceof MobilePlaybackActivity) {
            ((MobilePlaybackActivity) getActivity()).reapplyFullscreen();
        }

        // Before the unchanged-state early return: PIP entry/exit and a style change don't change
        // the layout state but do change whether the modern controls belong on screen.
        applyCutoutPadding();
        if (mModernChrome != null) {
            mModernChrome.applyOrientation(!portrait);
            mModernChrome.sync();
        }
        if (mGoLive != null) {
            mGoLive.applyOrientation(!portrait);
            mGoLive.sync();
        }
        if (mSkipPrompt != null) {
            mSkipPrompt.applyOrientation(!portrait);
            mSkipPrompt.sync();
        }
        updateExitFullscreenButton();
        applyLiveChatLayout(showPanel, strip, inPip, video != null);

        // Keyed on the 3-value state (not just the boolean) so a regular<->Shorts switch — both of
        // which are "strip" — still re-applies the new dimension ratio.
        int layoutState = !strip ? 0 : (isShorts ? 2 : 1);
        // A pinch zoom (#85) belongs to the landscape player only; PIP and the strips show the whole picture.
        if (layoutState != 0 || inPip) {
            resetPinchZoom();
        }
        // #30: on a portrait screen wider than ~10:16 (tablets, foldables) a full-width 9:16 strip
        // is taller than the screen and the Short gets cropped. Fit it instead: size the strip from
        // the height above the info bar + nav bar and centre it (pillarbox).
        boolean shortsFit = layoutState == 2 && isWidePortrait();
        if (layoutState == mLayoutState && shortsFit == mShortsFit) {
            return;
        }
        mLayoutState = layoutState;
        mShortsFit = shortsFit;
        updateExitFullscreenButton();
        mStripMode = strip;

        // Hide auto-hide chrome and dismiss any open sheet immediately on any layout change.
        mChromeHandler.removeCallbacks(mHideShortsChr);
        setShortsChrome(false);
        closeShortsProfileSheet();
        closeShortsPlaylistSheet();
        // Reset any in-progress swipe animation / pending frame wait.
        mAwaitingShortsFrame = false;
        mChromeHandler.removeCallbacks(mShortsFramePoll);
        mChromeHandler.removeCallbacks(mShortsFrameTimeout);
        setShortsPageTranslation(0);
        hideShortsPosters();

        // Show/hide the Shorts info bar vs. the regular panel.
        if (mShortsInfoBar != null) {
            mShortsInfoBar.setVisibility(isShorts && strip ? View.VISIBLE : View.GONE);
        }
        if (mShortsNavBar != null) {
            mShortsNavBar.setVisibility(strip ? View.VISIBLE : View.GONE);
        }

        // Leanback suggestion rows: removed while in the strip (they draw inside the small video
        // area and stay clickable underneath it), replayed from the cache on return to full-screen.
        // The Modern styles never show them: their landscape controls have More videos instead,
        // and with the Leanback control row hidden, focus would drop onto the rows and scroll them
        // into view behind the controls (#46).
        if (strip || mStyle.isModern()) {
            super.clearSuggestions();
        } else {
            for (VideoGroup group : mSuggestionGroups) {
                super.updateSuggestions(group);
            }
        }

        ConstraintSet set = new ConstraintSet();
        set.clone(mRoot);
        if (shortsFit) {
            // Height runs down to the nav bar, less room for the info bar; width follows from 9:16
            // and the start/end constraints centre it.
            int infoBarReserve = (int) (SHORTS_INFO_BAR_RESERVE_DP * getResources().getDisplayMetrics().density);
            set.connect(R.id.playback_controls_fragment, ConstraintSet.BOTTOM,
                    R.id.mobile_shorts_nav_bar, ConstraintSet.TOP, infoBarReserve);
            set.setDimensionRatio(R.id.playback_controls_fragment, "W,9:16");
        } else if (layoutState == 2) {
            // Shorts: the player view fills down to the nav bar (seek bar just above it); the info
            // bar floats above that bar instead of hanging off the video's bottom edge.
            set.connect(R.id.playback_controls_fragment, ConstraintSet.BOTTOM,
                    R.id.mobile_shorts_nav_bar, ConstraintSet.TOP);
            set.setDimensionRatio(R.id.playback_controls_fragment, null);
        } else if (strip) {
            set.clear(R.id.playback_controls_fragment, ConstraintSet.BOTTOM);
            set.setDimensionRatio(R.id.playback_controls_fragment, ratio);
        }
        if (layoutState == 2 && !shortsFit) {
            int barClearance = (int) (SHORTS_SEEK_BAR_CLEARANCE_DP * getResources().getDisplayMetrics().density);
            set.clear(R.id.mobile_shorts_info_bar, ConstraintSet.TOP);
            set.constrainHeight(R.id.mobile_shorts_info_bar, ConstraintSet.WRAP_CONTENT);
            set.connect(R.id.mobile_shorts_info_bar, ConstraintSet.BOTTOM,
                    R.id.mobile_shorts_nav_bar, ConstraintSet.TOP, barClearance);
        } else {
            set.connect(R.id.mobile_shorts_info_bar, ConstraintSet.TOP,
                    R.id.playback_controls_fragment, ConstraintSet.BOTTOM);
            set.constrainHeight(R.id.mobile_shorts_info_bar, 0);
            set.connect(R.id.mobile_shorts_info_bar, ConstraintSet.BOTTOM,
                    R.id.mobile_shorts_nav_bar, ConstraintSet.TOP, 0);
        }
        if (strip) {
            set.setVisibility(R.id.mobile_below_video_panel, showPanel ? View.VISIBLE : View.GONE);
            set.setVisibility(R.id.mobile_shorts_info_bar, isShorts ? View.VISIBLE : View.GONE);
            set.setVisibility(R.id.mobile_shorts_nav_bar, View.VISIBLE);
        } else {
            set.connect(R.id.playback_controls_fragment, ConstraintSet.BOTTOM,
                    ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM);
            set.setDimensionRatio(R.id.playback_controls_fragment, null);
            set.setVisibility(R.id.mobile_below_video_panel, View.GONE);
            set.setVisibility(R.id.mobile_shorts_info_bar, View.GONE);
            set.setVisibility(R.id.mobile_shorts_nav_bar, View.GONE);
        }
        set.applyTo(mRoot);

        // Non-Shorts: make sure the Leanback control row is visible (a prior Shorts auto-hide
        // may have left it INVISIBLE). In Shorts, setShortsChrome owns the control row.
        if (layoutState != 2) setShortsControlsVisible(!mStyle.isModern());

        // Shorts shows only the seek bar over full-bleed video — kill the Leanback dim scrim
        // (BG_LIGHT, set at fragment creation) so the video isn't darkened. Restore it for
        // regular/full-screen playback.
        setBackgroundType(layoutState == 2 ? BG_NONE : BG_LIGHT);

        if (layoutState == 2) {
            // The overlay was hidden by onStart()/createPlayerGlue() before mLayoutState reached
            // 2. Bring it to its rest position once (and lazy-inflate the rows); the guard in
            // hideControlsOverlay then keeps it shown for the whole Shorts session. From here the
            // seek bar is shown/hidden by setShortsChrome (direct view visibility), never via
            // Leanback's translate animation — which was leaving it stuck near the top.
            showControlsOverlay(false);
            revealShortsChrome();
        }
    }

    @Override
    public void showControlsOverlay(boolean runAnimation) {
        super.showControlsOverlay(runAnimation);
        // The overlay row views are created lazily on the first reveal — re-apply here so the
        // strip tweaks land no matter when the views appear.
        applyOverlayDecorVisibility(mStripMode);
        // Non-Shorts: ensure the control row is visible after the lazy inflate. In Shorts the
        // control row (transport buttons + seek bar + time) is owned by setShortsChrome.
        // Modern styles hide the Leanback row and draw their own controls instead (#46).
        if (mLayoutState != 2) setShortsControlsVisible(!mStyle.isModern());
        updateExitFullscreenButton();
        // Back button follows the player controls on all non-Shorts pages (Modern has its own).
        if (mShortsBackBtn != null && mLayoutState != 2) {
            mShortsBackBtn.setVisibility(mStyle.isModern() ? View.INVISIBLE : View.VISIBLE);
        }
        if (mModernChrome != null) mModernChrome.sync();
    }

    @Override
    public void hideControlsOverlay(boolean runAnimation) {
        // In Shorts the Leanback overlay stays shown for the whole session: its only visible
        // part is the seek bar, which we show/hide directly via setShortsChrome. Blocking the
        // Leanback hide here (used by e.g. PlayerUIController's auto-hide) avoids the translate
        // animation that left the seek bar stuck near the top of the screen.
        if (mLayoutState == 2) return;
        // Tap to pause style (#46): while paused the controls stay up (it's how you reach them), so
        // hold off auto-hides until playback resumes. Our own resume path forces the hide.
        if (mStyle.tapTogglesPlayback() && !mForceHideControls
                && !getPlayWhenReady() && !isInPipMode()) {
            return;
        }
        if (mShortsBackBtn != null) mShortsBackBtn.setVisibility(View.INVISIBLE);
        super.hideControlsOverlay(runAnimation);
        if (mModernChrome != null) mModernChrome.sync();
    }

    /** Modern controls belong on screen only over a regular video (full screen or strip), never in PIP. */
    boolean modernChromeAllowed() {
        return (mLayoutState == 0 || mLayoutState == 1) && !isInPipMode();
    }

    MobilePlayerStylePrefs.Style style() {
        return mStyle;
    }

    VideoPlayerGlue glue() {
        return getPlayerGlue();
    }

    UpNextRowAdapter upNextAdapter() {
        return mUpNextAdapter;
    }

    /** The current video's chapters (each a Video with startTimeMs), in order; empty if none. */
    List<Video> chapters() {
        for (int i = mSuggestionGroups.size() - 1; i >= 0; i--) {
            VideoGroup group = mSuggestionGroups.get(i);
            if (group.isChapters()) {
                return group.getVideos();
            }
        }
        return java.util.Collections.emptyList();
    }

    @Override
    public void setSeekBarSegments(List<SeekBarSegment> segments) {
        super.setSeekBarSegments(segments);
        // The Modern seek bar mirrors the Leanback one (SponsorBlock + chapter marks).
        if (mModernChrome != null) mModernChrome.setSeekBarSegments(segments);
    }

    @Override
    public void loadStoryboard() {
        super.loadStoryboard();
        // Storyboard frames for the Modern seek bar's scrub preview.
        if (mModernChrome != null) mModernChrome.loadStoryboard(getVideo(), getDurationMs());
    }

    RecyclerView upNextList() {
        return mUpNextList;
    }

    /** SponsorBlock "ask first" (#188). Shorts and the mini-player have no room for it: use the card there. */
    @Override
    public boolean showSkipPrompt(String category, long startMs, long endMs, Runnable onSkip) {
        if (mSkipPrompt == null || !modernChromeAllowed() || MiniPlayerState.isMinimised()) {
            return false;
        }
        mSkipPrompt.offer(category, startMs, endMs, onSkip);
        return true;
    }

    boolean isModernSheetOpen() {
        return mModernChrome != null && mModernChrome.isSheetOpen();
    }

    /** Back: closes the modern settings / More videos sheet if it's open. */
    boolean closeModernSheet() {
        return mModernChrome != null && mModernChrome.closeSheet();
    }

    /**
     * Notched phones (#47): the player runs full screen into the cutout area. That's fine for a
     * centred camera hole, but a corner notch or MIUI's blacked-out notch strip covers the back
     * button and the top of the video. Track the bands to avoid as the insets change.
     */
    private void initCutoutGuard(Activity activity) {
        ViewCompat.setOnApplyWindowInsetsListener(mRoot, (v, insets) -> {
            mCutoutBands = CutoutGuard.bands(activity, insets);
            mStatusBarTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            v.post(this::applyCutoutPadding);
            if (isEdgeToEdgeVideo()) {
                // Stop here: any inset passed on replaces the padding of every view below.
                View video = getView();
                if (video != null) {
                    video.setPadding(0, 0, 0, 0);
                }
                return WindowInsetsCompat.CONSUMED;
            }
            if (!isBelowStatusBar()) {
                return insets; // pass through untouched: the player's own views lay out as before
            }
            // The root is padded below the status bar, so nothing inside may inset for it again.
            // Nor may the cutout go any further. Just after full screen it can still be set, and
            // a view that takes the insets then doesn't use them up: they go on to every view
            // below and wipe its padding, so the page and the controls lose their margins (#192).
            return insets.consumeDisplayCutout().replaceSystemWindowInsets(insets.getSystemWindowInsetLeft(), 0,
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        });
        // Nor may the video inset for the navigation bar, which is nowhere near the portrait strip:
        // inside a 16:9 box that only makes the picture smaller.
        View player = getView();
        if (player != null) {
            ViewCompat.setOnApplyWindowInsetsListener(player, (v, insets) -> {
                if (!isBelowStatusBar()) {
                    return ViewCompat.onApplyWindowInsets(v, insets);
                }
                v.setPadding(0, 0, 0, 0);
                return insets.consumeSystemWindowInsets();
            });
        }
        // The tab row under the portrait player has a fixed height: grow it by the navigation bar,
        // or the inset squeezes out its icons and labels.
        if (mShortsNavBar != null) {
            int rowHeight = mShortsNavBar.getLayoutParams().height;
            ViewCompat.setOnApplyWindowInsetsListener(mShortsNavBar, (v, insets) -> {
                int bottom = isBelowStatusBar() ? insets.getSystemWindowInsetBottom() : 0;
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp.height != rowHeight + bottom) {
                    lp.height = rowHeight + bottom;
                    v.setLayoutParams(lp);
                }
                if (!isBelowStatusBar()) {
                    return ViewCompat.onApplyWindowInsets(v, insets);
                }
                v.setPadding(0, 0, 0, bottom);
                return insets.consumeSystemWindowInsets();
            });
        }
        ViewCompat.requestApplyInsets(mRoot);
    }

    /**
     * Portrait: move the whole player (strip, controls, panel) below a top band (the cutout, or the
     * status bar when it shows), minus anything a parent already fitted. Landscape: the video is letterboxed clear of a side notch anyway, so
     * only the Modern controls need to keep off the band (ModernPlayerChrome).
     */
    private void applyCutoutPadding() {
        // Posted from the insets listener: can run after the fragment has been detached (#111).
        if (mRoot == null || !isAdded()) return;
        boolean portrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        int top = 0;
        if (portrait && mCutoutBands.top > 0) {
            int[] loc = new int[2];
            mRoot.getLocationInWindow(loc);
            top = Math.max(0, mCutoutBands.top - loc[1]);
        }
        if (isBelowStatusBar()) {
            top = Math.max(top, mStatusBarTop);
        }
        if (mRoot.getPaddingTop() != top) {
            mRoot.setPadding(mRoot.getPaddingLeft(), top, mRoot.getPaddingRight(), mRoot.getPaddingBottom());
        }
        if (mModernChrome != null) {
            mModernChrome.setCutoutBands(mCutoutBands);
        }
        if (mSkipPrompt != null) {
            mSkipPrompt.setCutoutRight(mCutoutBands.right);
        }
    }

    /** Portrait with Fullscreen mode off: the status bar shows and the player sits below it. */
    private boolean isBelowStatusBar() {
        return isAdded()
                && getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT
                && !GeneralData.instance(getContext()).isFullscreenModeEnabled();
    }

    /**
     * The video fills the screen with Fullscreen mode off (#148). That mode's theme makes every view
     * inset itself, which would push the video sideways by the size of the camera hole, and make the
     * controls jump whenever the bars peek (#177). With the mode on, no view does.
     */
    private boolean isEdgeToEdgeVideo() {
        return isAdded() && getActivity() instanceof MobilePlaybackActivity
                && ((MobilePlaybackActivity) getActivity()).videoFillsScreen()
                && !GeneralData.instance(getContext()).isFullscreenModeEnabled();
    }

    /** Tap to pause: single tap plays/pauses, double tap seeks (see interceptPlayerTouch). */
    private void initTapDetector(Activity activity) {
        mTapDetector = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                togglePlaybackFromTap();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                seekFromDoubleTap(e);
                return true;
            }
        });
    }

    @Override
    protected void setBackgroundResource(int resId) {
        // Skip the overlay scrim in Shorts — only the seek bar shows, and the dim would just
        // darken the video. Belt-and-suspenders with BG_NONE in applyMobileLayout, since
        // PlaybackFragment.updatePlayerBackground re-applies this drawable on every show.
        if (mLayoutState == 2) return;
        super.setBackgroundResource(resId);
    }

    /**
     * Toggle the Leanback control row. In Shorts this is driven by setShortsChrome so the seek bar
     * auto-hides together with the action rail; toggling the row's view visibility directly avoids
     * Leanback's translate animation (which left the seek bar stuck near the top). INVISIBLE, not
     * GONE, keeps the row's layout slot so nothing reflows when it comes back.
     * <p>
     * Shorts show only the seek bar from this row (#50): the button rows and time readout are
     * hidden — play/pause is a tap on the video and the rest lives on the action rail. They come
     * back as soon as the layout leaves Shorts. INVISIBLE, not GONE: a shorter row makes the
     * Leanback grid re-align it and the seek bar jumps up towards the top of the Short. Controls
     * are inflated lazily, so this is also called from showControlsOverlay() to catch the first
     * inflate.
     */
    private void setShortsControlsVisible(boolean visible) {
        if (getView() == null) return;
        View transportRow = getView().findViewById(R.id.transport_row);
        if (transportRow != null) {
            transportRow.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        }
        applyShortsDocks();
    }

    /**
     * Classic style's exit-full-screen button at the end of the landscape control row (#47). The
     * Classic enter button lives in the portrait panel, which is hidden in landscape, so without
     * this the only way back was turning the phone (impossible with auto-rotate off). Modern has
     * its own toggle on the video.
     */
    private void updateExitFullscreenButton() {
        View root = getView();
        if (root == null) return;
        View button = root.findViewById(R.id.mobile_exit_fullscreen);
        if (button == null) return;
        // Landscape from the window's own size: mLayoutState starts at 0 before the first layout,
        // and the resources' orientation can lag behind a rotation (see PR #76).
        View decor = getActivity() != null ? getActivity().getWindow().getDecorView() : null;
        boolean landscape = (decor != null && decor.getWidth() > decor.getHeight()) || mUprightFullscreen;
        int visibility = landscape && mLayoutState == 0 && !mStyle.isModern() && !isInPipMode()
                ? View.VISIBLE : View.GONE;
        if (button.getVisibility() != visibility) button.setVisibility(visibility);
        if (!button.hasOnClickListeners()) {
            button.setOnClickListener(v -> {
                if (getActivity() instanceof MobilePlaybackActivity) {
                    ((MobilePlaybackActivity) getActivity()).toggleFullscreen();
                }
            });
        }
    }

    /**
     * Hide the Leanback button rows and time readout in Shorts, show them everywhere else. Also
     * run on every global layout (see initPanelViews): a glue rebuild (engine init on the first
     * Short, a Short→Short swipe) rebinds the row with the docks visible again, and nothing else
     * toggles the chrome until the next tap (#50).
     */
    private void applyShortsDocks() {
        if (getView() == null) return;
        int docks = mLayoutState == 2 ? View.INVISIBLE : View.VISIBLE;
        for (int id : new int[]{R.id.controls_dock, R.id.secondary_controls_dock, R.id.time_info}) {
            View dock = getView().findViewById(id);
            if (dock != null && dock.getVisibility() != docks) dock.setVisibility(docks);
        }
    }

    /**
     * Shorts (phone-width portrait): the player view runs down to the nav bar so the Leanback seek
     * bar sits right above it, like YouTube Shorts / TikTok, with the title + channel above the bar.
     * The video itself stays top-aligned in its 9:16 strip: the surface is centred in the taller
     * view, so lift it by half of the extra height. Run on every layout pass, so it follows size and
     * aspect-ratio changes. Outside Shorts (and in the tablet fit mode, where the view is already
     * strip-sized) nothing is shifted.
     */
    private void anchorSeekBarToVideo() {
        View root = getView();
        if (root == null) return;
        View video = root.findViewById(R.id.surface_root);
        if (video == null) return;
        // A pinch zoom (#85) owns the video's transform while it's zoomed in.
        if (mPinch != null && mPinch.isZoomed()) return;
        float shift = 0f;
        if (mLayoutState == 2 && !mShortsFit && root.getWidth() > 0 && root.getHeight() > 0) {
            float strip = Math.min(root.getHeight(), root.getWidth() * 16f / 9f);
            shift = (strip - root.getHeight()) / 2f;
        }
        if (video.getTranslationY() != shift) video.setTranslationY(shift);
    }

    /**
     * Show or hide the full Shorts overlay chrome: action rail + back button + the seek bar (the
     * Leanback control row minus its buttons, see setShortsControlsVisible). They all reveal and
     * auto-hide together.
     */
    private void setShortsChrome(boolean visible) {
        int vis = visible ? View.VISIBLE : View.INVISIBLE;
        if (mShortsActionRail != null) mShortsActionRail.setVisibility(vis);
        // Back button is always-visible in regular portrait; only auto-hide it in Shorts.
        if (mShortsBackBtn != null && mLayoutState == 2) mShortsBackBtn.setVisibility(vis);
        if (mLayoutState == 2) setShortsControlsVisible(visible);
    }

    /**
     * Reveal the Shorts overlay chrome, then auto-hide after 3 seconds — but only when the player
     * UI auto-hide setting is enabled. When it's set to "Never" (timeout 0) the chrome stays put.
     * No-op outside Shorts.
     */
    private void revealShortsChrome() {
        if (mLayoutState != 2) return;
        // A Short→Short swipe rebuilds the glue with everything visible and skips applyMobileLayout
        // (same layout state), so re-hide the strip decor (title/quality/date) on every reveal.
        applyOverlayDecorVisibility(true);
        setShortsChrome(true);
        mChromeHandler.removeCallbacks(mHideShortsChr);
        if (PlayerData.instance(getContext()).getUiHideTimeoutSec() > 0 && !isScreenReaderActive()) {
            mChromeHandler.postDelayed(mHideShortsChr, 3000);
        }
    }

    /**
     * A tap on the video area. The first tap waits one double-tap window: if a second tap lands in
     * it, that's a like (heart burst, never an unlike); otherwise it toggles pause as before.
     */
    private void onShortsTapUp(float x, float y) {
        long now = android.os.SystemClock.uptimeMillis();
        boolean doubleTap = now - mLastShortsTapTime <= ViewConfiguration.getDoubleTapTimeout();
        mLastShortsTapTime = now;
        mChromeHandler.removeCallbacks(mPendingShortsTap);
        if (!doubleTap) {
            mChromeHandler.postDelayed(mPendingShortsTap, ViewConfiguration.getDoubleTapTimeout());
            return;
        }
        if (getButtonState(R.id.action_thumbs_up) != PlayerUI.BUTTON_ON) {
            PlaybackPresenter.instance(getContext())
                    .onButtonClicked(R.id.action_thumbs_up, PlayerUI.BUTTON_OFF);
        }
        showShortsHeart(x, y);
    }

    /** Heart burst at the tap point (screen coordinates). */
    private void showShortsHeart(float rawX, float rawY) {
        if (mRoot == null) return;
        int[] loc = new int[2];
        mRoot.getLocationOnScreen(loc);
        float x = rawX - loc[0];
        float y = rawY - loc[1];
        int size = (int) (96 * getResources().getDisplayMetrics().density);
        ImageView heart = new ImageView(requireContext());
        heart.setImageResource(R.drawable.ic_shorts_heart);
        heart.setColorFilter(0xFFFF3B5C);
        heart.setLayoutParams(new ViewGroup.LayoutParams(size, size));
        heart.setX(x - size / 2f);
        heart.setY(y - size / 2f);
        heart.setScaleX(0.4f);
        heart.setScaleY(0.4f);
        heart.setAlpha(1f);
        if (VERSION.SDK_INT >= 21) {
            heart.setElevation(64f);
        }
        mRoot.addView(heart);
        heart.animate().scaleX(1.2f).scaleY(1.2f).setDuration(220)
                .withEndAction(() -> heart.animate().alpha(0f).scaleX(1.4f).scaleY(1.4f)
                        .setStartDelay(150).setDuration(250)
                        .withEndAction(() -> mRoot.removeView(heart)).start())
                .start();
    }

    /** Tap on the video area: toggle play/pause and flash the indicator icon. */
    private void onShortsTap() {
        boolean wasPlaying = isPlaying();
        // setPlayWhenReady drives the ExoPlayer engine directly (same path the landscape
        // transport play/pause button uses) — onPlayClicked/onPauseClicked only notify
        // listeners and don't actually toggle the engine.
        setPlayWhenReady(!wasPlaying);
        showShortsPlayPauseIcon(!wasPlaying);
    }

    /** Flash the play/pause indicator icon briefly, then fade it out. */
    private void showShortsPlayPauseIcon(boolean isPlay) {
        if (mShortsPlayPauseBtn == null) return;
        mShortsPlayPauseBtn.setImageResource(
                isPlay ? R.drawable.ic_shorts_play : R.drawable.ic_shorts_pause);
        mShortsPlayPauseBtn.setAlpha(1f);
        mShortsPlayPauseBtn.setVisibility(View.VISIBLE);
        mShortsPlayPauseBtn.animate().cancel();
        mShortsPlayPauseBtn.animate()
                .alpha(0f).setDuration(600).setStartDelay(600)
                .withEndAction(() -> {
                    mShortsPlayPauseBtn.setVisibility(View.INVISIBLE);
                    mShortsPlayPauseBtn.setAlpha(1f);
                }).start();
    }

    /** Navigate to a browse section and close the Shorts player. */
    private void navigateToSection(int sectionType) {
        BrowsePresenter.instance(getContext()).selectSection(sectionType);
        requireActivity().onBackPressed();
    }

    /** Slide the "You" profile sheet up from the bottom. */
    private void openShortsProfileSheet() {
        if (mShortsProfileSheet == null || mShortsProfileScrim == null) return;
        if (mShortsProfileSheet.getVisibility() == View.VISIBLE) return;

        // Populate account header.
        try {
            Account account = YouTubeServiceManager.instance().getSignInService().getSelectedAccount();
            TextView nameView = mShortsProfileSheet.findViewById(R.id.profile_name);
            TextView emailView = mShortsProfileSheet.findViewById(R.id.profile_email);
            ImageView avatarView = mShortsProfileSheet.findViewById(R.id.profile_avatar);
            if (account != null) {
                if (nameView != null)
                    nameView.setText(account.getName() != null ? account.getName() : nameView.getContext().getString(R.string.mobile_account_default));
                if (emailView != null)
                    emailView.setText(account.getEmail() != null ? account.getEmail() : "");
                if (avatarView != null && account.getAvatarImageUrl() != null) {
                    Glide.with(this).load(account.getAvatarImageUrl()).circleCrop().into(avatarView);
                }
            }
        } catch (Exception ignored) {}

        mShortsProfileScrim.setAlpha(0f);
        mShortsProfileScrim.setVisibility(View.VISIBLE);
        mShortsProfileScrim.animate().alpha(1f).setDuration(200).start();

        mShortsProfileSheet.setVisibility(View.VISIBLE);
        mShortsProfileSheet.post(() -> {
            int h = mShortsProfileSheet.getHeight();
            if (h > 0) {
                mShortsProfileSheet.setTranslationY(h);
                mShortsProfileSheet.animate().translationY(0).setDuration(250).start();
            }
        });
    }

    /** Slide the "You" profile sheet back down and hide it. */
    private void closeShortsProfileSheet() {
        if (mShortsProfileSheet == null || mShortsProfileScrim == null) return;
        if (mShortsProfileSheet.getVisibility() != View.VISIBLE) return;

        mShortsProfileScrim.animate().alpha(0f).setDuration(200)
                .withEndAction(() -> mShortsProfileScrim.setVisibility(View.GONE)).start();

        int h = mShortsProfileSheet.getHeight();
        mShortsProfileSheet.animate().translationY(h > 0 ? h : 500).setDuration(200)
                .withEndAction(() -> {
                    mShortsProfileSheet.setVisibility(View.GONE);
                    mShortsProfileSheet.setTranslationY(0);
                }).start();
    }

    /**
     * Slide the "Save to playlist" panel up from the bottom for the video currently on screen,
     * fetching its playlist membership. Mirrors {@link #openShortsProfileSheet()}; the row list
     * height is capped in {@link #capShortsPlaylistScrollHeight()} once the rows are populated.
     */
    private void openShortsPlaylistSheet() {
        if (mShortsPlaylistSheet == null || mShortsPlaylistScrim == null) return;
        if (mShortsPlaylistSheet.getVisibility() == View.VISIBLE) return;

        closeShortsProfileSheet();

        Video video = PlaybackPresenter.instance(getContext()).getVideo();
        if (video == null || video.videoId == null) return;

        if (mShortsPlaylistList != null) mShortsPlaylistList.removeAllViews();
        if (mShortsPlaylistEmpty != null) mShortsPlaylistEmpty.setVisibility(View.GONE);
        if (mShortsPlaylistScroll != null) {
            ViewGroup.LayoutParams params = mShortsPlaylistScroll.getLayoutParams();
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            mShortsPlaylistScroll.setLayoutParams(params);
        }

        mShortsPlaylistScrim.setAlpha(0f);
        mShortsPlaylistScrim.setVisibility(View.VISIBLE);
        mShortsPlaylistScrim.animate().alpha(1f).setDuration(200).start();

        mShortsPlaylistSheet.setVisibility(View.VISIBLE);
        mShortsPlaylistSheet.post(() -> {
            int h = mShortsPlaylistSheet.getHeight();
            if (h > 0) {
                mShortsPlaylistSheet.setTranslationY(h);
                mShortsPlaylistSheet.animate().translationY(0).setDuration(250).start();
            }
        });

        mPlaylistsVideoId = video.videoId;
        RxHelper.disposeActions(mPlaylistsAction);
        MediaItemService itemService = YouTubeServiceManager.instance().getMediaItemService();
        if (itemService == null) return;

        final String fetchId = video.videoId;
        mPlaylistsAction = RxHelper.execute(
                itemService.getPlaylistsInfoObserve(fetchId),
                (List<PlaylistInfo> playlistInfos) -> {
                    if (!isAdded() || !TextUtils.equals(fetchId, mPlaylistsVideoId)) return;
                    populateShortsPlaylistRows(video, playlistInfos);
                },
                error -> {});
    }

    /** Slide the "Save to playlist" panel back down and hide it. */
    private void closeShortsPlaylistSheet() {
        if (mShortsPlaylistSheet == null || mShortsPlaylistScrim == null) return;
        if (mShortsPlaylistSheet.getVisibility() != View.VISIBLE) return;

        mShortsPlaylistScrim.animate().alpha(0f).setDuration(200)
                .withEndAction(() -> mShortsPlaylistScrim.setVisibility(View.GONE)).start();

        int h = mShortsPlaylistSheet.getHeight();
        mShortsPlaylistSheet.animate().translationY(h > 0 ? h : 500).setDuration(200)
                .withEndAction(() -> {
                    mShortsPlaylistSheet.setVisibility(View.GONE);
                    mShortsPlaylistSheet.setTranslationY(0);
                }).start();
    }

    /** Build one checkbox row per playlist and cap the panel's height once populated. */
    private void populateShortsPlaylistRows(Video video, List<PlaylistInfo> playlistInfos) {
        if (mShortsPlaylistList == null) return;
        mShortsPlaylistList.removeAllViews();

        if (playlistInfos == null || playlistInfos.isEmpty()) {
            if (mShortsPlaylistEmpty != null) mShortsPlaylistEmpty.setVisibility(View.VISIBLE);
            return;
        }
        if (mShortsPlaylistEmpty != null) mShortsPlaylistEmpty.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(getContext());
        for (PlaylistInfo info : playlistInfos) {
            View row = inflater.inflate(R.layout.mobile_shorts_playlist_row, mShortsPlaylistList, false);
            CheckBox checkBox = row.findViewById(R.id.playlist_row_checkbox);
            TextView title = row.findViewById(R.id.playlist_row_title);
            if (title != null) title.setText(info.getTitle());
            if (checkBox != null) checkBox.setChecked(
                    PlaylistState.contains(video, info.getPlaylistId(), info.isSelected()));
            row.setOnClickListener(v -> {
                boolean newState = checkBox == null || !checkBox.isChecked();
                if (checkBox != null) checkBox.setChecked(newState);
                AppDialogUtil.toggleVideoInPlaylist(getContext(), video, null, info, newState);
            });
            mShortsPlaylistList.addView(row);
        }

        mShortsPlaylistSheet.post(this::capShortsPlaylistScrollHeight);
    }

    /**
     * Caps the panel to the space between the bottom of the video and the top of the nav bar, so
     * it never grows up over the video. In the regular portrait strip (state 1) the video is a
     * 16:9 box at the top, leaving a tall below-video area; in Shorts (state 2) the video fills the
     * screen, so the top boundary falls back to the screen top (the panel may overlay the video,
     * matching the "You" sheet). Once the row list would exceed the cap it scrolls internally
     * instead of pushing the panel taller.
     */
    private void capShortsPlaylistScrollHeight() {
        if (mShortsPlaylistSheet == null || mShortsPlaylistScroll == null || mShortsNavBar == null) return;

        // nav bar top and video bottom are both measured relative to the shared parent (mRoot).
        int navBarTop = mShortsNavBar.getTop();

        int topBoundary = 0; // Shorts: allow the panel up to the screen top.
        if (mLayoutState == 1) {
            View videoView = getView();
            if (videoView != null) {
                topBoundary = videoView.getBottom(); // regular portrait: keep it below the video.
            }
        }

        int availableForSheet = navBarTop - topBoundary;
        int fixedChrome = mShortsPlaylistSheet.getHeight() - mShortsPlaylistScroll.getHeight();
        int availableForScroll = availableForSheet - fixedChrome;

        ViewGroup.LayoutParams params = mShortsPlaylistScroll.getLayoutParams();
        if (availableForScroll > 0 && mShortsPlaylistScroll.getHeight() > availableForScroll) {
            params.height = availableForScroll;
        } else {
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        }
        mShortsPlaylistScroll.setLayoutParams(params);
    }

    /** Full-screen height used as the page stride and poster park distance. */
    private int shortsPageHeight() {
        if (mRoot != null && mRoot.getHeight() > 0) return mRoot.getHeight();
        return getView() != null ? getView().getHeight() : 0;
    }

    /**
     * Apply a logical drag offset {@code d} to the whole pager (null-safe):
     * the current page sits at {@code d}, the next poster one screen below at {@code screenH + d},
     * the previous poster one screen above at {@code -screenH + d}.
     */
    private void setShortsPageTranslation(float d) {
        int screenH = shortsPageHeight();
        if (mVideoPageViews != null) {
            for (View v : mVideoPageViews) {
                if (v == null) continue;
                v.animate().cancel(); // a snap must win over any in-flight commit animation
                v.setTranslationY(d);
            }
        }
        if (mShortsNextPoster != null) {
            mShortsNextPoster.animate().cancel();
            mShortsNextPoster.setTranslationY(screenH + d);
        }
        if (mShortsPrevPoster != null) {
            mShortsPrevPoster.animate().cancel();
            mShortsPrevPoster.setTranslationY(-screenH + d);
        }
    }

    /** Animate the whole pager to logical drag offset {@code d}. Callback fires once, at the end. */
    private void animateShortsPageTo(float d, Runnable onEnd) {
        int screenH = shortsPageHeight();
        boolean firedCallback = false;
        if (mVideoPageViews != null) {
            for (View v : mVideoPageViews) {
                if (v == null) continue;
                v.animate().cancel();
                android.view.ViewPropertyAnimator anim = v.animate().translationY(d).setDuration(250);
                if (onEnd != null && !firedCallback) {
                    anim.withEndAction(onEnd);
                    firedCallback = true;
                }
                anim.start();
            }
        }
        animatePoster(mShortsNextPoster, screenH + d);
        animatePoster(mShortsPrevPoster, -screenH + d);
    }

    private void animatePoster(View poster, float target) {
        if (poster == null) return;
        poster.animate().cancel();
        poster.animate().translationY(target).setDuration(250).start();
    }

    /** Load the prev/next Short thumbnails and reveal the posters for the duration of a drag. */
    private void prepareShortsPosters() {
        SuggestionsController sc =
                PlaybackPresenter.instance(getContext()).getController(SuggestionsController.class);
        loadPoster(mShortsNextPoster, shortsNextTarget());
        loadPoster(mShortsPrevPoster, shortsPreviousTarget());
    }

    /** False while there's no Short to swipe on to: the page springs back instead (#147). */
    private boolean hasShortsNextTarget() {
        if (shortsNextTarget() != null) return true;
        SuggestionsController sc =
                PlaybackPresenter.instance(getContext()).getController(SuggestionsController.class);
        if (sc != null) sc.retryNextShort(); // #153: don't dead-end, look further down the feed for the next swipe
        return false;
    }

    /**
     * The Short a swipe forward leads to, or null when there is none. After a swipe back that is
     * the Short just left; the queue can't be relied on for it (#158).
     */
    private Video shortsNextTarget() {
        Video watched = mShortsHistory.next();
        if (watched != null) return watched;

        SuggestionsController sc =
                PlaybackPresenter.instance(getContext()).getController(SuggestionsController.class);
        return sc != null ? sc.getNext() : null;
    }

    /** The Short a swipe back leads to, or null when there is none. */
    private Video shortsPreviousTarget() {
        Video watched = mShortsHistory.previous();
        if (watched != null) return watched;

        // First Short of the session: the one before it in the feed or the queue.
        SuggestionsController sc =
                PlaybackPresenter.instance(getContext()).getController(SuggestionsController.class);
        Video earlier = sc != null ? sc.getPrevious() : null;
        // The queue is reordered by swiping back, so it can offer one already watched: that would
        // bounce between the same Shorts.
        return earlier != null && earlier.isShorts && !mShortsHistory.seen(earlier.videoId) ? earlier : null;
    }

    private void loadPoster(ImageView poster, Video video) {
        if (poster == null) return;
        String url = video != null ? video.getCardImageUrl() : null;
        if (url != null) {
            poster.animate().cancel();
            poster.setAlpha(1f);
            poster.setVisibility(View.VISIBLE);
            Glide.with(this).load(url).into(poster);
        } else {
            poster.setVisibility(View.INVISIBLE);
            poster.setImageDrawable(null);
        }
    }

    private void hideShortsPosters() {
        if (mShortsNextPoster != null) {
            mShortsNextPoster.setVisibility(View.INVISIBLE);
            mShortsNextPoster.setImageDrawable(null);
        }
        if (mShortsPrevPoster != null) {
            mShortsPrevPoster.setVisibility(View.INVISIBLE);
            mShortsPrevPoster.setImageDrawable(null);
        }
    }

    /** On finger release, commit to next/prev or spring back based on drag distance. */
    private void onShortsSwipeReleased(float dy) {
        int screenH = shortsPageHeight();
        float thresh = screenH * 0.15f;
        if (dy < -thresh && hasShortsNextTarget()) {
            mLastSwipeDirection = 1;
            animateShortsPageTo(-screenH, null); // current page exits up, next poster fills screen
            commitShortsNavigation(true);
        } else if (dy > thresh && shortsPreviousTarget() != null) {
            mLastSwipeDirection = -1;
            animateShortsPageTo(screenH, null); // current page exits down, prev poster fills screen
            commitShortsNavigation(false);
        } else {
            // Below threshold: spring back and drop the posters once we're home.
            animateShortsPageTo(0, this::hideShortsPosters);
        }
    }

    private void commitShortsNavigation(boolean next) {
        Video current = PlaybackPresenter.instance(getContext()).getVideo();
        mSwipeFromVideoId = current != null ? current.videoId : null;
        if (next) {
            Video watched = mShortsHistory.next();
            if (watched != null) {
                PlaybackPresenter.instance(getContext()).onNewVideo(watched); // back where we swiped from (#158)
            } else {
                PlaybackPresenter.instance(getContext()).onNextClicked();
            }
        } else {
            Video target = shortsPreviousTarget();
            mShortsHistory.markBack();
            PlaybackPresenter.instance(getContext()).onNewVideo(target);
        }
        awaitShortsFrame();
    }

    /** Snap the page views (video surface + chrome) back to centre — posters are left untouched. */
    private void resetPageViewsToZero() {
        if (mVideoPageViews == null) return;
        for (View v : mVideoPageViews) {
            if (v == null) continue;
            v.animate().cancel();
            v.setTranslationY(0);
        }
    }

    /**
     * Keep the incoming poster covering the loading surface until the new Short is actually
     * playing (ExoPlayer reports isPlaying only once the first frame is rendered), then reveal
     * the live video. A timeout guards against a play signal that never comes.
     */
    private void awaitShortsFrame() {
        mAwaitingShortsFrame = true;
        mChromeHandler.removeCallbacks(mShortsFramePoll);
        mChromeHandler.removeCallbacks(mShortsFrameTimeout);
        mChromeHandler.postDelayed(mShortsFramePoll, SHORTS_FRAME_POLL_MS);
        mChromeHandler.postDelayed(mShortsFrameTimeout, SHORTS_FRAME_TIMEOUT_MS);
    }

    private final Runnable mShortsFramePoll = new Runnable() {
        @Override
        public void run() {
            if (!mAwaitingShortsFrame) return;
            Video v = PlaybackPresenter.instance(getContext()).getVideo();
            boolean switched = v != null && v.videoId != null
                    && !v.videoId.equals(mSwipeFromVideoId);
            if (switched && isPlaying()) {
                finishShortsTransition();
            } else {
                mChromeHandler.postDelayed(this, SHORTS_FRAME_POLL_MS);
            }
        }
    };

    private final Runnable mShortsFrameTimeout = () -> {
        Video v = PlaybackPresenter.instance(getContext()).getVideo();
        if (v == null || TextUtils.equals(v.videoId, mSwipeFromVideoId)) {
            // Nothing new arrived: bring the current Short back on screen.
            mLastSwipeDirection = 0;
            resetPageViewsToZero();
        }
        finishShortsTransition();
    };

    // Covers the black frame at position 0 that occurs when a Short loops via PLAYBACK_MODE_ONE.
    // In 31.94 upstream changed setPositionMs(100) → setPositionMs(0); the seek briefly blanks
    // the surface. We intercept setPositionMs, show a poster, and remove it once rendering resumes.
    @Override
    public void setPositionMs(long positionMs) {
        if (mLayoutState == 2 && positionMs < 500L
                && !mAwaitingShortsFrame && !mAwaitingShortsLoop) {
            Video current = PlaybackPresenter.instance(getContext()).getVideo();
            loadPoster(mShortsNextPoster, current);
            awaitShortsLoopFrame();
        }
        super.setPositionMs(positionMs);
    }

    private void awaitShortsLoopFrame() {
        mAwaitingShortsLoop = true;
        mChromeHandler.removeCallbacks(mShortsLoopPoll);
        mChromeHandler.removeCallbacks(mShortsLoopTimeout);
        mChromeHandler.postDelayed(mShortsLoopPoll, SHORTS_FRAME_POLL_MS);
        mChromeHandler.postDelayed(mShortsLoopTimeout, SHORTS_FRAME_TIMEOUT_MS);
    }

    private final Runnable mShortsLoopPoll = new Runnable() {
        @Override
        public void run() {
            if (!mAwaitingShortsLoop) return;
            if (isPlaying() && getPositionMs() > 50) {
                finishShortsLoop();
            } else {
                mChromeHandler.postDelayed(this, SHORTS_FRAME_POLL_MS);
            }
        }
    };

    private final Runnable mShortsLoopTimeout = this::finishShortsLoop;

    private void finishShortsLoop() {
        mAwaitingShortsLoop = false;
        mChromeHandler.removeCallbacks(mShortsLoopPoll);
        mChromeHandler.removeCallbacks(mShortsLoopTimeout);
        fadeOutPoster(mShortsNextPoster);
    }

    /** New Short is rendering (or timed out): fade the covering poster away and warm the next one. */
    private void finishShortsTransition() {
        mAwaitingShortsFrame = false;
        mChromeHandler.removeCallbacks(mShortsFramePoll);
        mChromeHandler.removeCallbacks(mShortsFrameTimeout);
        fadeOutPoster(mShortsNextPoster);
        fadeOutPoster(mShortsPrevPoster);
        // The swipe hid the chrome + seek bar; bring them back for the freshly-loaded Short and
        // restart the auto-hide cycle (no-op if the overlay isn't in Shorts mode anymore).
        revealShortsChrome();
        warmNextShort();
    }

    private void fadeOutPoster(ImageView poster) {
        if (poster == null || poster.getVisibility() != View.VISIBLE) return;
        poster.animate().cancel();
        poster.animate().alpha(0f).setDuration(150).withEndAction(() -> {
            poster.setVisibility(View.INVISIBLE);
            poster.setImageDrawable(null);
            poster.setAlpha(1f);
        }).start();
    }

    /**
     * Pre-fetch the next Short's format info so the following swipe loads faster. The format-info
     * cache is single-slot, so we only warm the most-likely direction (next).
     */
    private void warmNextShort() {
        SuggestionsController sc =
                PlaybackPresenter.instance(getContext()).getController(SuggestionsController.class);
        Video next = sc != null ? sc.getNext() : null;
        if (next != null) {
            MediaServiceManager.instance().loadFormatInfo(next, info -> {});
        }
    }

    /**
     * The overlay's metadata block (title/views/date over the video) duplicates the header below
     * the strip, and the quality badge + clock collide with the buttons in the narrow strip —
     * hide all three there; landscape full-screen keeps them (no header exists).
     */
    private void applyOverlayDecorVisibility(boolean strip) {
        if (getActivity() == null) {
            return;
        }
        // Modern styles show their own title/time, so the Leanback ones go in landscape too (#46).
        boolean hide = strip || mStyle.isModern();
        for (int id : new int[]{R.id.controls_card, R.id.quality_info, R.id.date_time}) {
            View view = getActivity().findViewById(id);
            if (view != null) {
                view.setVisibility(hide ? View.GONE : View.VISIBLE);
            }
        }
    }

    /**
     * Trim/restore the control rows for the current mode. The glue is recreated with the full
     * action set on every engine init, so re-apply whenever the instance or the mode changes.
     */
    private void syncCompactControls(boolean compact) {
        VideoPlayerGlue glue = getPlayerGlue();
        if (glue != null && (glue != mLastGlue || compact != mLastCompact || mStyle != mLastStyle)) {
            // Modern styles hide the row but keep the full action set: the settings sheet lists it.
            glue.setCompactControls(compact && !mStyle.isModern());
            mLastGlue = glue;
            mLastCompact = compact;
            mLastStyle = mStyle;
        }
    }

    private boolean isInPipMode() {
        Activity activity = getActivity();
        return VERSION.SDK_INT >= VERSION_CODES.N && activity != null && activity.isInPictureInPictureMode();
    }

    /** Screen wider than ~10:16, where a full-width 9:16 Shorts strip no longer fits (#30). */
    private boolean isWidePortrait() {
        Configuration config = getResources().getConfiguration();
        return config.screenWidthDp * 16 > config.screenHeightDp * 10;
    }

    /**
     * The panel views are siblings of this fragment in the activity layout and don't exist yet
     * while the fragment itself is being inflated — resolve them lazily.
     */
    private boolean initPanelViews() {
        if (mPanel != null) {
            return true;
        }

        Activity activity = getActivity();
        if (activity == null) {
            return false;
        }

        mRoot = activity.findViewById(R.id.mobile_playback_root);
        mPanel = activity.findViewById(R.id.mobile_below_video_panel);
        mTitleView = activity.findViewById(R.id.mobile_video_title);
        mExpandView = activity.findViewById(R.id.mobile_video_expand);
        mFullscreenBtn = activity.findViewById(R.id.mobile_video_fullscreen);
        if (mFullscreenBtn != null) {
            mFullscreenBtn.setOnClickListener(v -> {
                if (getActivity() instanceof MobilePlaybackActivity) {
                    ((MobilePlaybackActivity) getActivity()).toggleFullscreen();
                }
            });
        }
        mSettingsBtn = activity.findViewById(R.id.mobile_video_settings);
        if (mSettingsBtn != null) {
            mSettingsBtn.setOnClickListener(v -> openAppSettings());
            updateSettingsButton();
        }
        mDescriptionView = activity.findViewById(R.id.mobile_video_description);
        mInfoView = activity.findViewById(R.id.mobile_video_info);
        mBellBtn = activity.findViewById(R.id.mobile_video_bell_btn);
        mLinkCards = activity.findViewById(R.id.mobile_video_link_cards);
        mChannelView = activity.findViewById(R.id.mobile_video_channel);
        mSubsView = activity.findViewById(R.id.mobile_video_subs);
        mViewsView = activity.findViewById(R.id.mobile_video_views);
        mUpNextList = activity.findViewById(R.id.mobile_up_next_list);

        if (mPanel == null || mRoot == null) {
            mPanel = null;
            return false;
        }

        // Keep the Shorts button rows and strip decor (title/quality/date) hidden across glue
        // rebuilds (#50). Outside Shorts both are handled by the layout/overlay paths already.
        mRoot.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            anchorSeekBarToVideo();
            updateExitFullscreenButton(); // the control row is inflated lazily and rebound by glue rebuilds
            if (mLayoutState != 2) return;
            applyShortsDocks();
            applyOverlayDecorVisibility(true);
        });

        View titleRow = activity.findViewById(R.id.mobile_video_title_row);
        titleRow.setOnClickListener(v ->
                setDescriptionExpanded(mDescriptionView.getVisibility() != View.VISIBLE));
        // Long descriptions scroll inside the text view instead of pushing the list away.
        mDescriptionView.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        // Tap collapses, but a drag-to-scroll must not: a plain OnClickListener also fires after a
        // scroll gesture (ScrollingMovementMethod doesn't consume the ACTION_UP), so the opened
        // description closed as soon as the user scrolled it. Only collapse on a real tap.
        final int touchSlop = android.view.ViewConfiguration.get(activity).getScaledTouchSlop();
        final float[] downXY = new float[2];
        final boolean[] moved = new boolean[1];
        final ClickableSpan[] downSpan = new ClickableSpan[1];
        mDescriptionView.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downXY[0] = event.getX();
                    downXY[1] = event.getY();
                    moved[0] = false;
                    downSpan[0] = TextLinks.spanAt(mDescriptionView, event);
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (Math.abs(event.getX() - downXY[0]) > touchSlop
                            || Math.abs(event.getY() - downXY[1]) > touchSlop) {
                        moved[0] = true;
                    }
                    break;
                case android.view.MotionEvent.ACTION_UP:
                    if (!moved[0]) {
                        // A tap on a link opens it; a tap anywhere else collapses the box.
                        if (downSpan[0] != null && downSpan[0] == TextLinks.spanAt(mDescriptionView, event)) {
                            downSpan[0].onClick(mDescriptionView);
                        } else {
                            setDescriptionExpanded(false);
                        }
                    }
                    break;
                default:
                    break;
            }
            return false; // let the text view keep scrolling
        });

        if (mInfoView != null) {
            mInfoView.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                    ClickableSpan span = TextLinks.spanAt(mInfoView, event);
                    if (span != null) {
                        span.onClick(mInfoView);
                    } else {
                        setDescriptionExpanded(mDescriptionView.getVisibility() != View.VISIBLE);
                    }
                }
                return true;
            });
        }
        if (mBellBtn != null) {
            mBellBtn.setOnClickListener(v -> showBellDialog());
        }

        mUpNextAdapter = new UpNextRowAdapter(
                video -> PlaybackPresenter.instance(getContext()).onSuggestionItemClicked(video),
                // Same video menu as the TV suggestions row (PlayerUIController), which also
                // keeps the playback-queue row in sync on Add to queue / Play next.
                video -> PlaybackPresenter.instance(getContext()).onSuggestionItemLongClicked(video));
        mUpNextList.setLayoutManager(new LinearLayoutManager(getContext()));
        mUpNextList.setAdapter(mUpNextAdapter);

        View channelRow = activity.findViewById(R.id.mobile_video_channel_row);
        if (channelRow != null) {
            channelRow.setOnClickListener(v -> {
                Video current = PlaybackPresenter.instance(getContext()).getVideo();
                if (current != null && !current.isLocal) ChannelPresenter.instance(getContext()).openChannel(current);
            });
        }

        mPortraitAvatarView = activity.findViewById(R.id.mobile_video_channel_avatar);
        mPortraitLikeBtn = activity.findViewById(R.id.mobile_video_like_btn);
        mPortraitDislikeBtn = activity.findViewById(R.id.mobile_video_dislike_btn);
        if (mPortraitLikeBtn != null) {
            mPortraitLikeBtn.setOnClickListener(v ->
                    PlaybackPresenter.instance(getContext())
                            .onButtonClicked(R.id.action_thumbs_up,
                                    currentButtonState(R.id.action_thumbs_up)));
        }
        if (mPortraitDislikeBtn != null) {
            mPortraitDislikeBtn.setOnClickListener(v ->
                    PlaybackPresenter.instance(getContext())
                            .onButtonClicked(R.id.action_thumbs_down,
                                    currentButtonState(R.id.action_thumbs_down)));
        }

        // Actions under the video. They go straight to the presenter, so they work whether or not
        // the matching button is enabled in the user's "Setup player buttons" list.
        mPortraitSubscribeBtn = activity.findViewById(R.id.mobile_video_subscribe_btn);
        bindPanelAction(activity, R.id.mobile_video_subscribe_btn, R.id.action_subscribe);
        View shareBtn = activity.findViewById(R.id.mobile_video_share_btn);
        if (shareBtn != null) {
            shareBtn.setOnClickListener(v -> MobileShareDialog.show(activity)); // "start at" option (#83)
        }
        bindPanelAction(activity, R.id.mobile_video_save_btn, R.id.action_playlist_add);
        bindPanelAction(activity, R.id.mobile_video_queue_btn, R.id.action_playback_queue);
        bindPanelAction(activity, R.id.mobile_video_comments_card, R.id.action_chat);

        initShortsViews(activity);
        initAccessibility(activity);
        mModernChrome = ModernPlayerChrome.create(this, activity);
        mGoLive = GoLiveButton.create(this, activity);
        mSkipPrompt = SkipPrompt.create(this, activity);
        initTapDetector(activity);
        mSwipe = SwipeGestures.create(activity);
        mPinch = PinchZoom.create(activity, mPinchTarget);
        mHoldSpeed = HoldSpeed.create(activity, mHoldSpeedHost);
        initCutoutGuard(activity);

        return true;
    }

    private void initAccessibility(Activity activity) {
        View video = activity.findViewById(R.id.mobile_a11y_video);
        if (video == null) {
            return;
        }
        ViewCompat.setAccessibilityDelegate(video, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setContentDescription(getString(mLayoutState == 2
                        ? R.string.mobile_a11y_video_short : R.string.mobile_a11y_video));
                info.setClickable(true);
                info.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            }

            @Override
            public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) {
                    return super.performAccessibilityAction(host, action, args);
                }
                onAccessibilityVideoClick();
                return true;
            }
        });
    }

    private void onAccessibilityVideoClick() {
        if (mLayoutState == 2) {
            boolean play = !getPlayWhenReady();
            setPlayWhenReady(play);
            showShortsPlayPauseIcon(play);
            revealShortsChrome();
        } else if (isOverlayShown()) {
            mForceHideControls = true;
            hideControlsOverlay(true);
            mForceHideControls = false;
        } else {
            showControlsOverlay(true);
        }
    }

    private boolean isScreenReaderActive() {
        AccessibilityManager manager = getContext() != null
                ? (AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE) : null;
        return manager != null && manager.isTouchExplorationEnabled();
    }

    private void bindPanelAction(Activity activity, int viewId, int actionId) {
        View view = activity.findViewById(viewId);
        if (view != null) {
            view.setOnClickListener(v ->
                    PlaybackPresenter.instance(getContext()).onButtonClicked(actionId, currentButtonState(actionId)));
        }
    }

    private void initShortsViews(Activity activity) {
        mShortsActionRail = activity.findViewById(R.id.mobile_shorts_action_rail);
        mShortsBackBtn = activity.findViewById(R.id.mobile_shorts_back_btn);
        mShortsInfoBar = activity.findViewById(R.id.mobile_shorts_info_bar);
        mShortsTitleView = activity.findViewById(R.id.shorts_bar_title);
        mShortsChannelView = activity.findViewById(R.id.shorts_bar_channel);

        if (mShortsActionRail != null) {
            mShortsLikeBtn = mShortsActionRail.findViewById(R.id.mobile_shorts_like_btn);
            mShortsLikeCount = mShortsActionRail.findViewById(R.id.mobile_shorts_like_count);
            mShortsDislikeBtn = mShortsActionRail.findViewById(R.id.mobile_shorts_dislike_btn);
            mShortsCommentsBtn = mShortsActionRail.findViewById(R.id.mobile_shorts_comments_btn);
            mShortsCommentsCount = mShortsActionRail.findViewById(R.id.mobile_shorts_comments_count);
            mShortsChannelBtn = mShortsActionRail.findViewById(R.id.mobile_shorts_channel_btn);

            if (mShortsLikeBtn != null) {
                // Pass the CURRENT state so the controller toggles correctly (BUTTON_ON -> remove).
                mShortsLikeBtn.setOnClickListener(v ->
                        PlaybackPresenter.instance(getContext())
                                .onButtonClicked(R.id.action_thumbs_up, currentButtonState(R.id.action_thumbs_up)));
            }
            if (mShortsDislikeBtn != null) {
                mShortsDislikeBtn.setOnClickListener(v ->
                        PlaybackPresenter.instance(getContext())
                                .onButtonClicked(R.id.action_thumbs_down, currentButtonState(R.id.action_thumbs_down)));
            }
            if (mShortsCommentsBtn != null) {
                // Comments are triggered via the chat action (CommentsController listens for action_chat).
                mShortsCommentsBtn.setOnClickListener(v ->
                        PlaybackPresenter.instance(getContext()).onButtonClicked(R.id.action_chat, 0));
            }
            if (mShortsChannelBtn != null) {
                mShortsChannelBtn.setOnClickListener(v ->
                        PlaybackPresenter.instance(getContext()).onButtonClicked(R.id.action_channel, 0));
            }
        }

        // Back button: dismiss an open sheet if any, otherwise exit the player.
        if (mShortsBackBtn != null) {
            mShortsBackBtn.setOnClickListener(v -> {
                if (mShortsProfileSheet != null
                        && mShortsProfileSheet.getVisibility() == View.VISIBLE) {
                    closeShortsProfileSheet();
                } else if (mShortsPlaylistSheet != null
                        && mShortsPlaylistSheet.getVisibility() == View.VISIBLE) {
                    closeShortsPlaylistSheet();
                } else {
                    requireActivity().onBackPressed();
                }
            });
        }

        // Centred play/pause indicator (ImageView — visual only, not tappable directly).
        mShortsPlayPauseBtn = activity.findViewById(R.id.mobile_shorts_play_pause_btn);

        // Bottom navigation bar.
        mShortsNavBar = activity.findViewById(R.id.mobile_shorts_nav_bar);
        if (mShortsNavBar != null) {
            // Ensure nav bar draws on top of the profile sheet during slide-up animation.
            mShortsNavBar.bringToFront();
            mShortsNavBar.findViewById(R.id.shorts_nav_home).setOnClickListener(v ->
                    navigateToSection(MediaGroup.TYPE_HOME));
            mShortsNavBar.findViewById(R.id.shorts_nav_shorts).setOnClickListener(v ->
                    navigateToSection(MediaGroup.TYPE_SHORTS));
            mShortsNavBar.findViewById(R.id.shorts_nav_subscriptions).setOnClickListener(v ->
                    navigateToSection(MediaGroup.TYPE_SUBSCRIPTIONS));
            mShortsNavBar.findViewById(R.id.shorts_nav_playlists).setOnClickListener(v -> {
                if (mShortsPlaylistSheet != null
                        && mShortsPlaylistSheet.getVisibility() == View.VISIBLE) {
                    closeShortsPlaylistSheet();
                } else {
                    openShortsPlaylistSheet();
                }
            });
            mShortsNavBar.findViewById(R.id.shorts_nav_you).setOnClickListener(v -> {
                if (mShortsProfileSheet != null
                        && mShortsProfileSheet.getVisibility() == View.VISIBLE) {
                    closeShortsProfileSheet();
                } else {
                    openShortsProfileSheet();
                }
            });
        }

        // "You" profile sheet and scrim.
        mShortsProfileScrim = activity.findViewById(R.id.mobile_shorts_profile_scrim);
        mShortsProfileSheet = activity.findViewById(R.id.mobile_shorts_profile_sheet);
        if (mShortsProfileScrim != null) {
            mShortsProfileScrim.setOnClickListener(v -> closeShortsProfileSheet());
        }
        if (mShortsProfileSheet != null) {
            mShortsProfileSheet.findViewById(R.id.profile_sheet_handle).setOnClickListener(v ->
                    closeShortsProfileSheet());
            mShortsProfileSheet.findViewById(R.id.profile_row_channel).setOnClickListener(v -> {
                closeShortsProfileSheet();
                PlaybackPresenter.instance(getContext()).onButtonClicked(R.id.action_channel, 0);
            });
            mShortsProfileSheet.findViewById(R.id.profile_row_history).setOnClickListener(v ->
                    navigateToSection(MediaGroup.TYPE_HISTORY));
            mShortsProfileSheet.findViewById(R.id.profile_row_playlists).setOnClickListener(v ->
                    navigateToSection(MediaGroup.TYPE_USER_PLAYLISTS));
            mShortsProfileSheet.findViewById(R.id.profile_row_settings).setOnClickListener(v -> {
                closeShortsProfileSheet();
                openAppSettings(); // over the Short, so Back returns to it
            });
        }

        // "Save to playlist" panel and scrim.
        mShortsPlaylistScrim = activity.findViewById(R.id.mobile_shorts_playlist_scrim);
        mShortsPlaylistSheet = activity.findViewById(R.id.mobile_shorts_playlist_sheet);
        if (mShortsPlaylistScrim != null) {
            mShortsPlaylistScrim.setOnClickListener(v -> closeShortsPlaylistSheet());
        }
        if (mShortsPlaylistSheet != null) {
            mShortsPlaylistSheet.findViewById(R.id.playlist_sheet_handle).setOnClickListener(v ->
                    closeShortsPlaylistSheet());
            mShortsPlaylistScroll = mShortsPlaylistSheet.findViewById(R.id.playlist_sheet_scroll);
            mShortsPlaylistList = mShortsPlaylistSheet.findViewById(R.id.playlist_sheet_list);
            mShortsPlaylistEmpty = mShortsPlaylistSheet.findViewById(R.id.playlist_sheet_empty);
        }

        // Filmstrip posters for the swipe pager.
        mShortsNextPoster = activity.findViewById(R.id.mobile_shorts_next_poster);
        mShortsPrevPoster = activity.findViewById(R.id.mobile_shorts_prev_poster);

        // Drag threshold: 15dp before a MOVE is classified as a page drag (not a tap).
        mDragThresholdPx = (int) (15 * getResources().getDisplayMetrics().density);

        // All views that translate together as one Shorts page.
        // Nav bar is excluded — it stays fixed at the bottom of the screen.
        mVideoPageViews = new View[]{
            getView(),          // video surface + Leanback overlay
            mShortsActionRail,
            mShortsBackBtn,
            mShortsPlayPauseBtn,
            mShortsInfoBar
        };
    }
}
