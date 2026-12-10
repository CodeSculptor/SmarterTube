package com.liskovsoft.smartyoutubetv2.mobile.ui.miniplayer;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.liskovsoft.smartyoutubetv2.mobile.ui.browse.MobileBrowseActivity;
import com.liskovsoft.smartyoutubetv2.mobile.ui.playback.MobilePlaybackActivity;

import java.util.List;

/**
 * The player lives in its own task (taskAffinity in the manifest) so it can stay parked while the
 * browse screens are used (#96). These helpers find the other (browse) task and bring it forward.
 */
public final class MiniPlayerTasks {
    private MiniPlayerTasks() {}

    /** The app's browse task (any task whose root is not the player), or null when there is none. */
    private static ActivityManager.AppTask findBrowseTask(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return null; // getAppTasks() is API 21 (#116)
        }
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.AppTask> tasks = am != null ? am.getAppTasks() : null;
            if (tasks == null) {
                return null;
            }
            String player = MobilePlaybackActivity.class.getName();
            for (ActivityManager.AppTask task : tasks) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                Intent base = info != null ? info.baseIntent : null;
                ComponentName root = base != null ? base.getComponent() : null;
                if (root != null && !player.equals(root.getClassName()) && !isEmpty(info)) {
                    return task;
                }
            }
        } catch (RuntimeException e) {
            // Task lookup is best effort; callers fall back to starting Home.
        }
        return null;
    }

    /**
     * A task with no screens left is only a Recents entry: bringing it forward replays the intent
     * that created it, so after a cold start from a link the same video would just open again.
     */
    @SuppressWarnings("deprecation")
    private static boolean isEmpty(ActivityManager.RecentTaskInfo info) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? info.numActivities == 0 : info.id == -1;
    }

    public static boolean hasBrowseTask(Context context) {
        return findBrowseTask(context) != null;
    }

    /** Extra on the expand intent: the player slides up into view (see MobilePlaybackActivity). */
    public static final String EXTRA_EXPAND = "mini_player_expand";

    /** Expand: bring the (parked) player to the front; it animates itself in. */
    public static void expandPlayer(Context context) {
        Intent intent = new Intent(context, MobilePlaybackActivity.class).putExtra(EXTRA_EXPAND, true);
        context.startActivity(intent);
    }

    /** Bring the browse task to the front as it was left. False when there is none. */
    public static boolean bringBrowseForward(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            // No task list on Android 4.4: Home is singleTask, so starting it brings its task forward.
            context.startActivity(new Intent(context, MobileBrowseActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        ActivityManager.AppTask task = findBrowseTask(context);
        if (task == null) {
            return false;
        }
        try {
            task.moveToFront();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
