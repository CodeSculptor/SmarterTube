package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.RadioButton;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.RadioGroup;

import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.mobile.notifications.NotificationPollWorker;
import com.liskovsoft.smartyoutubetv2.mobile.stats.StatsDialogs;
import com.liskovsoft.smartyoutubetv2.mobile.stats.StatsReporter;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileCardAvatarPrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileRemoteControlPrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileNotificationPrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobilePlayerStylePrefs;
import com.liskovsoft.smartyoutubetv2.mobile.ui.prefs.MobileThemePrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The phone Settings list: the phone-only rows plus upstream's settings entries. Shared by the
 * Settings screen ({@link MobileSettingsActivity}) and the Settings section fallback in
 * {@link MobileBrowseFragment}.
 */
final class MobileSettingsRows {
    private static final int REQ_POST_NOTIFICATIONS = 4712;
    private static volatile boolean sThemeChanged;

    private MobileSettingsRows() {
    }

    /** True once after the Theme row changed the theme: the caller should recreate() to pick it up. */
    static boolean consumeThemeChanged() {
        boolean changed = sThemeChanged;
        sThemeChanged = false;
        return changed;
    }

    /**
     * The phone Settings list, grouped by topic with the most used groups first: the phone-only rows
     * (Theme, Player style, ...) sit in their groups next to upstream's entries, picked out by title.
     * Upstream's ColorScheme picker is TV-only (all 8 schemes are dark variants) and isn't
     * surfaced here, so Theme is a dedicated Day-Night dialog that drives {@link MobileThemePrefs}.
     */
    static List<SettingsItem> build(Activity context, List<SettingsItem> upstreamItems) {
        List<SettingsItem> items = new ArrayList<>();
        if (context == null) {
            if (upstreamItems != null) {
                items.addAll(upstreamItems);
            }
            return items;
        }

        Map<String, SettingsItem> upstream = new LinkedHashMap<>();
        if (upstreamItems != null) {
            for (SettingsItem item : upstreamItems) {
                upstream.put(item.title, item);
            }
        }
        // Not listed on phones. "About": upstream's TV-oriented panel; the drawer footer has ours.
        // Auto frame rate is a TV-side feature (docs/KNOWN_ISSUES.md). Remote control stays hidden
        // unless the user opts in via "Show Remote control" (#154).
        upstream.remove(context.getString(R.string.settings_about));
        boolean showRemote = MobileRemoteControlPrefs.isShown(context);
        SettingsItem remoteControl = upstream.remove(context.getString(R.string.settings_remote_control));
        upstream.remove(context.getString(R.string.auto_frame_rate));

        // Playback
        items.add(header(context, R.string.mobile_settings_group_playback));
        items.add(row(context, R.string.mobile_player_style_title,
                () -> showPlayerStylePicker(context), R.drawable.settings_player_style));
        take(context, upstream, items, R.string.settings_player);
        take(context, upstream, items, R.string.subtitle_category_title);
        items.add(row(context, R.string.mobile_swipe_gestures_title,
                () -> showSwipeGesturesToggle(context), R.drawable.settings_swipe_gestures));
        items.add(row(context, R.string.mobile_hold_speed_title,
                () -> showHoldSpeedToggle(context), R.drawable.settings_swipe_gestures));
        items.add(row(context, R.string.mobile_mini_player_title,
                () -> showMiniPlayerToggle(context), R.drawable.settings_player_style));
        take(context, upstream, items, R.string.content_block_provider);
        take(context, upstream, items, R.string.dearrow_provider);

        // Appearance
        items.add(header(context, R.string.mobile_settings_group_appearance));
        items.add(new PhoneSettingsItem(context.getString(R.string.mobile_theme_title),
                () -> showThemeDialog(context), R.drawable.settings_theme,
                context.getString(R.string.mobile_pure_black_title)));
        take(context, upstream, items, R.string.settings_main_ui);
        items.add(row(context, R.string.mobile_card_avatars_title,
                () -> showCardAvatarsToggle(context), R.drawable.settings_player_style));

        // Content & notifications
        items.add(header(context, R.string.mobile_settings_group_content));
        take(context, upstream, items, R.string.settings_general);
        take(context, upstream, items, R.string.settings_search);
        items.add(row(context, R.string.mobile_notifications_title,
                () -> showNotificationsToggle(context), R.drawable.settings_notifications));

        // Account & data
        items.add(header(context, R.string.mobile_settings_group_account));
        take(context, upstream, items, R.string.settings_accounts);
        take(context, upstream, items, R.string.settings_language_country);
        take(context, upstream, items, R.string.app_backup_restore);
        items.add(row(context, R.string.mobile_show_remote_control_title,
                () -> showRemoteControlToggle(context), R.drawable.settings_player_style));
        if (showRemote && remoteControl != null) {
            items.add(remoteControl);
        }
        if (StatsReporter.isConfigured(context)) {
            items.add(row(context, R.string.mobile_stats_title,
                    () -> StatsDialogs.showSettingsPicker(context), R.drawable.settings_stats));
        }
        // Anything a future upstream adds must still show up.
        items.addAll(upstream.values());
        return items;
    }

    private static SettingsItem header(Context context, int titleRes) {
        return new SettingsHeader(context.getString(titleRes));
    }

    private static SettingsItem row(Context context, int titleRes, Runnable onClick, int iconRes) {
        return new SettingsItem(context.getString(titleRes), onClick, iconRes);
    }

    /** Move one upstream entry, matched by its title, into the list. */
    private static void take(Context context, Map<String, SettingsItem> upstream,
                             List<SettingsItem> items, int titleRes) {
        SettingsItem item = upstream.remove(context.getString(titleRes));
        if (item != null) {
            items.add(item);
        }
    }

    /** Theme (System / Light / Dark) plus the pure-black switch, which only matters in dark. */
    private static void showThemeDialog(Activity context) {
        View view = LayoutInflater.from(context).inflate(R.layout.mobile_theme_dialog, null);
        RadioGroup group = view.findViewById(R.id.theme_modes);
        SwitchCompat pureBlack = view.findViewById(R.id.theme_pure_black);
        int[] ids = {R.id.theme_system, R.id.theme_light, R.id.theme_dark}; // Mode order
        MobileThemePrefs.Mode[] modes = MobileThemePrefs.Mode.values();
        MobileThemePrefs.Mode current = MobileThemePrefs.getMode(context);
        group.check(ids[current.ordinal()]);
        pureBlack.setChecked(MobileThemePrefs.isPureBlack(context));
        pureBlack.setEnabled(current != MobileThemePrefs.Mode.LIGHT);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_theme_title)
                .setView(view)
                .create();
        for (int i = 0; i < ids.length; i++) {
            MobileThemePrefs.Mode mode = modes[i];
            view.findViewById(ids[i]).setOnClickListener(v -> {
                dialog.dismiss();
                if (mode != current) {
                    MobileThemePrefs.setMode(context, mode);
                    applyTheme(context);
                }
            });
        }
        pureBlack.setOnCheckedChangeListener((button, checked) -> {
            dialog.dismiss();
            MobileThemePrefs.setPureBlack(context, checked);
            applyTheme(context);
        });
        dialog.show();
    }

    private static void applyTheme(Activity context) {
        // MotherActivity is a FragmentActivity (not AppCompatActivity), so setDefaultNightMode does
        // not auto-recreate. MobileActivity reads the pref in attachBaseContext, so a manual
        // recreate() pulls in the new uiMode override.
        // Screens underneath (Home under the Settings screen) re-check this when they resume.
        sThemeChanged = true;
        context.recreate();
    }

    /**
     * Phone-only "Player style" picker (#46): Classic / Modern / Tap to pause. Drives
     * {@link MobilePlayerStylePrefs}; the player reads it each time it resumes.
     */
    private static void showPlayerStylePicker(Activity context) {
        MobilePlayerStylePrefs.Style[] styles = MobilePlayerStylePrefs.Style.values();
        String[] labels = {
                context.getString(R.string.mobile_player_style_classic),
                context.getString(R.string.mobile_player_style_modern),
                context.getString(R.string.mobile_player_style_tap_to_pause),
        };
        int checked = MobilePlayerStylePrefs.getStyle(context).ordinal();
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_player_style_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    MobilePlayerStylePrefs.setStyle(context, styles[which]);
                    dialog.dismiss();
                })
                .show();
    }

    /** Phone-only "Swipe gestures" on / volume only / off (#48, #47); the player reads it when it resumes. */
    private static void showSwipeGesturesToggle(Activity context) {
        String exit = "\n" + context.getString(R.string.mobile_swipe_gestures_exit); // #178, with either choice
        String[] labels = {
                context.getString(R.string.mobile_swipe_gestures_on) + exit,
                context.getString(R.string.mobile_swipe_gestures_volume_only) + exit,
                context.getString(R.string.mobile_swipe_gestures_off),
        };
        int checked = !MobilePlayerStylePrefs.isSwipeGesturesEnabled(context) ? 2
                : MobilePlayerStylePrefs.isBrightnessSwipeEnabled(context) ? 0 : 1;
        // Not setSingleChoiceItems: its list measures these long labels a line too short each, which
        // left "Off" out of sight below the others.
        AlertDialog.Builder builder = new AlertDialog.Builder(context).setTitle(R.string.mobile_swipe_gestures_title);
        RadioGroup group = new RadioGroup(builder.getContext());
        float density = context.getResources().getDisplayMetrics().density;
        int side = Math.round(20 * density);
        int gap = Math.round(8 * density);
        group.setPadding(side, gap, side, gap);
        for (int i = 0; i < labels.length; i++) {
            RadioButton button = new RadioButton(builder.getContext());
            button.setId(i + 1);
            button.setText(labels[i]);
            button.setTextSize(16);
            button.setPadding(button.getPaddingLeft() + gap, gap, gap, gap);
            group.addView(button, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        group.check(checked + 1);
        ScrollView scroll = new ScrollView(builder.getContext());
        scroll.addView(group);
        AlertDialog dialog = builder.setView(scroll).create();
        for (int i = 0; i < labels.length; i++) {
            int which = i;
            group.getChildAt(i).setOnClickListener(v -> {
                MobilePlayerStylePrefs.setSwipeGesturesEnabled(context, which != 2);
                if (which != 2) {
                    MobilePlayerStylePrefs.setBrightnessSwipeEnabled(context, which == 0);
                }
                dialog.dismiss();
            });
        }
        dialog.show();
    }

    /** Phone-only "Hold for 2x" on/off; the player reads it when it resumes. */
    private static void showHoldSpeedToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_hold_speed_on),
                context.getString(R.string.mobile_hold_speed_off),
        };
        int checked = MobilePlayerStylePrefs.isHoldSpeedEnabled(context) ? 0 : 1;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_hold_speed_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    MobilePlayerStylePrefs.setHoldSpeedEnabled(context, which == 0);
                    dialog.dismiss();
                })
                .show();
    }

    /** Phone-only "Mini-player" on/off (#96); the player reads it when Back is pressed. */
    private static void showMiniPlayerToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_mini_player_on),
                context.getString(R.string.mobile_mini_player_off),
        };
        int checked = MobilePlayerStylePrefs.isMiniPlayerEnabled(context) ? 0 : 1;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_mini_player_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    MobilePlayerStylePrefs.setMiniPlayerEnabled(context, which == 0);
                    dialog.dismiss();
                })
                .show();
    }

    /**
     * Phone-only "Upload notifications" off / all / bell-only choice (Part 2 — push). Drives
     * {@link MobileNotificationPrefs} and (re)schedules {@link NotificationPollWorker}. On enable,
     * asks for the Android 13+ POST_NOTIFICATIONS permission via the host activity.
     */
    private static void showNotificationsToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_notifications_option_off),
                context.getString(R.string.mobile_notifications_option_all),
                context.getString(R.string.mobile_notifications_option_bell),
        };
        boolean enabled = MobileNotificationPrefs.isEnabled(context);
        int checked = !enabled ? 0 : MobileNotificationPrefs.isBellOnly(context) ? 2 : 1;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_notifications_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    boolean turnOn = which != 0;
                    dialog.dismiss();
                    if (turnOn) {
                        MobileNotificationPrefs.setBellOnly(context, which == 2);
                    }
                    if (turnOn == enabled) {
                        return;
                    }
                    MobileNotificationPrefs.setEnabled(context, turnOn);
                    MobileNotificationPrefs.setPrompted(context); // chose here; never prompt on launch
                    NotificationPollWorker.schedule(context);
                    if (turnOn) {
                        requestPostNotificationsPermission(context);
                    }
                })
                .show();
    }

    /**
     * Opt-in "Show Remote control" (#154), off by default. Reveals upstream's Remote control screen
     * so a phone/tablet can act as a cast receiver. The settings list is built once per screen, so
     * the Settings activity is recreated to show or hide the entry straight away.
     */
    private static void showRemoteControlToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_notifications_option_off),
                context.getString(R.string.mobile_show_remote_control_on),
        };
        int checked = MobileRemoteControlPrefs.isShown(context) ? 1 : 0;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_show_remote_control_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    boolean show = which == 1;
                    dialog.dismiss();
                    if (show != MobileRemoteControlPrefs.isShown(context)) {
                        MobileRemoteControlPrefs.setShown(context, show);
                        if (context instanceof MobileSettingsActivity) {
                            context.recreate();
                        }
                    }
                })
                .show();
    }

    /** Phone-only on/off for channel avatars on feed cards; cards pick it up the next time they bind. */
    private static void showCardAvatarsToggle(Activity context) {
        String[] labels = {
                context.getString(R.string.mobile_notifications_option_off),
                context.getString(R.string.mobile_notifications_option_on),
        };
        int checked = MobileCardAvatarPrefs.isEnabled(context) ? 1 : 0;
        new AlertDialog.Builder(context)
                .setTitle(R.string.mobile_card_avatars_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    MobileCardAvatarPrefs.setEnabled(context, which == 1);
                    dialog.dismiss();
                })
                .show();
    }

    /** Best-effort Android 13+ POST_NOTIFICATIONS request; posting silently no-ops without it. */
    private static void requestPostNotificationsPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(activity,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    activity, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
        }
    }
}
