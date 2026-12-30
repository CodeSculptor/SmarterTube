package com.liskovsoft.smartyoutubetv2.mobile.ui.about;

import com.liskovsoft.smartyoutubetv2.mobile.ui.base.AppLanguage;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.liskovsoft.smartyoutubetv2.mobile.ui.base.SystemBarInsets;
import com.liskovsoft.smartyoutubetv2.mobile.update.ApkDownloader;
import com.liskovsoft.smartyoutubetv2.mobile.update.MobileUpdateChecker;
import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * About screen — the fork-attribution surface. Shows app name, current version (from
 * the stmobile flavor block in build.gradle, NOT upstream defaultConfig), and explicit
 * credit + links to upstream SmartTube and this fork. This is the in-app "this is a
 * fork, not original code" disclosure.
 *
 * "Check for updates" does a real, scheme-aware check against the fork's GitHub releases
 * (see {@link MobileUpdateChecker}): it parses the SmarterTube version out of each release
 * tag, honours the release channel, and picks the APK for this device's ABI — rather than
 * the upstream AppUpdateChecker, which points at SmartTube's own (TV) release URLs.
 */
public class MobileAboutActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    private boolean mChecking;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.mobile_about_activity);
        SystemBarInsets.apply(this); // not a MobileActivity, so apply the #37 inset fix here

        ((TextView) findViewById(R.id.about_version))
                .setText(getString(R.string.mobile_about_version, BuildConfig.VERSION_NAME));

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        findViewById(R.id.link_upstream).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_upstream)));
        findViewById(R.id.link_website).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_website)));
        findViewById(R.id.link_star).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_fork)));
        findViewById(R.id.link_support).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_support)));
        findViewById(R.id.link_share).setOnClickListener(v -> shareApp());
        findViewById(R.id.link_report).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_report)));
        findViewById(R.id.link_diagnostics).setOnClickListener(v ->
                com.liskovsoft.smartyoutubetv2.mobile.diag.DiagDialogs.show(this));
        findViewById(R.id.link_telegram).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_telegram)));
        findViewById(R.id.link_discord).setOnClickListener(v ->
                openUrl(getString(R.string.mobile_about_url_discord)));

        findViewById(R.id.btn_check_updates).setOnClickListener(v -> checkForUpdates());
    }

    /**
     * Kicks off a scheme-aware update check. {@link MobileUpdateChecker} runs the network/parse
     * work off the main thread and calls back here on the main thread; we bail if finishing.
     */
    private void checkForUpdates() {
        if (mChecking) {
            return;
        }
        mChecking = true;
        ((TextView) findViewById(R.id.btn_check_updates)).setText(R.string.mobile_about_checking);

        MobileUpdateChecker.check(
                getString(R.string.mobile_about_url_releases_api),
                BuildConfig.VERSION_NAME,
                result -> {
                    mChecking = false;
                    if (isFinishing()) {
                        return;
                    }
                    ((TextView) findViewById(R.id.btn_check_updates))
                            .setText(R.string.mobile_about_check_updates);
                    showResult(result);
                });
    }

    private void showResult(MobileUpdateChecker.Result result) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);

        switch (result.status) {
            case UPDATE_AVAILABLE:
                builder.setMessage(getString(R.string.mobile_about_update_available, result.latestTag))
                        .setPositiveButton(R.string.mobile_about_download, (d, w) -> ApkDownloader.download(this, result.assetUrl))
                        .setNeutralButton(R.string.mobile_about_open_releases,
                                (d, w) -> openUrl(releaseOrFallback(result.releaseUrl)))
                        .setNegativeButton(android.R.string.cancel, null);
                break;
            case NO_COMPATIBLE_ASSET:
                builder.setMessage(getString(R.string.mobile_about_no_asset))
                        .setPositiveButton(R.string.mobile_about_open_releases,
                                (d, w) -> openUrl(releaseOrFallback(result.releaseUrl)))
                        .setNegativeButton(android.R.string.cancel, null);
                break;
            case ERROR:
                builder.setMessage(R.string.mobile_about_check_failed)
                        .setPositiveButton(R.string.mobile_about_open_releases,
                                (d, w) -> openUrl(getString(R.string.mobile_about_url_releases)))
                        .setNegativeButton(android.R.string.cancel, null);
                break;
            case UP_TO_DATE:
            default:
                builder.setMessage(getString(R.string.mobile_about_up_to_date, BuildConfig.VERSION_NAME))
                        .setPositiveButton(android.R.string.ok, null);
                break;
        }
        builder.show();
    }

    /** Fall back to the fork releases page when a release has no notes URL. */
    private String releaseOrFallback(@Nullable String releaseUrl) {
        return releaseUrl != null ? releaseUrl : getString(R.string.mobile_about_url_releases);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            // No browser installed (or it refused): show the address so it isn't a dead tap.
            Toast.makeText(this, getString(R.string.mobile_about_no_browser, url), Toast.LENGTH_LONG).show();
        }
    }

    private void shareApp() {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.mobile_about_share_text,
                        getString(R.string.mobile_about_url_website)));
        try {
            startActivity(Intent.createChooser(send, getString(R.string.mobile_about_link_share)));
        } catch (Exception ignored) {
        }
    }
}
