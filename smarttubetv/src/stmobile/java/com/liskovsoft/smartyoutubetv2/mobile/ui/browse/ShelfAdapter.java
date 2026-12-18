package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Vertical list of shelves. Each shelf is a titled, horizontally-scrolling row of video
 * cards — used for ROW-type sections such as Home, Trending and Music, and for the
 * native Channel screen.
 *
 * Per-shelf horizontal pagination is opt-in: when a non-null {@link OnShelfScrollEnd}
 * is supplied, each shelf fires the callback with its current last video as the user
 * nears the right edge — letting the host fragment call {@code presenter.onScrollEnd}.
 */
public class ShelfAdapter extends RecyclerView.Adapter<ShelfAdapter.ViewHolder> {
    public interface OnShelfScrollEnd {
        void onShelfScrollEnd(Video lastVideo);
    }

    public interface OnViewAll {
        void onViewAll(VideoGroup group);
    }

    /** Width of a Shorts shelf card as a share of the normal shelf card width. */
    private static final int SHORTS_WIDTH_PERCENT = 55;

    private OnViewAll mViewAll;
    private int mCardWidth;
    private final VideoCardAdapter.OnVideoAction mClick;
    private final VideoCardAdapter.OnVideoAction mLongClick;
    private final OnShelfScrollEnd mScrollEnd;
    private final List<Integer> mIds = new ArrayList<>();
    private final List<String> mTitles = new ArrayList<>();
    private final List<VideoCardAdapter> mAdapters = new ArrayList<>();
    // Shelves of upright Shorts (#152): drawn as narrow 9:16 cards instead of cropped 16:9 ones.
    private final List<Boolean> mShortsShelf = new ArrayList<>();
    // The source VideoGroup per shelf — kept so the scroll-end callback can pick the
    // last video off the *group*, where the Video↔Group back-reference is guaranteed
    // (the cards' raw Video objects sometimes lose it on Home's mixed-source shelves).
    private final List<VideoGroup> mGroups = new ArrayList<>();
    private final RecyclerView.RecycledViewPool mPool = new RecyclerView.RecycledViewPool();

    public ShelfAdapter(int cardWidth, VideoCardAdapter.OnVideoAction click,
                        VideoCardAdapter.OnVideoAction longClick) {
        this(cardWidth, click, longClick, null);
    }

    public ShelfAdapter(int cardWidth, VideoCardAdapter.OnVideoAction click,
                        VideoCardAdapter.OnVideoAction longClick, OnShelfScrollEnd scrollEnd) {
        mCardWidth = cardWidth;
        mClick = click;
        mLongClick = longClick;
        mScrollEnd = scrollEnd;
    }

    /** Show a "View all" button beside each row title. Set before the first group arrives. */
    public void setOnViewAll(OnViewAll viewAll) {
        mViewAll = viewAll;
    }

    /** Catch up with groups that were paged or trimmed on the "View all" screen. */
    public void resync() {
        for (int i = 0; i < mAdapters.size(); i++) {
            mAdapters.get(i).update(mGroups.get(i).getVideos());
        }
    }

    /**
     * A continuation of an existing group carries the full cumulative video list, so an
     * existing shelf is simply replaced; an unseen group id becomes a new shelf.
     */
    public void appendGroup(VideoGroup group) {
        int idx = mIds.indexOf(group.getId());
        if (idx >= 0) {
            // Continuation of an existing shelf. Append only the new tail to the inner
            // adapter via a range-insert, and do NOT notifyItemChanged on the outer row:
            // re-binding the row re-runs onBindViewHolder -> holder.list.setAdapter(...),
            // which snaps the shelf's horizontal scroll back to the start (the "first
            // sideways swipe resets" bug).
            VideoCardAdapter adapter = mAdapters.get(idx);
            List<Video> all = group.getVideos();
            int oldCount = adapter.getItemCount();
            if (all != null && all.size() > oldCount) {
                adapter.appendVideos(all.subList(oldCount, all.size()));
            } else if (all != null && all.size() < oldCount) {
                // Shrunk (a refresh, not a continuation) — full replace; no scroll to keep.
                adapter.setVideos(all);
            }
            mGroups.set(idx, group);
        } else {
            boolean shorts = group.isShorts();
            VideoCardAdapter adapter = new VideoCardAdapter(cardWidthFor(shorts), mClick, mLongClick);
            if (shorts) {
                adapter.setAdaptiveStyles(true);
                adapter.setVerticalShorts(true);
            }
            adapter.setVideos(group.getVideos());
            mIds.add(group.getId());
            mTitles.add(group.getTitle() != null ? group.getTitle() : "");
            mAdapters.add(adapter);
            mShortsShelf.add(shorts);
            mGroups.add(group);
            notifyItemInserted(mAdapters.size() - 1);
        }
    }

    /** Resize every shelf's cards (rotation changes the screen width the cards are a share of). */
    public void setCardWidth(int cardWidth) {
        mCardWidth = cardWidth;
        for (int i = 0; i < mAdapters.size(); i++) {
            mAdapters.get(i).setCardWidth(cardWidthFor(mShortsShelf.get(i)));
        }
    }

    /** A Shorts card is tall, so it gets a narrower slot than the 16:9 shelf card. */
    private int cardWidthFor(boolean shorts) {
        return shorts ? mCardWidth * SHORTS_WIDTH_PERCENT / 100 : mCardWidth;
    }

    public void removeVideos(List<Video> videos) {
        for (VideoCardAdapter adapter : mAdapters) {
            adapter.remove(videos);
        }
        // Also from the groups, or resync() would bring them back.
        if (videos != null) {
            for (VideoGroup group : mGroups) {
                for (Video video : videos) {
                    group.remove(video);
                }
            }
        }
    }

    /** Forward a presenter ACTION_SYNC (percent-watched refresh) to every nested card adapter. */
    public void syncVideos(List<Video> videos) {
        for (VideoCardAdapter adapter : mAdapters) {
            adapter.sync(videos);
        }
    }

    public void clear() {
        mIds.clear();
        mTitles.clear();
        mAdapters.clear();
        mShortsShelf.clear();
        mGroups.clear();
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return mAdapters.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.mobile_shelf, parent, false);
        ViewHolder holder = new ViewHolder(view);
        holder.list.setLayoutManager(
                new LinearLayoutManager(parent.getContext(), LinearLayoutManager.HORIZONTAL, false));
        holder.list.setRecycledViewPool(mPool);
        if (mScrollEnd != null) {
            holder.list.addOnScrollListener(new HorizontalScrollEndListener(holder));
        }
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.title.setText(mTitles.get(position));
        holder.list.setAdapter(mAdapters.get(position));
        if (mViewAll != null) {
            holder.viewAll.setVisibility(View.VISIBLE);
            holder.viewAll.setOnClickListener(v -> {
                int index = holder.getAdapterPosition();
                if (index >= 0 && index < mGroups.size()) {
                    mViewAll.onViewAll(mGroups.get(index));
                }
            });
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final RecyclerView list;
        final View viewAll;

        ViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.shelf_title);
            list = itemView.findViewById(R.id.shelf_list);
            viewAll = itemView.findViewById(R.id.shelf_view_all);
        }
    }

    /**
     * Fires the shelf-scroll-end callback when the horizontal list nears its right edge.
     * The host fragment calls {@code presenter.onScrollEnd(lastVideo)}; the presenter
     * de-dupes overlapping fetches, so calling on every near-edge scroll is safe.
     */
    private class HorizontalScrollEndListener extends RecyclerView.OnScrollListener {
        private final ViewHolder mHolder;
        // Throttle within the same item-count plateau — fire once per shelf size so we
        // don't spam the presenter while a continuation is still in flight. The presenter
        // ultimately de-dupes, but skipping the redundant calls keeps logs sane.
        private int mLastFiredAt = -1;

        HorizontalScrollEndListener(ViewHolder holder) {
            mHolder = holder;
        }

        @Override
        public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
            if (dx <= 0) {
                return;
            }
            RecyclerView.LayoutManager lm = recyclerView.getLayoutManager();
            if (!(lm instanceof LinearLayoutManager)) {
                return;
            }
            VideoCardAdapter adapter = (VideoCardAdapter) recyclerView.getAdapter();
            if (adapter == null || adapter.getItemCount() == 0) {
                return;
            }
            int lastVisible = ((LinearLayoutManager) lm).findLastVisibleItemPosition();
            if (lastVisible < adapter.getItemCount() - 4) {
                return;
            }
            int position = mHolder.getAdapterPosition();
            if (position < 0 || position >= mGroups.size()) {
                return;
            }
            VideoGroup group = mGroups.get(position);
            List<Video> videos = group != null ? group.getVideos() : null;
            if (videos == null || videos.isEmpty()) {
                return;
            }
            Video last = videos.get(videos.size() - 1);
            if (mLastFiredAt == adapter.getItemCount()) {
                return;
            }
            mLastFiredAt = adapter.getItemCount();
            if (last.getGroup() == null) {
                // The presenter looks up the source group off the Video itself; reattach
                // it so continuation lookup works on shelves whose items came in detached.
                last.setGroup(group);
            }
            mScrollEnd.onShelfScrollEnd(last);
        }
    }
}
