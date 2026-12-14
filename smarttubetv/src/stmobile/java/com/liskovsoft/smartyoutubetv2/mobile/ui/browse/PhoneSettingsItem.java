package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;

/** A Settings row that search also finds by words its title doesn't show. */
final class PhoneSettingsItem extends SettingsItem {
    final String searchWords;

    PhoneSettingsItem(String title, Runnable onClick, int imageResId, String searchWords) {
        super(title, onClick, imageResId);
        this.searchWords = searchWords;
    }
}
