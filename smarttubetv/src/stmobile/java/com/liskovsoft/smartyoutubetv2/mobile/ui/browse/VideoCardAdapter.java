package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileCardAvatarPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Flat list of video cards. Used both for grid sections and (horizontally) inside shelves.
 * The card width is fixed per adapter; the thumbnail keeps a 16:9 ratio.
 *
 * Public so the phone Search screen ({@code mobile.ui.search}) can reuse the same card.
 */
public class VideoCardAdapter extends RecyclerView.Adapter<VideoCardAdapter.ViewHolder> {
    public interface OnVideoAction {
        void onVideo(Video video);
    }

    /** Standard 16:9 video card. */
    public static final int STYLE_VIDEO = 0;
    /** Vertical 9:16 Shorts card with the title overlaid on the thumbnail. */
    public static final int STYLE_SHORT = 1;
    /** Playlist card: stacked-thumbnail look plus a video-count badge. */
    public static final int STYLE_PLAYLIST = 2;

    private int mCardWidth;
    private final OnVideoAction mClick;
    private final OnVideoAction mLongClick;
    private final List<Video> mVideos = new ArrayList<>();
    private boolean mAdaptiveStyles;
    private boolean mVerticalShorts;

    public VideoCardAdapter(int cardWidth, OnVideoAction click, OnVideoAction longClick) {
        mCardWidth = cardWidth;
        mClick = click;
        mLongClick = longClick;
    }

    /**
     * Update the per-card width (e.g. after an orientation change, where the grid span
     * and therefore the column width change). The host activities declare
     * {@code configChanges="orientation|..."} so they are NOT recreated on rotation -
     * the fragment re-reads the span and calls this to keep card width == column width.
     */
    public void setCardWidth(int cardWidth) {
        if (mCardWidth != cardWidth) {
            mCardWidth = cardWidth;
            notifyDataSetChanged();
        }
    }

    /**
     * Opt in to per-item card styles (a 9:16 card for Shorts, a playlist card for playlists)
     * instead of the uniform 16:9 card. Used by the channel tabs; Home/Search keep the default.
     */
    public void setAdaptiveStyles(boolean adaptive) {
        if (mAdaptiveStyles != adaptive) {
            mAdaptiveStyles = adaptive;
            notifyDataSetChanged();
        }
    }

    /**
     * With adaptive styles on, draw Shorts as vertical 9:16 cards. Only for an all-Shorts grid:
     * one tall card in a mixed grid (e.g. search results) leaves ragged rows.
     */
    public void setVerticalShorts(boolean vertical) {
        if (mVerticalShorts != vertical) {
            mVerticalShorts = vertical;
            notifyDataSetChanged();
        }
    }

    public static int styleOf(Video video) {
        if (video == null) {
            return STYLE_VIDEO;
        }
        if (video.isShorts) {
            return STYLE_SHORT;
        }
        if (video.isPlaylistAsChannel() || video.isBadgePlaylistInChannel()
                || (video.videoId == null && video.hasPlaylist())) {
            return STYLE_PLAYLIST;
        }
        return STYLE_VIDEO;
    }

    /**
     * A card that stands for a channel, so its picture is a square avatar and not a 16:9 thumbnail.
     * {@link Video#isChannel()} alone misses the Channels section, whose items carry no channel id
     * and are only recognisable by having nested uploads.
     */
    static boolean isChannelCard(Video video) {
        return video.videoId == null && video.playlistId == null && !video.isPlaylistAsChannel()
                && (video.isChannel() || video.hasNestedItems());
    }

    private static int thumbHeight(int style, int cardWidth) {
        return style == STYLE_SHORT ? cardWidth * 16 / 9 : cardWidth * 9 / 16;
    }

    public void setVideos(List<Video> videos) {
        mVideos.clear();
        if (videos != null) {
            mVideos.addAll(videos);
        }
        notifyDataSetChanged();
    }

    /**
     * Append a continuation's new tail with a range-insert instead of a full
     * {@code notifyDataSetChanged}. Used by shelves so a horizontally-scrolled row keeps
     * its scroll position when more items page in — a full reset (or re-setting the
     * adapter on the row) would snap the shelf back to the start.
     */
    public void appendVideos(List<Video> videos) {
        if (videos == null || videos.isEmpty()) {
            return;
        }
        int start = mVideos.size();
        mVideos.addAll(videos);
        notifyItemRangeInserted(start, videos.size());
    }

    /** Match a list that changed elsewhere, keeping the scroll position if it only grew. */
    public void update(List<Video> videos) {
        int shown = mVideos.size();
        if (videos.size() >= shown && videos.subList(0, shown).equals(mVideos)) {
            appendVideos(videos.subList(shown, videos.size()));
        } else {
            setVideos(videos);
        }
    }

    public void clear() {
        mVideos.clear();
        notifyDataSetChanged();
    }

    public void remove(List<Video> videos) {
        if (videos != null && mVideos.removeAll(videos)) {
            notifyDataSetChanged();
        }
    }

    /**
     * Apply a presenter {@code ACTION_SYNC} (e.g. updated percent-watched after returning from
     * the player) to matching cards in place. Mirrors TV's {@code VideoGroupObjectAdapter.sync}:
     * every position is checked since a list (History) can hold the same video more than once.
     */
    public void sync(List<Video> changed) {
        if (changed == null) {
            return;
        }
        for (Video video : changed) {
            for (int i = 0; i < mVideos.size(); i++) {
                Video origin = mVideos.get(i);
                if (origin.equals(video)) {
                    origin.sync(video);
                    notifyItemChanged(i);
                }
            }
        }
    }

    public Video getLast() {
        return mVideos.isEmpty() ? null : mVideos.get(mVideos.size() - 1);
    }

    @Override
    public int getItemCount() {
        return mVideos.size();
    }

    @Override
    public int getItemViewType(int position) {
        if (!mAdaptiveStyles) {
            return STYLE_VIDEO;
        }
        int style = styleOf(mVideos.get(position));
        return style == STYLE_SHORT && !mVerticalShorts ? STYLE_VIDEO : style;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == STYLE_SHORT ? R.layout.mobile_short_card
                : viewType == STYLE_PLAYLIST ? R.layout.mobile_playlist_card : R.layout.mobile_video_card;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        if (view.getLayoutParams() != null) {
            view.getLayoutParams().width = mCardWidth;
        }
        ViewHolder holder = new ViewHolder(view, viewType);
        holder.thumbFrame.getLayoutParams().height = thumbHeight(viewType, mCardWidth);
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        // Re-apply width on every bind so setCardWidth() (orientation change) resizes
        // recycled cards, keeping each card the width of its grid column.
        if (holder.itemView.getLayoutParams() != null) {
            holder.itemView.getLayoutParams().width = mCardWidth;
        }
        holder.thumbFrame.getLayoutParams().height = thumbHeight(holder.style, mCardWidth);

        Video video = mVideos.get(position);
        holder.title.setText(video.getTitle());
        String author = video.getAuthor();
        if (holder.style != STYLE_VIDEO && (author == null || author.isEmpty())) {
            // Shorts/playlist tiles often carry no author; show their secondary line
            // (view count / "View full playlist") instead.
            CharSequence second = video.getSecondTitle();
            author = second != null ? second.toString() : null;
        }
        if (holder.style == STYLE_VIDEO && author != null && !author.isEmpty()) {
            // Second line: "196K views • 2 wk ago" (the published time was missing on cards).
            String stats = video.getSecondTitleAfterAuthor();
            if (stats != null) {
                author = author + "\n" + stats;
            }
        }
        holder.author.setText(author != null ? author : "");

        // Duration/length badge overlaid on the thumbnail (YouTube-style). video.badge holds
        // the duration text ("12:34") for normal videos and occasionally a label ("LIVE").
        // Explicit GONE branch matters: cards are recycled, so a badge-less video must clear
        // a badge left over from a recycled holder.
        String badge = video.badge;
        if (badge != null && !badge.isEmpty()) {
            holder.duration.setText(badge);
            holder.duration.setVisibility(View.VISIBLE);
        } else {
            holder.duration.setVisibility(View.GONE);
        }

        bindWatchedBar(holder.progress, holder.duration, video);

        // Show a channel's square picture whole instead of cropping it to 16:9 (#171). Set on every
        // bind (cards are recycled) and before Glide, which picks its transform from the scale type.
        holder.thumb.setScaleType(isChannelCard(video)
                ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        Glide.with(holder.itemView.getContext())
                .load(video.getCardImageUrl())
                .into(holder.thumb);

        bindAvatar(holder, video);

        holder.itemView.setOnClickListener(v -> {
            if (mClick != null) {
                mClick.onVideo(video);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (mLongClick != null) {
                mLongClick.onVideo(video);
            }
            return true;
        });
    }

    /**
     * Channel avatar beside the title on standard cards. The avatar is not in the feed payload, so
     * {@link ChannelAvatarLoader} resolves it per channel; until then (or on failure / when the
     * setting is off) the slot stays GONE and the card looks as before. Tapping it opens the channel.
     */
    private void bindAvatar(ViewHolder holder, Video video) {
        if (holder.avatar == null) {
            return;
        }
        ChannelAvatarLoader loader = ChannelAvatarLoader.instance();
        if (holder.avatarCallback != null) {
            loader.cancel(holder.avatarCallback);
            holder.avatarCallback = null;
        }
        holder.avatar.setOnClickListener(null);
        holder.avatar.setClickable(false);
        holder.avatar.setContentDescription(video.getAuthor() != null
                ? holder.itemView.getContext().getString(R.string.mobile_a11y_channel, video.getAuthor())
                : holder.itemView.getContext().getString(R.string.mobile_a11y_open_channel));
        Context context = holder.itemView.getContext();
        String channelId = ChannelAvatarLoader.keyOf(video);
        holder.avatarChannelId = channelId;
        if (holder.style != STYLE_VIDEO || channelId == null || video.videoId == null
                || !MobileCardAvatarPrefs.isEnabled(context)) {
            // No avatar possible (playlist/chart/channel tiles without a video id, Shorts/playlist
            // styles, setting off): collapse the slot so the text starts at the card edge.
            holder.avatar.setImageDrawable(null);
            holder.avatar.setVisibility(View.GONE);
            return;
        }
        String cached = loader.peek(context, channelId);
        Log.d("CardAvatar", "bind key=" + channelId + " video.channelId=" + video.channelId
                + " author=" + video.getAuthor() + " cached=" + (cached != null));
        if (cached != null) {
            showAvatar(holder, channelId, cached);
            return;
        }
        // Placeholder circle keeps the text from reflowing when the avatar arrives.
        Glide.with(context).clear(holder.avatar);
        holder.avatar.setImageResource(R.drawable.mobile_avatar_placeholder);
        holder.avatar.setVisibility(View.VISIBLE);
        holder.avatarCallback = (id, url) -> {
            if (id.equals(holder.avatarChannelId)) {
                showAvatar(holder, id, url);
            }
        };
        loader.request(context, video, holder.avatarCallback);
    }

    private void showAvatar(ViewHolder holder, String channelId, String url) {
        Context context = holder.itemView.getContext();
        holder.avatar.setVisibility(View.VISIBLE);
        Glide.with(context).load(url).circleCrop()
                .placeholder(R.drawable.mobile_avatar_placeholder).into(holder.avatar);
        holder.avatar.setOnClickListener(v -> {
            String id = ChannelAvatarLoader.instance().channelIdFor(context, channelId);
            if (id != null) {
                ChannelPresenter.instance(context).openChannel(id);
            }
        });
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        if (holder.avatarCallback != null) {
            ChannelAvatarLoader.instance().cancel(holder.avatarCallback);
            holder.avatarCallback = null;
        }
        holder.avatarChannelId = null;
    }

    /**
     * YouTube-style red "watched" bar along the thumbnail's bottom edge. Same semantics as the
     * TV card ({@code VideoCardPresenter}): tiny progress is rounded up to 1% so it stays visible.
     * Hidden when unknown/unwatched and on Shorts (YouTube shows no bar on Shorts tiles). When
     * shown, the duration badge is lifted above the bar so they don't overlap.
     * Shared with the up-next row ({@code UpNextRowAdapter}).
     */
    public static void bindWatchedBar(ProgressBar bar, TextView badge, Video video) {
        float percent = video.percentWatched;
        boolean show = percent > 0 && !video.isShorts;
        // Explicit GONE branch: views are recycled.
        if (show) {
            bar.setProgress(percent < 1 ? 1 : Math.min(100, Math.round(percent)));
            bar.setVisibility(View.VISIBLE);
        } else {
            bar.setVisibility(View.GONE);
        }

        if (badge.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) badge.getLayoutParams();
            float density = badge.getResources().getDisplayMetrics().density;
            int bottom = Math.round((show ? 4 + 3 : 4) * density);
            if (lp.bottomMargin != bottom) {
                lp.bottomMargin = bottom;
                badge.setLayoutParams(lp);
            }
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final int style;
        final View thumbFrame;
        final ImageView thumb;
        final TextView duration;
        final ProgressBar progress;
        final TextView title;
        final TextView author;
        final ImageView avatar; // null on Shorts/playlist cards
        String avatarChannelId;
        ChannelAvatarLoader.Callback avatarCallback;

        ViewHolder(View itemView, int style) {
            super(itemView);
            this.style = style;
            thumbFrame = itemView.findViewById(R.id.card_thumb_frame);
            thumb = itemView.findViewById(R.id.card_thumb);
            duration = itemView.findViewById(R.id.card_duration);
            progress = itemView.findViewById(R.id.card_progress);
            title = itemView.findViewById(R.id.card_title);
            author = itemView.findViewById(R.id.card_author);
            avatar = itemView.findViewById(R.id.card_avatar);
        }
    }
}
