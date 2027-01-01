package com.liskovsoft.smartyoutubetv2.mobile.ui.playback;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import androidx.constraintlayout.widget.ConstraintLayout;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * "Go live" pill (#151). Over a live stream that has drifted behind the live point (seeked back,
 * or stalled and fell behind) it offers a one-tap jump back to the live edge; at the live edge, and
 * on ordinary videos, it stays hidden. It follows the player controls (so it never sits over a clean
 * picture) and works in every player style, because it doesn't depend on the Modern chrome.
 *
 * The live-edge numbers mirror VideoStateController (15 s buffer, or none when the buffer on
 * streams is disabled; "behind" = more than buffer + 5 s from the end of the stream).
 */
final class GoLiveButton {
    private static final int POLL_MS = 500;
    private static final long LIVE_BUFFER_MS = 15_000;
    private static final long BEHIND_SLACK_MS = 5_000;
    static final int PORTRAIT_MODERN_MARGIN_DP = 72; // clear of the fullscreen button
    static final int LANDSCAPE_MODERN_MARGIN_DP = 134;
    static final int CLASSIC_FALLBACK_MARGIN_DP = 110; // until the control row can be measured

    private final MobilePlaybackFragment mHost;
    private final Activity mActivity;
    private final PlayerPill mButton;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mPoll = new Runnable() {
        @Override
        public void run() {
            sync();
            mHandler.postDelayed(this, POLL_MS);
        }
    };
    private boolean mLandscape;

    /** Returns null if the button isn't in the player layout. */
    static GoLiveButton create(MobilePlaybackFragment host, Activity activity) {
        PlayerPill button = activity.findViewById(R.id.mobile_go_live);
        if (button != null) {
            button.setLabel(activity.getString(R.string.mobile_player_go_live));
        }
        return button != null ? new GoLiveButton(host, activity, button) : null;
    }

    private GoLiveButton(MobilePlaybackFragment host, Activity activity, PlayerPill button) {
        mHost = host;
        mActivity = activity;
        mButton = button;
        mButton.setOnClickListener(v -> goLive());
    }

    void start() {
        mHandler.removeCallbacks(mPoll);
        mHandler.post(mPoll);
    }

    void stop() {
        mHandler.removeCallbacks(mPoll);
        mButton.setVisibility(View.GONE);
    }

    void applyOrientation(boolean landscape) {
        mLandscape = landscape;
        applyMargin();
    }

    void sync() {
        boolean show = shouldShow();
        if (show) {
            applyMargin();
        }
        mButton.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private boolean shouldShow() {
        if (!mHost.modernChromeAllowed() || !mHost.isOverlayShown() || mHost.isModernSheetOpen()) {
            return false; // Shorts / PIP / controls hidden
        }
        Video video = PlaybackPresenter.instance(mActivity).getVideo();
        if (video == null || !video.isLive || video.isLiveEnd || video.isUpcoming) {
            return false;
        }
        long duration = mHost.getDurationMs();
        long position = mHost.getPositionMs();
        return duration > 0 && duration - position > liveBufferMs() + BEHIND_SLACK_MS;
    }

    private void goLive() {
        long duration = mHost.getDurationMs();
        if (duration > 0) {
            mHost.setPositionMs(Math.max(0, duration - liveBufferMs()));
            mHost.setPlayWhenReady(true);
        }
        mButton.setVisibility(View.GONE);
    }

    private long liveBufferMs() {
        return PlayerTweaksData.instance(mActivity).isBufferOnStreamsDisabled() ? 0 : LIVE_BUFFER_MS;
    }

    /** Sit above the bottom controls, which are taller in landscape (action row) and in Classic. */
    private void applyMargin() {
        float density = mButton.density();
        int bottom = mHost.style().isModern()
                ? Math.round(density * (mLandscape ? LANDSCAPE_MODERN_MARGIN_DP : PORTRAIT_MODERN_MARGIN_DP))
                : PillPlacement.aboveClassicControls(
                        mActivity, mButton, Math.round(density * CLASSIC_FALLBACK_MARGIN_DP));
        ViewGroup.LayoutParams lp = mButton.getLayoutParams();
        if (lp instanceof ConstraintLayout.LayoutParams) {
            ConstraintLayout.LayoutParams clp = (ConstraintLayout.LayoutParams) lp;
            // Landscape: centred, clear of the live chat that overlays the right edge. Portrait: right.
            float bias = mLandscape ? 0.5f : 1f;
            int end = Math.round((mLandscape ? 0 : 12) * density);
            if (clp.bottomMargin != bottom || clp.getMarginEnd() != end || clp.horizontalBias != bias) {
                clp.bottomMargin = bottom;
                clp.setMarginEnd(end);
                clp.horizontalBias = bias;
                mButton.setLayoutParams(clp);
            }
        }
    }
}
