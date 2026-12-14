package com.liskovsoft.smartyoutubetv2.mobile.update;

import android.app.Activity;
import android.app.Application;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.mobile.ui.playback.MobilePlaybackActivity;
import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity;

import java.lang.ref.WeakReference;

/**
 * Opens the system installer when an update started by {@link ApkDownloader} has finished, so the
 * user doesn't have to find and tap the download notification. Android only lets an app do that
 * from the foreground, and it shouldn't interrupt a video, so otherwise it waits for the next
 * suitable screen. Android itself asks the user to allow installs from SmarterTube the first time.
 * The installer is opened once; after that the download notification is still there.
 */
public final class ApkInstaller {
    private static final String TAG = ApkInstaller.class.getSimpleName();
    private static final String PREFS_NAME = "mobile_update_install_prefs";
    private static final String KEY_DOWNLOAD_ID = "download_id";
    private static final String KEY_FROM_VERSION = "from_version";
    private static final long MAX_AGE_MS = 24 * 60 * 60 * 1000L;

    @Nullable
    private static WeakReference<Activity> sResumed;

    private ApkInstaller() {
    }

    /** Remembers the download to install. */
    static void track(Context context, long downloadId) {
        prefs(context).edit()
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .putString(KEY_FROM_VERSION, BuildConfig.VERSION_NAME)
                .apply();
    }

    /** Call once from {@code Application.onCreate}. */
    public static void register(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                sResumed = new WeakReference<>(activity);
                installIfReady(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
                if (sResumed != null && sResumed.get() == activity) {
                    sResumed = null;
                }
            }

            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Activity activity = sResumed != null ? sResumed.get() : null;
                if (activity != null) {
                    installIfReady(activity);
                }
            }
        };
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) {
            // Sent by the download provider's app, not by the system, so it must be exported.
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }
    }

    private static void installIfReady(Activity activity) {
        SharedPreferences prefs = prefs(activity);
        long id = prefs.getLong(KEY_DOWNLOAD_ID, -1);
        // Splash closes itself at once, and the player shouldn't be interrupted.
        if (id == -1 || activity instanceof SplashActivity || activity instanceof MobilePlaybackActivity) {
            return;
        }
        if (!BuildConfig.VERSION_NAME.equals(prefs.getString(KEY_FROM_VERSION, null))) {
            forget(prefs); // already updated
            return;
        }
        try {
            DownloadManager dm = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
            int status;
            long finishedAt;
            try (Cursor cursor = dm.query(new DownloadManager.Query().setFilterById(id))) {
                if (cursor == null || !cursor.moveToFirst()) {
                    forget(prefs); // cancelled or removed
                    return;
                }
                status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                finishedAt = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP));
            }
            if (status == DownloadManager.STATUS_FAILED) {
                forget(prefs);
                return;
            }
            if (status != DownloadManager.STATUS_SUCCESSFUL) {
                return;
            }
            forget(prefs);
            if (System.currentTimeMillis() - finishedAt > MAX_AGE_MS) {
                return;
            }
            // A content:// URI: only Android 7.1 and up download this way (see ApkDownloader).
            Uri uri = dm.getUriForDownloadedFile(id);
            if (uri != null) {
                activity.startActivity(new Intent(Intent.ACTION_INSTALL_PACKAGE)
                        .setData(uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }
        } catch (Exception e) {
            Log.e(TAG, "Couldn't open the installer: %s", e.getMessage());
            forget(prefs);
        }
    }

    private static void forget(SharedPreferences prefs) {
        prefs.edit().remove(KEY_DOWNLOAD_ID).remove(KEY_FROM_VERSION).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
