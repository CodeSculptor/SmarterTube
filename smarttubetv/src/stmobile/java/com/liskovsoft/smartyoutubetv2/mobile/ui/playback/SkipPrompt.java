package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.constraintlayout.widget.ConstraintLayout;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * SponsorBlock "ask first" as a small Skip button at the side of the video (#188), instead of a card
 * that darkens the picture and takes every tap. The rest of the player keeps working around it.
 *
 * It shows by itself for a few seconds when a segment starts, then only together with the controls,
 * and goes away once the segment is over (see SkipPromptPolicy). It takes its own touches before the
 * player's gestures do, because taps on a player with hidden controls never reach the view tree.
 */
final class SkipPrompt {
    private static final int POLL_MS = 250;
    private static final int PORTRAIT_MODERN_MARGIN_DP = 60;
    private static final int LANDSCAPE_MODERN_MARGIN_DP = 134;
    private static final int CLASSIC_MARGIN_DP = 110;
    private static final int PORTRAIT_SIDE_DP = 12;
    private static final int LANDSCAPE_SIDE_DP = 24;

    private final MobilePlaybackFragment mHost;
    private final Activity mActivity;
    private final PlayerPill mButton;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mPoll = new Runnable() {
        @Override
        public void run() {
            sync();
            if (mOnSkip != null) {
                mHandler.postDelayed(this, POLL_MS);
            }
        }
    };
    private boolean mStarted;
    private boolean mLandscape;
    private int mCutoutRight;
    private boolean mTouching;

    // The segment on offer; mOnSkip == null means there is none.
    private Runnable mOnSkip;
    private String mVideoId;
    private long mStartMs;
    private long mEndMs;
    private long mFirstShownAt;

    /** Returns null if the button isn't in the player layout. */
    static SkipPrompt create(MobilePlaybackFragment host, Activity activity) {
        PlayerPill button = activity.findViewById(R.id.mobile_skip_segment);
        return button != null ? new SkipPrompt(host, activity, button) : null;
    }

    private SkipPrompt(MobilePlaybackFragment host, Activity activity, PlayerPill button) {
        mHost = host;
        mActivity = activity;
        mButton = button;
        mButton.setOnClickListener(v -> skip());
    }

    void offer(String category, long startMs, long endMs, Runnable onSkip) {
        mOnSkip = onSkip;
        mVideoId = currentVideoId();
        mStartMs = startMs;
        mEndMs = endMs;
        mFirstShownAt = 0;
        mButton.setLabel(mActivity.getString(R.string.mobile_player_skip_segment) + " · " + category);
        mButton.setContentDescription(mActivity.getString(R.string.confirm_segment_skip, category));
        restartPoll();
    }

    void start() {
        mStarted = true;
        restartPoll();
    }

    /** Off screen: keep the offer, so it is back if the player returns inside the same segment. */
    void stop() {
        mStarted = false;
        mHandler.removeCallbacks(mPoll);
        hide();
    }

    void applyOrientation(boolean landscape) {
        mLandscape = landscape;
        applyMargin();
    }

    void setCutoutRight(int right) {
        mCutoutRight = right;
        applyMargin();
    }

    void sync() {
        if (mOnSkip == null) {
            hide();
            return;
        }
        if (!SkipPromptPolicy.isActive(mHost.getPositionMs(), mStartMs, mEndMs)
                || !Helpers.equals(mVideoId, currentVideoId())
                || !SponsorBlockData.instance(mActivity).isSponsorBlockEnabled()) {
            clear();
            return;
        }
        // Shorts / PIP / a sheet, or Classic's suggestion cards, which would sit under the button.
        boolean allowed = mStarted && mHost.modernChromeAllowed() && !mHost.isModernSheetOpen()
                && !(mLandscape && mHost.isSuggestionsShown());
        long now = SystemClock.uptimeMillis();
        if (allowed && mFirstShownAt == 0) {
            mFirstShownAt = now;
        }
        if (allowed && SkipPromptPolicy.isVisible(now - mFirstShownAt, mHost.isOverlayShown())) {
            applyMargin();
            mButton.setVisibility(View.VISIBLE);
        } else if (!mTouching) {
            hide();
        }
    }

    /** Called first for every player touch; true = this gesture belongs to the button. */
    boolean handleTouch(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mTouching = mButton.getVisibility() == View.VISIBLE && isOnButton(event);
                mButton.setPressed(mTouching);
                return mTouching;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean mine = mTouching;
                mTouching = false;
                mButton.setPressed(false);
                if (mine && event.getActionMasked() == MotionEvent.ACTION_UP && isOnButton(event)) {
                    mButton.performClick();
                }
                return mine;
            }
            default:
                return mTouching;
        }
    }

    private boolean isOnButton(MotionEvent event) {
        int[] loc = new int[2];
        mButton.getLocationOnScreen(loc);
        return event.getRawX() >= loc[0] && event.getRawX() <= loc[0] + mButton.getWidth()
                && event.getRawY() >= loc[1] && event.getRawY() <= loc[1] + mButton.getHeight();
    }

    private void skip() {
        Runnable onSkip = mOnSkip;
        clear();
        if (onSkip != null) {
            onSkip.run();
        }
    }

    private void clear() {
        mOnSkip = null;
        mHandler.removeCallbacks(mPoll);
        hide();
    }

    private void hide() {
        mButton.setVisibility(View.GONE);
    }

    private void restartPoll() {
        mHandler.removeCallbacks(mPoll);
        if (mStarted && mOnSkip != null) {
            mPoll.run();
        }
    }

    private String currentVideoId() {
        Video video = PlaybackPresenter.instance(mActivity).getVideo();
        return video != null ? video.videoId : null;
    }

    /** Above the bottom controls (same clearances as GoLiveButton), so it doesn't jump when they show. */
    private void applyMargin() {
        ViewGroup.LayoutParams lp = mButton.getLayoutParams();
        if (!(lp instanceof ConstraintLayout.LayoutParams)) {
            return;
        }
        float density = mActivity.getResources().getDisplayMetrics().density;
        int bottom = Math.round(density * (mHost.style().isModern()
                ? (mLandscape ? LANDSCAPE_MODERN_MARGIN_DP : PORTRAIT_MODERN_MARGIN_DP)
                : CLASSIC_MARGIN_DP));
        int side = mLandscape
                ? Math.max(Math.round(LANDSCAPE_SIDE_DP * density), mCutoutRight)
                : Math.round(PORTRAIT_SIDE_DP * density);
        ConstraintLayout.LayoutParams clp = (ConstraintLayout.LayoutParams) lp;
        if (clp.bottomMargin != bottom || clp.rightMargin != side) {
            clp.bottomMargin = bottom;
            clp.rightMargin = side;
            mButton.setLayoutParams(clp);
        }
    }
}
