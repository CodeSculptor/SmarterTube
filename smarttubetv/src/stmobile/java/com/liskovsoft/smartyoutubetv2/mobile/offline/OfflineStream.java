package com.liskovsoft.smartyoutubetv2.mobile.offline;

/** One downloadable stream, reduced to what saving needs. */
public final class OfflineStream {
    public int itag;
    public String mimeType;
    public int width;
    public int height;
    public int fps;
    public long contentLength = -1;
    public String url;
    /** e.g. "en (original)", "ar (dubbed-auto)", or null for single-language videos. */
    public String language;
    public boolean drc;
    public boolean otf;
}
