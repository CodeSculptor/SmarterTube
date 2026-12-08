package com.liskovsoft.smartyoutubetv2.mobile.offline;

/** The result of a lookup: what will be downloaded, or why nothing can be. */
public final class OfflineSource {
    public OfflinePlayerResponse.Saveability saveability = OfflinePlayerResponse.Saveability.NO_DIRECT_STREAM;
    public String title;
    public String author;
    public long durationSec;
    public String thumbnailUrl;
    /** Video-only stream, or a muxed one when {@link #audio} is null. Null for audio only. */
    public OfflineStream video;
    public OfflineStream audio;
    /** Header to download with, or null for the HTTP client's default. */
    public String userAgent;
}
