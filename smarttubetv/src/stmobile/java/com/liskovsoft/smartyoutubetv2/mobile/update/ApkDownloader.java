package com.liskovsoft.smartyoutubetv2.mobile.update;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.widget.Toast;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * Downloads the update APK with the system {@link DownloadManager} instead of handing the URL to
 * a browser. Browser Custom Tabs (e.g. Brave) can leave the file as a hidden ".pending" download
 * stuck at 100% so the APK never appears. The system downloader always finalises the file and
 * shows a notification; {@link ApkInstaller} also opens the installer when it finishes.
 *
 * <p>The file goes to the public Downloads folder, or to the app's own external folder on Android
 * versions before 10 when the storage permission isn't granted.
 *
 * <p>Android 7.0 and older open the URL in a browser instead: their system certificate store
 * doesn't trust GitHub's download host, so {@link DownloadManager} retries forever. Browsers bring
 * their own certificates. The same fallback applies if the download can't be enqueued.
 */
public final class ApkDownloader {
    private static final String TAG = ApkDownloader.class.getSimpleName();

    private ApkDownloader() {
    }

    public static void download(Context context, String url) {
        if (url == null) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            openInBrowser(context, url);
            return;
        }
        try {
            DownloadManager dm = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                throw new IllegalStateException("No DownloadManager");
            }
            String name = Uri.parse(url).getLastPathSegment();
            if (name == null || !name.toLowerCase().endsWith(".apk")) {
                name = "SmarterTube-update.apk";
            }
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                    .setTitle(name)
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            long id;
            try {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                id = dm.enqueue(request);
            } catch (SecurityException e) {
                request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name);
                id = dm.enqueue(request);
            }
            ApkInstaller.track(context, id);
            Toast.makeText(context, R.string.mobile_update_downloading, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.e(TAG, "DownloadManager failed, opening URL instead: %s", e.getMessage());
            openInBrowser(context, url);
        }
    }

    private static void openInBrowser(Context context, String url) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }
}
