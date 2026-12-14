package com.liskovsoft.smartyoutubetv2.mobile.ui.dialogs;

import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Upstream lists "Fullscreen mode (without system bars)" under User interface &gt; Misc. On a phone
 * that is the setting people need when the app draws under the status bar or into the rounded
 * corners, so it is shown first on that screen, under a plainer label. Only the displayed list is
 * rearranged: the shared presenter, its callback (including the restart notice) and the TV app are
 * untouched.
 */
public final class SystemBarsSetting {
    private SystemBarsSetting() {
    }

    /**
     * @return {@code categories} with the fullscreen option moved to the top as a switch, or the same
     * list when it doesn't contain that option (every screen except User interface).
     */
    public static List<OptionCategory> promote(Context context, List<OptionCategory> categories) {
        if (context == null || categories == null) {
            return categories;
        }
        String upstreamLabel = context.getString(com.liskovsoft.smartyoutubetv2.common.R.string.fullscreen_mode);
        for (int i = 0; i < categories.size(); i++) {
            OptionCategory category = categories.get(i);
            if (category == null || category.type != OptionCategory.TYPE_CHECKBOX_LIST || category.options == null) {
                continue;
            }
            for (OptionItem option : category.options) {
                if (!upstreamLabel.contentEquals(String.valueOf(option.getTitle()))) {
                    continue;
                }
                // Copies: the presenter keeps its own list and may hand it to us again.
                List<OptionItem> rest = new ArrayList<>(category.options);
                rest.remove(option);
                List<OptionCategory> result = new ArrayList<>(categories);
                result.set(i, OptionCategory.from(category.id, category.type, category.title, rest));
                result.add(0, OptionCategory.singleSwitch(UiOptionItem.from(
                        context.getString(R.string.mobile_hide_system_bars),
                        toggled -> option.onSelect(toggled.isSelected()),
                        option.isSelected(),
                        // Lets Settings search still find it by the old name.
                        new SearchKeywords(upstreamLabel))));
                return result;
            }
        }
        return categories;
    }
}
