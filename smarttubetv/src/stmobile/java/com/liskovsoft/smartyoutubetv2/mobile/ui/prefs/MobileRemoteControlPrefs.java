package com.liskovsoft.smartyoutubetv2.mobile.ui.prefs;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * stmobile-only opt-in (#154): show upstream's "Remote control" entry in the phone Settings.
 * Off by default; the entry is hidden otherwise (see docs/KNOWN_ISSUES.md).
 */
public final class MobileRemoteControlPrefs {
    private static final String PREFS_NAME = "mobile_remote_control_prefs";
    private static final String KEY_SHOW = "show_remote_control";

    private MobileRemoteControlPrefs() {}

    public static boolean isShown(Context context) {
        return prefs(context).getBoolean(KEY_SHOW, false);
    }

    public static void setShown(Context context, boolean shown) {
        prefs(context).edit().putBoolean(KEY_SHOW, shown).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
