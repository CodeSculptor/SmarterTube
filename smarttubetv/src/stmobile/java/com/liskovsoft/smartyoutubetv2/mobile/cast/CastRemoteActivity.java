package com.liskovsoft.smartyoutubetv2.mobile.cast;

import com.liskovsoft.smartyoutubetv2.mobile.ui.base.AppLanguage;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.SystemBarInsets;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.Locale;

/**
 * "Playing on TV": the phone as a remote. Shows what the TV is playing and drives it through
 * {@link CastController}. Back leaves the session running (the TV keeps playing); "Stop casting" ends
 * it, "Play on this phone" ends it and continues the video here at the TV's position.
 */
public class CastRemoteActivity extends AppCompatActivity implements CastController.Listener {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    private static final int TICK_MS = 500;

    private CastController mCast;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            renderPosition();
            mHandler.postDelayed(this, TICK_MS);
        }
    };
    private TextView mHeader;
    private TextView mTitle;
    private TextView mStatus;
    private TextView mTime;
    private ImageView mPoster;
    private ImageButton mPlayPause;
    private SeekBar mSeek;
    private SeekBar mVolume;
    private String mPosterId;
    private boolean mUserSeeking;
    private boolean mWasConnected;

    public static void start(Context context) {
        Intent intent = new Intent(context, CastRemoteActivity.class);
        if (!(context instanceof android.app.Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.mobile_cast_remote);
        SystemBarInsets.apply(this);
        mCast = CastController.instance(this);

        mHeader = findViewById(R.id.cast_header);
        mTitle = findViewById(R.id.cast_title);
        mStatus = findViewById(R.id.cast_status);
        mTime = findViewById(R.id.cast_time);
        mPoster = findViewById(R.id.cast_poster);
        mPlayPause = findViewById(R.id.cast_play_pause);
        mSeek = findViewById(R.id.cast_seek);
        mVolume = findViewById(R.id.cast_volume);

        findViewById(R.id.cast_back).setOnClickListener(v -> finish());
        mPlayPause.setOnClickListener(v -> {
            if (mCast.isPlaying()) mCast.pause(); else mCast.play();
        });
        findViewById(R.id.cast_previous).setOnClickListener(v -> mCast.previous());
        findViewById(R.id.cast_next).setOnClickListener(v -> mCast.next());
        findViewById(R.id.cast_stop).setOnClickListener(v -> {
            mCast.stopCasting();
            finish();
        });
        findViewById(R.id.cast_play_here).setOnClickListener(v -> playHere());

        mSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    renderTime(mCast.durationMs() > 0 ? mCast.durationMs() * progress / seekBar.getMax() : -1);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                mUserSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                mUserSeeking = false;
                long duration = mCast.durationMs();
                if (duration > 0) {
                    mCast.seekTo(duration * seekBar.getProgress() / seekBar.getMax());
                }
            }
        });
        mVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    mCast.setVolume(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        mCast.addListener(this);
        mWasConnected = mCast.isConnected();
        if (!mWasConnected && mCast.state() == CastController.State.DISCONNECTED) {
            finish(); // nothing to control (process restarted, session ended)
            return;
        }
        render();
        mHandler.post(mTick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        mCast.removeListener(this);
        mHandler.removeCallbacks(mTick);
    }

    @Override
    public void onCastChanged() {
        if (mWasConnected && mCast.state() == CastController.State.DISCONNECTED) {
            Toast.makeText(this, R.string.mobile_cast_lost, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        mWasConnected = mCast.isConnected();
        render();
    }

    private void playHere() {
        String videoId = mCast.videoId();
        long position = mCast.disconnect();
        if (videoId != null) {
            PlaybackPresenter presenter = PlaybackPresenter.instance(this);
            PlaybackView view = presenter.getView();
            if (view != null && presenter.getVideo() != null && videoId.equals(presenter.getVideo().videoId)) {
                if (position >= 0) {
                    view.setPositionMs(position);
                }
                view.setPlayWhenReady(true);
            } else {
                presenter.openVideo(videoId, false, position, false);
            }
        }
        finish();
    }

    private void render() {
        String tv = mCast.tvName() != null ? mCast.tvName() : getString(R.string.mobile_cast_tv_default);
        mHeader.setText(getString(R.string.mobile_cast_playing_on, tv));

        String videoId = mCast.videoId();
        boolean hasVideo = videoId != null && mCast.durationMs() != 0;
        mTitle.setText(mCast.title() != null ? mCast.title() : "");
        mStatus.setText(hasVideo ? "" : getString(R.string.mobile_cast_nothing_playing));
        mPlayPause.setImageResource(mCast.isPlaying() ? R.drawable.ic_mini_pause : R.drawable.ic_mini_play);
        if (mCast.volume() >= 0) {
            mVolume.setProgress(mCast.volume());
        }
        if (videoId != null && !videoId.equals(mPosterId)) {
            mPosterId = videoId;
            Glide.with(this).load("https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg").into(mPoster);
        }
        renderPosition();
    }

    private void renderPosition() {
        long position = mCast.positionMs();
        long duration = mCast.durationMs();
        if (!mUserSeeking) {
            mSeek.setProgress(duration > 0 && position >= 0 ? (int) (position * mSeek.getMax() / duration) : 0);
            renderTime(position);
        }
    }

    private void renderTime(long positionMs) {
        long duration = mCast.durationMs();
        mTime.setText(positionMs < 0 ? "" : format(positionMs) + (duration > 0 ? " / " + format(duration) : ""));
    }

    static String format(long ms) {
        long total = Math.max(0, ms) / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long s = total % 60;
        return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, s) : String.format(Locale.US, "%d:%02d", m, s);
    }
}
