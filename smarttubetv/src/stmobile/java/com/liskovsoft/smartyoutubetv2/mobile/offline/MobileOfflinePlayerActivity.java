package com.liskovsoft.smartyoutubetv2.mobile.offline;

import com.liskovsoft.smartyoutubetv2.mobile.ui.base.AppLanguage;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.ExoPlayerFactory;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.source.ExtractorMediaSource;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.MergingMediaSource;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.upstream.DefaultDataSourceFactory;
import com.google.android.exoplayer2.util.Util;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays a saved video straight from its file with a plain ExoPlayer view. Deliberately separate from
 * the streaming player: that one always asks the network for stream info before it plays, so it
 * cannot start a video with no connection. Pauses when the app goes to the background; resumes from
 * the last position next time.
 */
public class MobileOfflinePlayerActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    public static final String EXTRA_VIDEO_ID = "video_id";
    private static final long END_MARGIN_MS = 5_000;

    private SimpleExoPlayer mPlayer;
    private PlayerView mView;
    private OfflineStore mStore;
    private SavedVideo mMeta;
    private boolean mResumeWhenBack;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mStore = OfflinePrefs.store(this);

        String videoId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        mMeta = videoId != null ? mStore.get(videoId) : null;
        if (mMeta == null || (mStore.videoFile(videoId).length() == 0 && mStore.audioFile(videoId).length() == 0)) {
            Toast.makeText(this, R.string.mobile_offline_damaged, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        mView = new PlayerView(this);
        mView.setBackgroundColor(0xFF000000);
        mView.setKeepContentOnPlayerReset(true);
        // Black behind the hidden system bars too, whatever the app theme.
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000));
        setContentView(mView);
        hideSystemBars();
        if (!mStore.videoFile(videoId).exists()) {
            // Audio only: show the picture and keep the controls up.
            Bitmap art = BitmapFactory.decodeFile(mStore.thumbFile(videoId).getAbsolutePath());
            if (art != null) mView.setDefaultArtwork(new BitmapDrawable(getResources(), art));
            mView.setControllerShowTimeoutMs(0);
            mView.setControllerHideOnTouch(false);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mMeta == null) return;
        if (mPlayer == null) {
            mPlayer = ExoPlayerFactory.newSimpleInstance(this);
            mView.setPlayer(mPlayer);
            mPlayer.addListener(new Player.EventListener() {
                @Override
                public void onPlayerError(ExoPlaybackException error) {
                    Toast.makeText(MobileOfflinePlayerActivity.this, R.string.mobile_offline_damaged, Toast.LENGTH_LONG).show();
                }
            });
            DefaultDataSourceFactory factory = new DefaultDataSourceFactory(this, Util.getUserAgent(this, "SmarterTube"));
            ExtractorMediaSource.Factory sources = new ExtractorMediaSource.Factory(factory);
            List<MediaSource> tracks = new ArrayList<>();
            for (File f : new File[]{mStore.videoFile(mMeta.videoId), mStore.audioFile(mMeta.videoId)}) {
                if (f.exists()) tracks.add(sources.createMediaSource(Uri.fromFile(f)));
            }
            mPlayer.prepare(tracks.size() == 1 ? tracks.get(0)
                    : new MergingMediaSource(tracks.toArray(new MediaSource[0])));
            long resume = mMeta.positionMs;
            long duration = mMeta.durationSec * 1000;
            if (resume > 0 && (duration <= 0 || resume < duration - END_MARGIN_MS)) {
                mPlayer.seekTo(resume);
            }
            mPlayer.setPlayWhenReady(true);
        } else if (mResumeWhenBack) {
            mPlayer.setPlayWhenReady(true);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (mPlayer != null) {
            mResumeWhenBack = mPlayer.getPlayWhenReady();
            mPlayer.setPlayWhenReady(false);
            savePosition();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mPlayer != null) {
            savePosition();
            mPlayer.release();
            mPlayer = null;
        }
    }

    private void savePosition() {
        if (mPlayer == null || mMeta == null) return;
        long pos = mPlayer.getCurrentPosition();
        long dur = mPlayer.getDuration();
        mMeta.positionMs = (dur > 0 && pos >= dur - END_MARGIN_MS) ? 0 : Math.max(0, pos);
        try {
            mStore.put(mMeta);
        } catch (java.io.IOException ignored) {
            // position is a convenience
        }
    }

    private void hideSystemBars() {
        mView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
}
