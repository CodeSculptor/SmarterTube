package com.liskovsoft.smartyoutubetv2.mobile.cast;

/**
 * What the TV last told us it is playing, with the position extrapolated between updates (the TV only
 * posts state changes and an occasional time update). Pure logic, unit-tested.
 */
final class CastPlayback {
    String videoId;
    long positionMs = -1;
    long durationMs = -1;
    int state = LoungeProtocol.STATE_IDLE;
    int volume = -1;
    private long mUpdatedAtMs;

    /** Folds one TV event in; returns true when something shown on screen changed. */
    boolean apply(LoungeProtocol.Event event, long nowMs) {
        switch (event.name) {
            case "nowPlaying":
            case "onStateChange":
                if (event.payload == null) {
                    return false;
                }
                String id = event.payload.optString("videoId", null);
                if (id != null && !id.isEmpty()) {
                    videoId = id;
                }
                long position = event.millis("currentTime");
                long duration = event.millis("duration");
                if (position >= 0) {
                    positionMs = position;
                }
                if (duration > 0) {
                    durationMs = duration;
                }
                state = event.intValue("state", state);
                mUpdatedAtMs = nowMs;
                return true;
            case "onVolumeChanged":
                int v = event.intValue("volume", -1);
                if (v >= 0) {
                    volume = v;
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    /** Position now: the last reported one plus the time since, while playing; clamped to the duration. */
    long positionAt(long nowMs) {
        if (positionMs < 0) {
            return -1;
        }
        long position = positionMs;
        if (state == LoungeProtocol.STATE_PLAYING) {
            position += Math.max(0, nowMs - mUpdatedAtMs);
        }
        return durationMs > 0 ? Math.min(position, durationMs) : position;
    }

    boolean isPlaying() {
        return state == LoungeProtocol.STATE_PLAYING;
    }

    /** Local optimistic updates so buttons feel instant before the TV confirms. */
    void assume(int newState, long positionNowMs, long nowMs) {
        state = newState;
        if (positionNowMs >= 0) {
            positionMs = positionNowMs;
        }
        mUpdatedAtMs = nowMs;
    }

    void reset(String newVideoId, long startMs, long nowMs) {
        videoId = newVideoId;
        positionMs = startMs;
        durationMs = -1;
        state = LoungeProtocol.STATE_PLAYING;
        mUpdatedAtMs = nowMs;
    }
}
