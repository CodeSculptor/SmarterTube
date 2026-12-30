package com.liskovsoft.smartyoutubetv2.mobile.update;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * One-time Home dialog about Android's developer verification: from 2027 a phone may refuse updates
 * to apps from unregistered developers until the user turns on a setting that takes a day to
 * unlock. It has to reach people before that, because afterwards they may not be able to install
 * the release that explains it. The steps live on the website so they can be corrected.
 */
public final class AndroidInstallsNotice {
    private static final String PREFS_NAME = "mobile_android_installs_notice";
    private static final String KEY_SHOWN = "shown";

    private AndroidInstallsNotice() {
    }

    /** {@code done} runs once the dialog is closed, or right away when there is nothing to show. */
    public static void maybeShowOnHome(Activity activity, Runnable done) {
        SharedPreferences prefs = activity.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        // Google applies the check to Android 8 and newer.
        if (Build.VERSION.SDK_INT < 26 || prefs.getBoolean(KEY_SHOWN, false)) {
            done.run();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.mobile_android_installs_title)
                .setMessage(R.string.mobile_android_installs_message)
                .setPositiveButton(R.string.mobile_android_installs_how, (d, w) -> openHelp(activity))
                .setNegativeButton(R.string.mobile_notifications_prompt_no, null)
                .setOnDismissListener(d -> {
                    // Recorded on dismiss, so a dialog lost to a rotation is offered again.
                    prefs.edit().putBoolean(KEY_SHOWN, true).apply();
                    done.run();
                })
                .show();
    }

    private static void openHelp(Activity activity) {
        String url = activity.getString(R.string.mobile_android_installs_url);
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            // No browser installed (or it refused): show the address so it isn't a dead tap.
            Toast.makeText(activity, activity.getString(R.string.mobile_about_no_browser, url), Toast.LENGTH_LONG).show();
        }
    }
}
