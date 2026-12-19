package com.liskovsoft.smartyoutubetv2.mobile.diag;

import java.util.regex.Pattern;

/**
 * Pure text scrubbing for diagnostic lines. Event messages are written to carry no titles or ids in
 * the first place; this is the second line of defence for anything that slips in (an exception
 * name wrapping a URL, a playability reason with a title, etc.).
 */
public final class DiagSanitizer {
    static final int MAX_LINE = 240;

    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?|ftp)://\\S+");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}");
    // 11-char YouTube video id after v=, /shorts/, /embed/ or youtu.be/ (survives even if the URL was cut)
    private static final Pattern VIDEO_ID = Pattern.compile("(?i)(v=|/shorts/|/embed/|youtu\\.be/)[A-Za-z0-9_-]{11}");
    // Long opaque runs (tokens, cookies, ids): 24+ chars of base64/hex-ish text
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_\\-]{24,}");

    private DiagSanitizer() {}

    public static String clean(String line) {
        if (line == null) {
            return "";
        }
        String s = line.replace('\n', ' ').replace('\r', ' ');
        s = URL.matcher(s).replaceAll("<url>");
        s = EMAIL.matcher(s).replaceAll("<email>");
        s = VIDEO_ID.matcher(s).replaceAll("$1<id>");
        s = TOKEN.matcher(s).replaceAll("<token>");
        if (s.length() > MAX_LINE) {
            s = s.substring(0, MAX_LINE) + "…";
        }
        return s;
    }
}
