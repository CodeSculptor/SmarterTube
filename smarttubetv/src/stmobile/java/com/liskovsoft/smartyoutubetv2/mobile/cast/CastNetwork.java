package com.liskovsoft.smartyoutubetv2.mobile.cast;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

/**
 * Finds the local network a TV can be on. Casting only works over Wi-Fi or Ethernet (SSDP is link-local
 * multicast), so the "Play on TV" entry is hidden when there is none, e.g. on mobile data only.
 *
 * <p>Discovery and the DIAL calls are bound to this network, so a VPN that captures the default route
 * does not swallow the multicast search. No runtime permission is needed for this: plain multicast
 * sockets and {@link ConnectivityManager} don't require {@code NEARBY_WIFI_DEVICES} (that one is for
 * Wi-Fi Aware / Wi-Fi Direct / scanning), only the install-time {@code ACCESS_NETWORK_STATE},
 * {@code CHANGE_WIFI_MULTICAST_STATE} and {@code INTERNET} the app already declares.
 */
final class CastNetwork {
    private CastNetwork() {}

    /** The Wi-Fi or Ethernet network (not a VPN), or null when the phone has none or is older than Android 5. */
    @SuppressWarnings("deprecation") // getAllNetworks: still the only call that works from API 21
    static Network lan(Context context) {
        if (Build.VERSION.SDK_INT < 21) {
            return null; // #129: getAllNetworks and Network binding don't exist on Android 4.4
        }
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return null;
        }
        try {
            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null
                        && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                        && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return network;
                }
            }
        } catch (RuntimeException e) {
            // SecurityException on exotic ROMs: treat as "no network", the feature just stays hidden.
        }
        return null;
    }

    static boolean isAvailable(Context context) {
        return lan(context) != null;
    }
}
