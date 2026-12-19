package com.liskovsoft.smartyoutubetv2.common.misc;

/**
 * Tiny hook so shared player code can leave breadcrumbs for the phone build's "Send diagnostics"
 * report. Does nothing unless the phone app installs a {@link Sink} (the TV build never does).
 * Messages must be short and free of titles, URLs, video ids and search text.
 */
public final class DiagSink {
    public interface Sink {
        void event(String tag, String message);
    }

    private static volatile Sink sSink;

    private DiagSink() {}

    public static void install(Sink sink) {
        sSink = sink;
    }

    public static void event(String tag, String message) {
        Sink sink = sSink;
        if (sink != null) {
            try {
                sink.event(tag, message);
            } catch (Throwable ignored) {
                // Diagnostics never get to break playback.
            }
        }
    }
}
