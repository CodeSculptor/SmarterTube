package com.liskovsoft.smartyoutubetv2.mobile.offline;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import com.google.android.exoplayer2.source.ExtractorMediaSource;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.MergingMediaSource;
import com.google.android.exoplayer2.upstream.DefaultDataSourceFactory;
import com.google.android.exoplayer2.util.Util;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Saved videos in the main player: the {@link Video} that stands for a saved copy, the sources built
 * from its files, and the still picture for an audio-only save. Nothing here touches the network.
 */
public final class OfflinePlayback {
    private static final String ARTWORK_TAG_PREFIX = "offline_artwork:";

    private OfflinePlayback() {}

    /** Open a finished save in the main player. */
    public static void open(Context context, SavedVideo saved) {
        OfflineStore store = OfflinePrefs.store(context);
        if (!hasFiles(store, saved.videoId)) {
            Toast.makeText(context, R.string.mobile_offline_damaged, Toast.LENGTH_LONG).show();
            return;
        }

        Video video = Video.from(saved.videoId);
        video.isLocal = true;
        video.isSynced = true; // no metadata will come: nothing to wait for at the end
        video.title = saved.title != null ? saved.title : saved.videoId;
        video.author = saved.author;
        video.secondTitle = saved.author;
        File thumb = store.thumbFile(saved.videoId);
        if (thumb.exists()) {
            video.cardImageUrl = Uri.fromFile(thumb).toString();
        }

        // Saves made with the earlier separate player kept the position in their own file
        if (saved.positionMs > 0) {
            VideoStateService states = VideoStateService.instance(context);
            if (states.getByVideoId(saved.videoId) == null) {
                video.pendingPosMs = saved.positionMs;
            }
            saved.positionMs = 0;
            try {
                store.put(saved);
            } catch (IOException ignored) {
                // position is a convenience
            }
        }

        PlaybackPresenter.instance(context).openVideo(video);
    }

    /** True when the player is on this saved copy, so it must not be deleted from under it. */
    public static boolean isPlaying(Context context, String videoId) {
        PlaybackPresenter presenter = PlaybackPresenter.instance(context);
        Video video = presenter.getVideo();
        return video != null && video.isLocal && videoId.equals(video.videoId) && presenter.isEngineInitialized();
    }

    /** The player source for a saved video, or null when its files are gone. */
    public static MediaSource source(Context context, String videoId) {
        OfflineStore store = OfflinePrefs.store(context);
        if (videoId == null || !hasFiles(store, videoId)) {
            return null;
        }
        ExtractorMediaSource.Factory factory = new ExtractorMediaSource.Factory(
                new DefaultDataSourceFactory(context, Util.getUserAgent(context, "SmarterTube")));
        List<MediaSource> tracks = new ArrayList<>();
        for (File f : new File[]{store.videoFile(videoId), store.audioFile(videoId)}) {
            if (f.length() > 0) tracks.add(factory.createMediaSource(Uri.fromFile(f)));
        }
        // Video and audio are saved as two files and played together: nothing is re-muxed
        return tracks.size() == 1 ? tracks.get(0) : new MergingMediaSource(tracks.toArray(new MediaSource[0]));
    }

    /** An audio-only save shows its thumbnail where the picture would be. */
    public static void showArtwork(PlaybackFragment player, String videoId) {
        removeArtwork(player, null);
        ViewGroup frame = surfaceFrame(player);
        Context context = player.getContext();
        if (frame == null || context == null) return;
        OfflineStore store = OfflinePrefs.store(context);
        if (store.videoFile(videoId).length() > 0) return;
        ImageView art = new ImageView(context);
        art.setTag(ARTWORK_TAG_PREFIX + videoId);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setBackgroundColor(0xFF000000);
        art.setImageBitmap(BitmapFactory.decodeFile(store.thumbFile(videoId).getAbsolutePath()));
        frame.addView(art, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Take the still picture down, unless it belongs to {@code keep} (the saved video now showing). */
    public static void removeArtwork(PlaybackFragment player, Video keep) {
        ViewGroup frame = surfaceFrame(player);
        if (frame == null) return;
        String kept = keep != null && keep.isLocal ? ARTWORK_TAG_PREFIX + keep.videoId : null;
        for (int i = frame.getChildCount() - 1; i >= 0; i--) {
            Object tag = frame.getChildAt(i).getTag();
            if (tag instanceof String && ((String) tag).startsWith(ARTWORK_TAG_PREFIX) && !tag.equals(kept)) {
                frame.removeViewAt(i);
            }
        }
    }

    private static ViewGroup surfaceFrame(PlaybackFragment player) {
        View surface = player.getSurfaceView();
        return surface != null && surface.getParent() instanceof ViewGroup ? (ViewGroup) surface.getParent() : null;
    }

    private static boolean hasFiles(OfflineStore store, String videoId) {
        return store.videoFile(videoId).length() > 0 || store.audioFile(videoId).length() > 0;
    }
}
