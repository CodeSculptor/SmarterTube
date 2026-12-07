package com.liskovsoft.smartyoutubetv2.mobile.cast;

import android.app.Activity;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.List;

/**
 * "Play on…" device picker. Searches the Wi-Fi for SmartTube TVs while open (multicast lock held only
 * for that search), lists them, and offers a manual TV-code entry for networks that block discovery.
 *
 * <p>If a TV session already exists the video is simply sent to that TV, no picker.
 */
public final class CastPicker {
    private CastPicker() {}

    /**
     * Sends {@code videoId} to a TV. {@code onCasting} runs once the TV has the video (the caller pauses
     * its local player there); the remote screen is opened right after.
     */
    public static void show(Activity activity, String videoId, String title, long positionMs, Runnable onCasting) {
        CastController cast = CastController.instance(activity);
        if (cast.isConnected()) {
            cast.playVideo(videoId, title, positionMs);
            onCasting.run();
            CastRemoteActivity.start(activity);
            return;
        }
        if (!CastController.isAvailable(activity)) {
            Toast.makeText(activity, R.string.mobile_cast_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        new Picker(activity, videoId, title, positionMs, onCasting).open();
    }

    private static final class Picker {
        private final Activity mActivity;
        /** The playback activity's theme is not AppCompat, so every view/dialog here uses the app's AppCompat theme. */
        private final Context mUi;
        private final String mVideoId;
        private final String mTitle;
        private final long mPositionMs;
        private final Runnable mOnCasting;
        private final DialDiscovery mDiscovery;
        private final List<CastDevice> mDevices = new ArrayList<>();
        private final List<String> mLabels = new ArrayList<>();
        private AlertDialog mDialog;
        private TextView mStatus;
        private ArrayAdapter<String> mAdapter;
        private ListView mList;
        private boolean mBusy;

        Picker(Activity activity, String videoId, String title, long positionMs, Runnable onCasting) {
            mActivity = activity;
            mUi = new ContextThemeWrapper(activity, R.style.Theme_SmarterTube_Mobile);
            mVideoId = videoId;
            mTitle = title;
            mPositionMs = positionMs;
            mOnCasting = onCasting;
            mDiscovery = new DialDiscovery(activity);
        }

        void open() {
            int pad = (int) (16 * mActivity.getResources().getDisplayMetrics().density);
            LinearLayout content = new LinearLayout(mUi);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(pad, pad / 2, pad, 0);

            mStatus = new TextView(mUi);
            mStatus.setText(R.string.mobile_cast_searching);
            content.addView(mStatus);

            // Always visible: the code works even when tapping a TV in the list doesn't, and the status
            // line above gets replaced by progress and error messages.
            TextView help = new TextView(mUi);
            help.setText(R.string.mobile_cast_code_help);
            help.setPadding(0, pad / 2, 0, 0);
            content.addView(help); // above the list, so a long list can't push it off screen

            mList = new ListView(mUi);
            mAdapter = new ArrayAdapter<>(mUi, android.R.layout.simple_list_item_1, mLabels);
            mList.setAdapter(mAdapter);
            mList.setOnItemClickListener((parent, view, position, id) -> {
                if (!mBusy && position < mDevices.size()) {
                    connect(mDevices.get(position));
                }
            });
            content.addView(mList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            mDialog = new AlertDialog.Builder(mUi)
                    .setTitle(R.string.mobile_cast_picker_title)
                    .setView(content)
                    .setPositiveButton(R.string.mobile_cast_enter_code, null) // wired below so it doesn't auto-dismiss
                    .setNegativeButton(R.string.mobile_cast_cancel, null)
                    .setOnDismissListener(d -> mDiscovery.cancel())
                    .create();
            mDialog.show();
            mDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> askForCode());

            mDiscovery.start(new DialDiscovery.Listener() {
                @Override
                public void onDevice(CastDevice device) {
                    for (CastDevice known : mDevices) {
                        if (known.appUrl.equals(device.appUrl)) {
                            return;
                        }
                    }
                    int at = device.smartTube ? 0 : mDevices.size(); // SmartTube TVs first
                    mDevices.add(at, device);
                    mLabels.add(at, device.smartTube ? device.name : mActivity.getString(R.string.mobile_cast_other_device, device.name));
                    mAdapter.notifyDataSetChanged();
                    mStatus.setText(R.string.mobile_cast_found);
                }

                @Override
                public void onDone() {
                    if (mDevices.isEmpty() && mDialog.isShowing() && !mBusy) {
                        mStatus.setText(R.string.mobile_cast_none_found);
                    }
                }
            });
        }

        private void connect(CastDevice device) {
            setBusy(mActivity.getString(R.string.mobile_cast_connecting, device.name));
            CastController.instance(mActivity).castViaDial(device, mVideoId, mTitle, mPositionMs, callback());
        }

        private void askForCode() {
            if (mBusy) {
                return;
            }
            EditText input = new EditText(mUi);
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
            input.setHint(R.string.mobile_cast_code_hint);
            new AlertDialog.Builder(mUi)
                    .setTitle(R.string.mobile_cast_code_title)
                    .setMessage(R.string.mobile_cast_code_steps)
                    .setView(input)
                    .setPositiveButton(R.string.mobile_cast_code_connect, (d, w) -> {
                        String code = input.getText().toString().trim();
                        if (!code.isEmpty()) {
                            setBusy(mActivity.getString(R.string.mobile_cast_connecting, mActivity.getString(R.string.mobile_cast_tv_default)));
                            CastController.instance(mActivity).castViaCode(code, mVideoId, mTitle, mPositionMs, callback());
                        }
                    })
                    .setNegativeButton(R.string.mobile_cast_cancel, null)
                    .show();
        }

        private CastController.Callback callback() {
            return new CastController.Callback() {
                @Override
                public void onSuccess() {
                    mDialog.dismiss();
                    if (!mActivity.isFinishing()) {
                        mOnCasting.run();
                        CastRemoteActivity.start(mActivity);
                    }
                }

                @Override
                public void onFailure(String message) {
                    mBusy = false;
                    mList.setEnabled(true);
                    mStatus.setText(message);
                }
            };
        }

        private void setBusy(String message) {
            mBusy = true;
            mList.setEnabled(false);
            mStatus.setText(message);
            mList.setVisibility(View.VISIBLE);
        }
    }
}
