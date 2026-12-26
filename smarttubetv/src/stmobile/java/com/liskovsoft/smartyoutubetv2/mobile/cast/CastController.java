package com.liskovsoft.smartyoutubetv2.mobile.cast;

import com.liskovsoft.smartyoutubetv2.mobile.ui.base.AppLanguage;
import android.content.Context;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.mobile.stats.StatsPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The phone's one "Play on TV" session: discovery results in, DIAL launch, pairing, lounge session,
 * remote commands, and the TV's playback state out. A process singleton so the player, the remote
 * screen and the notification of a future mini-player see the same session.
 *
 * <p>Threading: public methods may be called from the main thread; network work runs on a worker and
 * every callback / listener call is posted back to the main thread.
 */
public final class CastController {
    private static final String TAG = "CastController";
    private static final int PAIRING_POLLS = 10;

    public enum State { DISCONNECTED, CONNECTING, CONNECTED }

    public interface Listener {
        /** State, TV name or TV playback changed. */
        void onCastChanged();
    }

    public interface Callback {
        void onSuccess();

        void onFailure(String message);
    }

    private static CastController sInstance;

    private final Context mContext;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final ExecutorService mIo = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "CastIo");
        t.setDaemon(true);
        return t;
    });
    private final List<Listener> mListeners = new CopyOnWriteArrayList<>();
    private final CastPlayback mPlayback = new CastPlayback();
    private volatile State mState = State.DISCONNECTED;
    private volatile String mTvName;
    private volatile String mTitle;
    private LoungeClient mClient;
    private LoungeProtocol.Screen mScreen;
    private boolean mRetriedExpired;

    public static synchronized CastController instance(Context context) {
        if (sInstance == null) {
            sInstance = new CastController(context.getApplicationContext());
        }
        return sInstance;
    }

    private CastController(Context context) {
        mContext = context;
    }

    // ---- Availability ----

    /** True when this phone has a Wi-Fi/Ethernet network, i.e. a TV could be reached. Hides the entry otherwise. */
    public static boolean isAvailable(Context context) {
        return CastNetwork.isAvailable(context);
    }

    // ---- State ----

    public State state() {
        return mState;
    }

    public boolean isConnected() {
        return mState == State.CONNECTED;
    }

    public String tvName() {
        return mTvName;
    }

    /** Title of the video we sent, only while the TV is still on it. */
    public String title() {
        return mTitle;
    }

    public String videoId() {
        return mPlayback.videoId;
    }

    public boolean isPlaying() {
        return mPlayback.isPlaying();
    }

    public long positionMs() {
        return mPlayback.positionAt(System.currentTimeMillis());
    }

    public long durationMs() {
        return mPlayback.durationMs;
    }

    public int volume() {
        return mPlayback.volume;
    }

    public void addListener(Listener listener) {
        mListeners.add(listener);
    }

    public void removeListener(Listener listener) {
        mListeners.remove(listener);
    }

    // ---- Connecting ----

    /** Wakes the SmartTube TV through DIAL, pairs, binds, and starts the video there. */
    public void castViaDial(CastDevice device, String videoId, String title, long positionMs, Callback callback) {
        begin(device.name);
        mIo.execute(() -> {
            try {
                String code = UUID.randomUUID().toString();
                launchDial(device.appUrl, code);
                LoungeProtocol.Screen screen = null;
                for (int i = 0; i < PAIRING_POLLS && screen == null; i++) {
                    screen = LoungeClient.getScreen(code);
                    if (screen == null) {
                        Thread.sleep(1_000);
                    }
                }
                if (screen == null) {
                    fail(callback, R.string.mobile_cast_error_pairing);
                    return;
                }
                startSession(screen, device.name, videoId, title, positionMs, callback);
            } catch (DialAppNotFoundException e) {
                Log.d(TAG, "castViaDial: %s", e.getMessage());
                fail(callback, device.smartTube ? R.string.mobile_cast_error_no_app : R.string.mobile_cast_error_not_smarttube);
            } catch (IOException | InterruptedException e) {
                Log.d(TAG, "castViaDial: %s", e.getMessage());
                fail(callback, R.string.mobile_cast_error_unreachable);
            }
        });
    }

    /** Same, with the 12-digit code from the TV's Settings > Remote control > Add device. */
    public void castViaCode(String code, String videoId, String title, long positionMs, Callback callback) {
        begin(null);
        mIo.execute(() -> {
            try {
                // A typed code is shown in groups (123-456-789-012) but registered without the separators.
                LoungeProtocol.Screen screen = LoungeClient.getScreen(code.replace("-", "").replace(" ", ""));
                if (screen == null) {
                    fail(callback, R.string.mobile_cast_error_code);
                    return;
                }
                startSession(screen, screen.name, videoId, title, positionMs, callback);
            } catch (IOException e) {
                Log.d(TAG, "castViaCode: %s", e.getMessage());
                fail(callback, R.string.mobile_cast_error_unreachable);
            }
        });
    }

    private void begin(String tvName) {
        disconnectInternal();
        mTvName = tvName;
        mState = State.CONNECTING;
        mRetriedExpired = false;
        notifyChanged();
    }

    private void startSession(LoungeProtocol.Screen screen, String tvName, String videoId, String title, long positionMs, Callback callback) {
        mScreen = screen;
        mTvName = tvName != null && !tvName.isEmpty() ? tvName : AppLanguage.getString(mContext, R.string.mobile_cast_tv_default);
        CastPrefs.saveScreen(mContext, screen.screenId, mTvName);
        LoungeClient client = new LoungeClient(CastPrefs.deviceId(mContext), "SmarterTube (" + Build.MODEL + ")");
        mClient = client;
        client.connect(screen, new LoungeClient.Listener() {
            @Override
            public void onBound() {
                if (videoId != null) { // null = silent rebind after a token refresh: keep what we know
                    mPlayback.reset(videoId, positionMs, System.currentTimeMillis());
                    mTitle = title;
                    client.send(LoungeProtocol.setPlaylist(videoId, positionMs));
                }
                client.send(LoungeProtocol.simple("getNowPlaying"));
                StatsPrefs.markCastUsed(mContext);
                mState = State.CONNECTED;
                mMain.post(() -> {
                    notifyChanged();
                    if (callback != null) callback.onSuccess();
                });
            }

            @Override
            public void onEvent(LoungeProtocol.Event event) {
                Log.d(TAG, "event %s", event.name);
                if (mPlayback.apply(event, System.currentTimeMillis())) {
                    mMain.post(CastController.this::notifyChanged);
                }
            }

            @Override
            public void onClosed(boolean expired) {
                handleClosed(client, expired, callback);
            }
        });
    }

    private void handleClosed(LoungeClient client, boolean expired, Callback callback) {
        if (client != mClient) {
            return; // an old session
        }
        if (expired && mState == State.CONNECTED && !mRetriedExpired && mScreen != null) {
            // Token or session timed out mid-cast: get a new token and rebind once.
            mRetriedExpired = true;
            mIo.execute(() -> {
                try {
                    String token = LoungeClient.refreshToken(mScreen.screenId);
                    if (token != null && client == mClient) {
                        startSession(mScreen.withToken(token), mTvName, null, mTitle, -1, null);
                        return;
                    }
                } catch (IOException e) {
                    Log.d(TAG, "token refresh failed: %s", e.getMessage());
                }
                lost(client);
            });
            return;
        }
        boolean wasConnecting = mState == State.CONNECTING;
        lost(client);
        if (wasConnecting && callback != null) {
            mMain.post(() -> callback.onFailure(AppLanguage.getString(mContext, R.string.mobile_cast_error_unreachable)));
        }
    }

    private void lost(LoungeClient client) {
        if (client != mClient) {
            return;
        }
        mClient = null;
        mState = State.DISCONNECTED;
        mMain.post(this::notifyChanged);
    }

    /** The TV answered over HTTP but has no (launchable) YouTube app at the DIAL address. */
    private static final class DialAppNotFoundException extends IOException {
        DialAppNotFoundException(String message) {
            super(message);
        }
    }

    /** DIAL launch: check the app resource, then tell the TV's YouTube app to start and register our pairing code. */
    private void launchDial(String appUrl, String pairingCode) throws IOException {
        Network lan = CastNetwork.lan(mContext);
        URL url = new URL(appUrl);

        // Step 1: GET the app resource (state, and proves the path exists).
        HttpURLConnection get = open(url, lan);
        try {
            get.setRequestMethod("GET");
            int status = get.getResponseCode();
            String body = status == 200 ? DialDiscovery.readAll(get.getInputStream()) : "";
            Log.d(TAG, "DIAL GET %s -> HTTP %s, state=%s, body=%s", appUrl, status, DialProtocol.parseAppState(body), body);
            if (status == 404) {
                throw new DialAppNotFoundException("DIAL app resource HTTP 404 at " + appUrl);
            }
        } finally {
            get.disconnect();
        }

        // Step 2: POST the launch.
        HttpURLConnection post = open(url, lan);
        try {
            post.setRequestMethod("POST");
            post.setDoOutput(true);
            post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            byte[] body = DialProtocol.launchBody(pairingCode).getBytes("UTF-8");
            post.setFixedLengthStreamingMode(body.length);
            post.getOutputStream().write(body);
            int code = post.getResponseCode();
            Log.d(TAG, "DIAL POST %s -> HTTP %s, Location=%s", appUrl, code, post.getHeaderField("Location"));
            if (code == 404) {
                throw new DialAppNotFoundException("DIAL launch HTTP 404 at " + appUrl);
            }
            if (code != 200 && code != 201) {
                throw new IOException("DIAL launch HTTP " + code);
            }
        } finally {
            post.disconnect();
        }
    }

    private static HttpURLConnection open(URL url, Network lan) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) (lan != null ? lan.openConnection(url) : url.openConnection());
        connection.setConnectTimeout(4_000);
        connection.setReadTimeout(6_000);
        return connection;
    }

    private void fail(Callback callback, int messageRes) {
        mState = State.DISCONNECTED;
        mMain.post(() -> {
            notifyChanged();
            if (callback != null) callback.onFailure(AppLanguage.getString(mContext, messageRes));
        });
    }

    // ---- Remote control ----

    public void play() {
        send(LoungeProtocol.simple("play"));
        mPlayback.assume(LoungeProtocol.STATE_PLAYING, mPlayback.positionAt(System.currentTimeMillis()), System.currentTimeMillis());
        notifyChanged();
    }

    public void pause() {
        send(LoungeProtocol.simple("pause"));
        long now = System.currentTimeMillis();
        mPlayback.assume(LoungeProtocol.STATE_PAUSED, mPlayback.positionAt(now), now);
        notifyChanged();
    }

    public void seekTo(long positionMs) {
        send(LoungeProtocol.seekTo(positionMs));
        mPlayback.assume(mPlayback.state, positionMs, System.currentTimeMillis());
        notifyChanged();
    }

    public void next() {
        send(LoungeProtocol.simple("next"));
    }

    public void previous() {
        send(LoungeProtocol.simple("previous"));
    }

    public void setVolume(int volume) {
        send(LoungeProtocol.setVolume(volume));
        mPlayback.volume = Math.max(0, Math.min(100, volume));
    }

    /** Plays another video on the TV we are connected to. */
    public void playVideo(String videoId, String title, long positionMs) {
        mTitle = title;
        mPlayback.reset(videoId, positionMs, System.currentTimeMillis());
        send(LoungeProtocol.setPlaylist(videoId, positionMs));
        notifyChanged();
    }

    /** Ends the session and tells the TV to stop. */
    public void stopCasting() {
        send(LoungeProtocol.simple("stopVideo"));
        // Give the command a moment to go out before the sender thread is shut down.
        mMain.postDelayed(this::disconnect, 400);
    }

    /** Ends our session; the TV keeps playing. Returns the position it was at, for "play on this phone". */
    public long disconnect() {
        long position = mPlayback.positionAt(System.currentTimeMillis());
        disconnectInternal();
        notifyChanged();
        return position;
    }

    private void disconnectInternal() {
        LoungeClient client = mClient;
        mClient = null;
        if (client != null) {
            client.close();
        }
        mState = State.DISCONNECTED;
    }

    private void send(java.util.Map<String, String> command) {
        LoungeClient client = mClient;
        if (client != null) {
            client.send(command);
        }
    }

    private void notifyChanged() {
        for (Listener listener : mListeners) {
            listener.onCastChanged();
        }
    }
}
