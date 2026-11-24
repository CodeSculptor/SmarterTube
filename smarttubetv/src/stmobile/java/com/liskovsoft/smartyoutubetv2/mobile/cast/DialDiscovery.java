package com.liskovsoft.smartyoutubetv2.mobile.cast;

import android.content.Context;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;

/**
 * One SSDP search for SmartTube TVs (DIAL), run while the device picker is open.
 *
 * <p>Holds a {@link WifiManager.MulticastLock} only for the few seconds of a search, so nothing is held
 * (and no battery used) once the picker is closed. Replies are unicast; some phones still drop them
 * without the lock. Callbacks run on the main thread.
 */
final class DialDiscovery {
    private static final String TAG = DialDiscovery.class.getSimpleName();
    private static final int LISTEN_MS = 3_500;
    private static final int HTTP_TIMEOUT_MS = 2_500;

    interface Listener {
        void onDevice(CastDevice device);

        /** The search finished (or was cancelled never calls this). */
        void onDone();
    }

    private final Context mContext;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private volatile boolean mCancelled;
    private volatile MulticastSocket mSocket;

    DialDiscovery(Context context) {
        mContext = context.getApplicationContext();
    }

    void start(Listener listener) {
        mCancelled = false;
        Thread thread = new Thread(() -> run(listener), "CastDiscovery");
        thread.setDaemon(true);
        thread.start();
    }

    void cancel() {
        mCancelled = true;
        MulticastSocket socket = mSocket;
        if (socket != null) {
            socket.close();
        }
    }

    private void run(Listener listener) {
        WifiManager wifi = (WifiManager) mContext.getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = null;
        if (wifi != null) {
            lock = wifi.createMulticastLock(TAG);
            lock.setReferenceCounted(false);
            lock.acquire();
        }
        try {
            search(listener);
        } catch (IOException e) {
            Log.d(TAG, "Search ended: %s", e.getMessage());
        } finally {
            MulticastSocket socket = mSocket;
            if (socket != null) {
                socket.close();
            }
            if (lock != null && lock.isHeld()) {
                lock.release();
            }
        }
        if (!mCancelled) {
            mMain.post(listener::onDone);
        }
    }

    private void search(Listener listener) throws IOException {
        Network lan = CastNetwork.lan(mContext);
        MulticastSocket socket = new MulticastSocket();
        mSocket = socket;
        if (lan != null) {
            lan.bindSocket(socket);
        }
        socket.setSoTimeout(500);
        socket.setTimeToLive(2);

        byte[] request = DialProtocol.searchRequest().getBytes("UTF-8");
        InetAddress group = InetAddress.getByName(DialProtocol.SSDP_ADDRESS);
        // UDP can lose the first datagram; send twice.
        socket.send(new DatagramPacket(request, request.length, group, DialProtocol.SSDP_PORT));
        socket.send(new DatagramPacket(request, request.length, group, DialProtocol.SSDP_PORT));

        Set<String> seen = new HashSet<>();
        byte[] buffer = new byte[2048];
        long end = System.currentTimeMillis() + LISTEN_MS;
        while (!mCancelled && System.currentTimeMillis() < end) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(packet);
            } catch (SocketTimeoutException e) {
                continue;
            }
            String location = DialProtocol.parseSearchReply(new String(packet.getData(), 0, packet.getLength(), "UTF-8"));
            if (location == null || !seen.add(location)) {
                continue;
            }
            CastDevice device = describe(location, lan);
            if (device != null && !mCancelled) {
                mMain.post(() -> {
                    if (!mCancelled) {
                        listener.onDevice(device);
                    }
                });
            }
        }
    }

    /** Fetches {@code dd.xml}; the {@code Application-URL} header tells where the YouTube app lives. */
    private static CastDevice describe(String location, Network lan) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(location);
            connection = (HttpURLConnection) (lan != null ? lan.openConnection(url) : url.openConnection());
            connection.setConnectTimeout(HTTP_TIMEOUT_MS);
            connection.setReadTimeout(HTTP_TIMEOUT_MS);
            int status = connection.getResponseCode();
            String applicationUrl = connection.getHeaderField("Application-URL");
            String xml = status == 200 ? readAll(connection.getInputStream()) : null;
            Log.d(TAG, "dd.xml %s -> HTTP %s, Application-URL=%s", location, status, applicationUrl);
            if (status != 200) {
                return null;
            }
            String appUrl = DialProtocol.appUrl(applicationUrl);
            DialProtocol.Description description = DialProtocol.parseDescription(xml);
            if (appUrl == null || description == null) {
                Log.d(TAG, "dd.xml %s ignored (no Application-URL or device): %s", location, xml);
                return null;
            }
            Log.d(TAG, "Found %s manufacturer=%s model=%s smartTube=%s appUrl=%s", description.friendlyName,
                    description.manufacturer, description.modelName, description.isSmartTube(), appUrl);
            return new CastDevice(description.friendlyName, description.udn, appUrl, description.isSmartTube());
        } catch (IOException e) {
            Log.d(TAG, "Can't read %s: %s", location, e.getMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[2048];
        int read;
        while ((read = in.read(chunk)) > 0 && out.size() < 64 * 1024) {
            out.write(chunk, 0, read);
        }
        return out.toString("UTF-8");
    }
}
