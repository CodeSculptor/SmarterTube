package com.liskovsoft.smartyoutubetv2.mobile.cast;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.UUID;

/**
 * Flavor-local storage for "Play on TV": the id this phone uses as a remote (random, never the
 * receiver id of this app) and the last TV it connected to, so the next cast skips pairing.
 * TV names stay on the device; nothing here is sent anywhere.
 */
final class CastPrefs {
    private static final String PREFS_NAME = "mobile_cast_prefs";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_SCREEN_ID = "screen_id";
    private static final String KEY_SCREEN_NAME = "screen_name";

    private CastPrefs() {}

    static String deviceId(Context context) {
        SharedPreferences p = prefs(context);
        String id = p.getString(KEY_DEVICE_ID, null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            p.edit().putString(KEY_DEVICE_ID, id).apply();
        }
        return id;
    }

    static void saveScreen(Context context, String screenId, String name) {
        prefs(context).edit().putString(KEY_SCREEN_ID, screenId).putString(KEY_SCREEN_NAME, name).apply();
    }

    /** Last TV's screen id, or null. */
    static String screenId(Context context) {
        return prefs(context).getString(KEY_SCREEN_ID, null);
    }

    static String screenName(Context context) {
        return prefs(context).getString(KEY_SCREEN_NAME, null);
    }

    static void forgetScreen(Context context) {
        prefs(context).edit().remove(KEY_SCREEN_ID).remove(KEY_SCREEN_NAME).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
