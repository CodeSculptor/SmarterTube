package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.VideoActionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.VideoMenuPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.VideoMenuPresenter.VideoMenuCallback;
import com.liskovsoft.smartyoutubetv2.common.misc.BrowseProcessorManager;
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.MobileActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.reactivex.disposables.Disposable;

/**
 * "View all": one Home shelf as an ordinary vertical list. It works on the shelf's own
 * {@link VideoGroup}, so pages loaded here are also in the shelf when the user goes back.
 * Home stays underneath untouched.
 */
public class MobileRowActivity extends MobileActivity {
    private static final String TAG = MobileRowActivity.class.getSimpleName();
    /** Stop asking after this many pages in a row that add nothing (all duplicates or filtered). */
    private static final int MAX_EMPTY_PAGES = 3;
    /** The row being shown. A VideoGroup can't go in an Intent; null after process death. */
    private static VideoGroup sGroup;

    private VideoGroup mGroup;
    private RecyclerView mList;
    private ProgressBar mProgressBar;
    private VideoCardAdapter mAdapter;
    private BrowseProcessorManager mProcessor;
    private Disposable mContinueAction;
    private boolean mShorts;
    private boolean mNoMorePages;
    private boolean mCreated = true;
    private int mEmptyPages;

    public static void start(Context context, VideoGroup group) {
        sGroup = group;
        context.startActivity(new Intent(context, MobileRowActivity.class));
    }

    @Override
    protected boolean hostsMiniPlayer() {
        return true;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mGroup = sGroup;
        if (mGroup == null) {
            finish();
            return;
        }
        setContentView(R.layout.mobile_row_activity);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.row_title)).setText(mGroup.getTitle());
        mProgressBar = findViewById(R.id.progress_bar);
        mList = findViewById(R.id.row_list);

        mShorts = mGroup.isShorts();
        mAdapter = new VideoCardAdapter(cardWidth(), this::onVideoClick, this::onVideoLongClick);
        if (mShorts) {
            mAdapter.setAdaptiveStyles(true);
            mAdapter.setVerticalShorts(true);
        }
        mAdapter.setVideos(mGroup.getVideos());
        mList.setLayoutManager(new GridLayoutManager(this, span()));
        mList.setAdapter(mAdapter);
        // The screen metrics can be stale while a tablet is still turning to landscape, so
        // take the width from the list itself whenever it changes.
        mList.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) {
                v.post(this::applyLayout);
            }
        });
        mList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0) {
                    loadMoreIfNearEnd();
                }
            }
        });

        mProcessor = new BrowseProcessorManager(this,
                video -> mAdapter.sync(Collections.singletonList(video)));
        // A short shelf may not fill the screen, so there would be nothing to scroll.
        mList.post(this::loadMoreIfNearEnd);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Back from the player: redraw the watched bars. The change list is left for Home,
        // which consumes it when it resumes.
        if (!mCreated && mAdapter != null) {
            mAdapter.sync(Playlist.instance().getChangedItems());
        }
        mCreated = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        RxHelper.disposeActions(mContinueAction);
        if (mProcessor != null) {
            mProcessor.dispose();
        }
        if (isFinishing() && sGroup == mGroup) {
            sGroup = null;
        }
    }

    // Drop this screen from ViewManager's stack when it is left, so the player's Back doesn't
    // relaunch it (same as MobileChannelUploadsActivity, #24/#33).
    @Override
    public void onBackPressed() {
        getViewManager().removeTop(this);
        super.onBackPressed();
    }

    @Override
    public void finish() {
        getViewManager().removeTop(this);
        super.finish();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // MotherActivity has just put the TV density back.
        restoreRealDensity();
        if (mList != null) {
            mList.post(this::applyLayout);
        }
    }

    /** Fit the columns to the list as it is now laid out, rebuilding the cards. */
    private void applyLayout() {
        if (mList.getWidth() == 0) {
            return;
        }
        restoreRealDensity();
        GridLayoutManager layout = (GridLayoutManager) mList.getLayoutManager();
        int first = layout.findFirstVisibleItemPosition();
        layout.setSpanCount(span());
        mAdapter.setCardWidth(mList.getWidth() / span());
        mList.getRecycledViewPool().clear();
        mList.setAdapter(mAdapter);
        if (first > 0) {
            layout.scrollToPosition(first);
        }
        mList.post(this::loadMoreIfNearEnd);
    }

    private int span() {
        // Shorts cards are narrow and tall, so fit more across (as the channel tabs do).
        return mShorts ? Math.max(3, getResources().getInteger(R.integer.mobile_grid_span) * 3 / 2)
                : getResources().getInteger(R.integer.mobile_feed_span);
    }

    private int cardWidth() {
        return getResources().getDisplayMetrics().widthPixels / span();
    }

    private void loadMoreIfNearEnd() {
        if (isFinishing() || mNoMorePages || (mContinueAction != null && !mContinueAction.isDisposed())) {
            return;
        }
        int lastVisible = ((GridLayoutManager) mList.getLayoutManager()).findLastVisibleItemPosition();
        if (lastVisible < mAdapter.getItemCount() - 1 - span() * 3) {
            return;
        }
        MediaGroup mediaGroup = mGroup.getMediaGroup();
        if (mediaGroup == null
                || (mediaGroup.getNextPageKey() == null && mediaGroup.getReloadPageKey() == null)) {
            mNoMorePages = true;
            Log.d(TAG, "No more pages after " + mGroup.getSize() + " videos");
            return;
        }

        int oldSize = mGroup.getSize();
        final boolean[] received = {false};
        mProgressBar.setVisibility(View.VISIBLE);
        mContinueAction = YouTubeServiceManager.instance().getContentService()
                .continueGroupObserve(mediaGroup)
                .subscribe(
                        continuation -> {
                            received[0] = true;
                            VideoGroup group = VideoGroup.from(mGroup, continuation);
                            showAll();
                            mProcessor.process(group);
                        },
                        error -> {
                            // Left open for a retry on the next scroll.
                            Log.e(TAG, "continueGroup error: " + error.getMessage());
                            mProgressBar.setVisibility(View.GONE);
                        },
                        () -> {
                            mProgressBar.setVisibility(View.GONE);
                            mEmptyPages = mGroup.getSize() > oldSize ? 0 : mEmptyPages + 1;
                            mNoMorePages = !received[0] || mEmptyPages >= MAX_EMPTY_PAGES;
                            Log.d(TAG, "Row page: " + oldSize + " -> " + mGroup.getSize() + " videos");
                            // Posted: the subscription must be finished and the cards laid out.
                            mList.post(this::loadMoreIfNearEnd);
                        });
    }

    private void showAll() {
        List<Video> all = mGroup.getVideos();
        int shown = mAdapter.getItemCount();
        if (all.size() > shown) {
            mAdapter.appendVideos(all.subList(shown, all.size()));
        }
    }

    private void onVideoClick(Video video) {
        VideoActionPresenter.instance(this).apply(video);
    }

    private void onVideoLongClick(Video video) {
        VideoMenuPresenter.instance(this).showMenu(video, (item, action) -> {
            if (action == VideoMenuCallback.ACTION_REMOVE
                    || action == VideoMenuCallback.ACTION_REMOVE_FROM_PLAYLIST) {
                remove(Collections.singletonList(item));
            } else if (action == VideoMenuCallback.ACTION_REMOVE_AUTHOR && item.getAuthor() != null) {
                List<Video> byAuthor = new ArrayList<>();
                for (Video candidate : mGroup.getVideos()) {
                    if (item.getAuthor().equals(candidate.getAuthor())) {
                        byAuthor.add(candidate);
                    }
                }
                remove(byAuthor);
            }
        });
    }

    /** Remove from the list and from the shared group, so the shelf loses them too. */
    private void remove(List<Video> videos) {
        for (Video video : videos) {
            mGroup.remove(video);
        }
        mAdapter.remove(videos);
        loadMoreIfNearEnd();
    }
}
