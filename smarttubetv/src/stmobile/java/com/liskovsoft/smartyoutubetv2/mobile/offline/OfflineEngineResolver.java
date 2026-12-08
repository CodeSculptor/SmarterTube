package com.liskovsoft.smartyoutubetv2.mobile.offline;

import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.common.helpers.AppClient;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItemFormatInfo;
import com.liskovsoft.youtubeapi.videoinfo.V2.VideoInfoService;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Gets stream info from the app's own engine, the same way playback does (it applies the signature
 * and token parameters itself). Playback usually streams segment by segment, which cannot be saved
 * to a file, so this asks for the engine clients that return one URL per quality. If none does, the
 * 360p single-file lookup is the fallback.
 */
public final class OfflineEngineResolver {
    private static final String TAG = OfflineEngineResolver.class.getSimpleName();
    private static final AppClient[] CLIENTS = {AppClient.TV_SAMSUNG, AppClient.TV_DOWNGRADED, AppClient.VISIONOS};
    private static final Object LOCK = new Object();

    private final Context mContext;
    private final OfflineResolver mFallback;

    public OfflineEngineResolver(Context context, OfflineResolver fallback) {
        mContext = context.getApplicationContext();
        mFallback = fallback;
    }

    public OfflineSource resolve(String videoId, int maxHeight) throws IOException {
        OfflineStore.sanitize(videoId);
        // The worker may run in a freshly started process, before any screen set the engine up.
        GlobalPreferences.instance(mContext);

        for (AppClient client : CLIENTS) {
            try {
                MediaItemFormatInfo info;
                synchronized (LOCK) {
                    info = YouTubeMediaItemFormatInfo.from(VideoInfoService.instance().getVideoInfo(client, videoId, null));
                }
                if (info == null || info.isUnplayable()) continue;
                OfflineSource source = new OfflineSource();
                source.title = info.getTitle();
                source.author = info.getAuthor();
                source.durationSec = parseLong(info.getLengthSeconds(), 0);
                source.thumbnailUrl = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
                if (info.isLive()) {
                    source.saveability = OfflinePlayerResponse.Saveability.LIVE;
                    return source;
                }
                List<OfflineStream> streams = toStreams(info.getAdaptiveFormats());
                OfflineStream audio = OfflineSelector.audio(streams);
                OfflineStream video = maxHeight == OfflineSelector.AUDIO_ONLY ? null : OfflineSelector.video(streams, maxHeight);
                if (audio == null || (maxHeight != OfflineSelector.AUDIO_ONLY && video == null)) continue;
                source.audio = audio;
                source.video = video;
                source.saveability = OfflinePlayerResponse.Saveability.SAVEABLE;
                fillNames(videoId, source);
                return source;
            } catch (RuntimeException e) {
                Log.e(TAG, "%s lookup failed: %s", client, e.getMessage());
            }
        }
        return fallback(videoId, maxHeight);
    }

    /** The TV clients often return no title or channel name; take them from the single-file lookup. */
    private void fillNames(String videoId, OfflineSource source) {
        if (source.title != null && !source.title.isEmpty()) return;
        try {
            OfflinePlayerResponse r = mFallback.resolve(videoId);
            source.title = r.title;
            source.author = r.author;
        } catch (IOException e) {
            Log.e(TAG, "title lookup failed: %s", e.getMessage());
        }
    }

    private OfflineSource fallback(String videoId, int maxHeight) throws IOException {
        OfflinePlayerResponse r = mFallback.resolve(videoId);
        OfflineSource source = new OfflineSource();
        source.saveability = r.saveability();
        source.title = r.title;
        source.author = r.author;
        source.durationSec = r.durationSec;
        source.thumbnailUrl = r.thumbnailUrl;
        source.userAgent = OfflineResolver.userAgent();
        if (source.saveability == OfflinePlayerResponse.Saveability.SAVEABLE) {
            if (maxHeight == OfflineSelector.AUDIO_ONLY) {
                source.saveability = OfflinePlayerResponse.Saveability.NO_DIRECT_STREAM;
            } else {
                OfflineStream muxed = new OfflineStream();
                muxed.itag = r.itag;
                muxed.url = r.url;
                muxed.contentLength = r.contentLength;
                muxed.height = 360;
                source.video = muxed;
            }
        }
        return source;
    }

    private static List<OfflineStream> toStreams(List<MediaFormat> formats) {
        List<OfflineStream> result = new ArrayList<>();
        if (formats == null) return result;
        for (MediaFormat f : formats) {
            OfflineStream s = new OfflineStream();
            s.itag = (int) parseLong(f.getITag(), 0);
            s.mimeType = f.getMimeType();
            s.width = f.getWidth();
            s.height = f.getHeight();
            s.fps = (int) parseLong(f.getFps(), 0);
            s.contentLength = parseLong(f.getClen(), -1);
            s.url = f.getUrl();
            s.language = f.getLanguage();
            s.drc = f.isDrc();
            s.otf = f.isOtf();
            result.add(s);
        }
        return result;
    }

    private static long parseLong(String value, long fallback) {
        if (value == null) return fallback;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
