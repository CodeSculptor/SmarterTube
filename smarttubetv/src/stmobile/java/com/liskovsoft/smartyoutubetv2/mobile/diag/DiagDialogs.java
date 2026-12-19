package com.liskovsoft.smartyoutubetv2.mobile.diag;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.mobile.stats.DiagUpload;
import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * "Send diagnostics" (About screen). The user presses the button, sees exactly what would be sent,
 * and chooses: upload it and get a short code to tell the developer, or share it as text.
 * Nothing is sent without that confirmation, whatever the anonymous-stats setting is.
 */
public final class DiagDialogs {
    private DiagDialogs() {}

    public static void show(Activity activity) {
        final String report = DiagReport.build(facts(activity), DiagLog.read());

        TextView text = new TextView(activity);
        text.setText(report);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        text.setTextIsSelectable(true);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density);
        text.setPadding(pad, pad / 2, pad, pad / 2);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(text);

        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle(R.string.mobile_diag_title)
                .setView(scroll)
                .setNeutralButton(R.string.mobile_diag_share, (d, w) -> share(activity, report))
                .setNegativeButton(android.R.string.cancel, null);
        if (DiagUpload.isConfigured(activity)) {
            b.setPositiveButton(R.string.mobile_diag_send, (d, w) -> upload(activity, report));
        }
        b.show();
    }

    private static void upload(Activity activity, String report) {
        Toast.makeText(activity, R.string.mobile_diag_sending, Toast.LENGTH_SHORT).show();
        final Handler main = new Handler(Looper.getMainLooper());
        DiagUpload.send(activity, report, code -> main.post(() -> {
            if (activity.isFinishing()) {
                return;
            }
            if (code != null) {
                showCode(activity, code);
            } else {
                new AlertDialog.Builder(activity)
                        .setMessage(R.string.mobile_diag_failed)
                        .setPositiveButton(R.string.mobile_diag_share, (d, w) -> share(activity, report))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        }));
    }

    private static void showCode(Activity activity, String code) {
        new AlertDialog.Builder(activity)
                .setTitle(code)
                .setMessage(activity.getString(R.string.mobile_diag_code_message, code))
                .setPositiveButton(R.string.mobile_diag_copy, (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("code", code));
                        Toast.makeText(activity, R.string.mobile_diag_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    private static void share(Activity activity, String report) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "SmarterTube diagnostics")
                .putExtra(Intent.EXTRA_TEXT, report);
        try {
            activity.startActivity(Intent.createChooser(send, activity.getString(R.string.mobile_diag_share)));
        } catch (Exception ignored) {
        }
    }

    private static Map<String, String> facts(Context context) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("App", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        m.put("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        m.put("Phone", Build.MANUFACTURER + " " + Build.MODEL);
        m.put("Signed in", String.valueOf(isSignedIn()));
        try {
            m.put("Fullscreen mode", String.valueOf(GeneralData.instance(context).isFullscreenModeEnabled()));
            m.put("Background mode", String.valueOf(PlayerData.instance(context).getBackgroundMode()));
            m.put("Playback mode", String.valueOf(PlayerData.instance(context).getPlaybackMode()));
        } catch (Throwable ignored) {
        }
        return m;
    }

    private static boolean isSignedIn() {
        try {
            return com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance().isSigned();
        } catch (Throwable t) {
            return false;
        }
    }
}
