package com.liskovsoft.smartyoutubetv2.mobile.cast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure message building and parsing for the sender side of the YouTube lounge (the cloud relay a TV's
 * "Remote control" feature listens on). No sockets and no Android classes, so it is unit-tested.
 *
 * <p>The receiver side of the same protocol lives in MediaServiceCore ({@code LoungeService},
 * {@code CommandParams}); this class is deliberately separate because that code is a receiver
 * singleton and its models describe sender-to-TV commands only.
 *
 * <p>Wire details here follow the receiver code we ship plus public protocol knowledge; anything the
 * receiver cannot confirm is flagged in {@code docs/design/cast-sender.md} as "verify" and is checked
 * by the device test script.
 */
public final class LoungeProtocol {
    public static final String BIND_URL = "https://www.youtube.com/api/lounge/bc/bind";
    public static final String GET_SCREEN_URL = "https://www.youtube.com/api/lounge/pairing/get_screen";
    public static final String TOKEN_URL = "https://www.youtube.com/api/lounge/pairing/get_lounge_token_batch";

    /** Player states as posted by the TV in {@code nowPlaying} / {@code onStateChange}. */
    public static final int STATE_PLAYING = 1;
    public static final int STATE_PAUSED = 2;
    public static final int STATE_IDLE = 3;

    private LoungeProtocol() {}

    /** A TV as the lounge knows it: stable screen id plus a short-lived token. */
    public static final class Screen {
        public final String screenId;
        public final String loungeToken;
        public final String name;

        public Screen(String screenId, String loungeToken, String name) {
            this.screenId = screenId;
            this.loungeToken = loungeToken;
            this.name = name;
        }

        public Screen withToken(String token) {
            return new Screen(screenId, token, name);
        }
    }

    /** One event from the TV, e.g. {@code nowPlaying} or {@code onStateChange}. */
    public static final class Event {
        public final int index;
        public final String name;
        /** First argument if it is an object (nowPlaying, onStateChange, ...), else null. */
        public final JSONObject payload;
        /** All arguments after the name (for the plain {@code c} / {@code S} session events). */
        public final JSONArray args;

        Event(int index, String name, JSONObject payload, JSONArray args) {
            this.index = index;
            this.name = name;
            this.payload = payload;
            this.args = args;
        }

        public String stringArg(int i) {
            return args != null && i < args.length() ? args.optString(i, null) : null;
        }

        /** Seconds -> milliseconds for fields like {@code currentTime}; -1 when absent. */
        public long millis(String key) {
            if (payload == null || !payload.has(key)) {
                return -1;
            }
            double seconds = payload.optDouble(key, Double.NaN);
            return Double.isNaN(seconds) ? -1 : Math.round(seconds * 1000);
        }

        public int intValue(String key, int fallback) {
            if (payload == null || !payload.has(key)) {
                return fallback;
            }
            try {
                return Integer.parseInt(payload.optString(key).trim());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
    }

    // ---- Requests ----

    /** Query for the first bind call (no session yet). */
    public static Map<String, String> bindQuery(String loungeToken, String deviceId, String deviceName, long rid, String zx) {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("RID", String.valueOf(rid));
        q.put("VER", "8");
        q.put("CVER", "1");
        q.put("device", "REMOTE_CONTROL");
        q.put("app", "youtube-phone");
        q.put("loungeIdToken", loungeToken);
        q.put("id", deviceId);
        q.put("name", deviceName);
        q.put("mdx-version", "3");
        q.put("theme", "cl");
        q.put("zx", zx);
        return q;
    }

    /** Query for a command POST once the session ids are known. */
    public static Map<String, String> commandQuery(String loungeToken, String deviceId, String deviceName, long rid, String zx,
                                                   String sid, String gsessionId, int lastEventId) {
        Map<String, String> q = bindQuery(loungeToken, deviceId, deviceName, rid, zx);
        q.put("SID", sid);
        q.put("gsessionid", gsessionId);
        q.put("AID", String.valueOf(lastEventId));
        return q;
    }

    /** Query for the long-poll GET that streams events. */
    public static Map<String, String> streamQuery(String loungeToken, String deviceId, String deviceName, String zx,
                                                  String sid, String gsessionId, int lastEventId) {
        Map<String, String> q = commandQuery(loungeToken, deviceId, deviceName, 0, zx, sid, gsessionId, lastEventId);
        q.put("RID", "rpc");
        q.put("CI", "0");
        q.put("TYPE", "xmlhttp");
        return q;
    }

    /** Form body of the first bind call. */
    public static Map<String, String> initialBindForm() {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("count", "0");
        return f;
    }

    /** Wraps one command's fields into a request body; {@code ofs} counts commands in this session. */
    public static Map<String, String> commandForm(Map<String, String> command, int ofs) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("count", "1");
        f.put("ofs", String.valueOf(ofs));
        f.putAll(command);
        return f;
    }

    /** {@code setPlaylist} for a single video at a position - "Play on TV". */
    public static Map<String, String> setPlaylist(String videoId, long positionMs) {
        Map<String, String> c = new LinkedHashMap<>();
        c.put("req0__sc", "setPlaylist");
        c.put("req0_videoId", videoId);
        c.put("req0_currentTime", String.valueOf(Math.max(0, positionMs) / 1000));
        c.put("req0_currentIndex", "0");
        c.put("req0_listId", "");
        c.put("req0_audioOnly", "false");
        return c;
    }

    public static Map<String, String> simple(String command) {
        Map<String, String> c = new LinkedHashMap<>();
        c.put("req0__sc", command);
        return c;
    }

    public static Map<String, String> seekTo(long positionMs) {
        Map<String, String> c = simple("seekTo");
        c.put("req0_newTime", String.valueOf(Math.max(0, positionMs) / 1000));
        return c;
    }

    public static Map<String, String> setVolume(int volume) {
        Map<String, String> c = simple("setVolume");
        c.put("req0_volume", String.valueOf(Math.max(0, Math.min(100, volume))));
        return c;
    }

    // ---- Responses ----

    /** {@code get_screen} reply: {@code {"screen":{"screenId":..,"loungeToken":..,"name":..}}}. Null if it holds no screen. */
    public static Screen parseScreen(String body) {
        JSONObject json = parseObject(body);
        if (json == null) {
            return null;
        }
        JSONObject screen = json.optJSONObject("screen");
        if (screen == null) {
            return null;
        }
        String id = screen.optString("screenId", "");
        String token = screen.optString("loungeToken", "");
        if (id.isEmpty() || token.isEmpty()) {
            return null;
        }
        return new Screen(id, token, screen.optString("name", ""));
    }

    /** {@code get_lounge_token_batch} reply: {@code {"screens":[{"screenId":..,"loungeToken":..}]}}. Null if empty. */
    public static String parseToken(String body) {
        JSONObject json = parseObject(body);
        JSONArray screens = json != null ? json.optJSONArray("screens") : null;
        if (screens == null || screens.length() == 0) {
            return null;
        }
        String token = screens.optJSONObject(0) != null ? screens.optJSONObject(0).optString("loungeToken", "") : "";
        return token.isEmpty() ? null : token;
    }

    /** The reply may start with an XSSI guard such as {@code )]}'}; parse from the first brace. */
    private static JSONObject parseObject(String body) {
        if (body == null) {
            return null;
        }
        int brace = body.indexOf('{');
        if (brace < 0) {
            return null;
        }
        try {
            return new JSONObject(body.substring(brace));
        } catch (JSONException e) {
            return null;
        }
    }

    /**
     * Incremental parser for the chunked event stream. The stream is a series of
     * {@code <length>\n[[id,["name",args...]],...]\n} blocks that arrive split at arbitrary points;
     * {@link #feed} returns the events of every block completed by the new text. Length lines and
     * whitespace between blocks are ignored.
     */
    public static final class EventStreamParser {
        private final StringBuilder block = new StringBuilder();
        private int depth;
        private boolean inString;
        private boolean escaped;

        public List<Event> feed(String text) {
            List<Event> events = new ArrayList<>();
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (depth == 0) {
                    if (c == '[') {
                        depth = 1;
                        block.setLength(0);
                        block.append(c);
                    }
                    continue; // digits and newlines between blocks
                }
                block.append(c);
                if (inString) {
                    if (escaped) {
                        escaped = false;
                    } else if (c == '\\') {
                        escaped = true;
                    } else if (c == '"') {
                        inString = false;
                    }
                    continue;
                }
                if (c == '"') {
                    inString = true;
                } else if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                    if (depth == 0) {
                        parseBlock(block.toString(), events);
                        block.setLength(0);
                    }
                }
            }
            return events;
        }

        private static void parseBlock(String json, List<Event> out) {
            try {
                JSONArray array = new JSONArray(json);
                for (int i = 0; i < array.length(); i++) {
                    JSONArray entry = array.optJSONArray(i);
                    JSONArray body = entry != null ? entry.optJSONArray(1) : null;
                    if (body == null || body.length() == 0) {
                        continue;
                    }
                    String name = body.optString(0, "");
                    JSONArray args = new JSONArray();
                    for (int a = 1; a < body.length(); a++) {
                        args.put(body.get(a));
                    }
                    out.add(new Event(entry.optInt(0, -1), name, args.optJSONObject(0), args));
                }
            } catch (JSONException ignored) {
                // A malformed block is dropped; the next one starts clean.
            }
        }
    }
}
