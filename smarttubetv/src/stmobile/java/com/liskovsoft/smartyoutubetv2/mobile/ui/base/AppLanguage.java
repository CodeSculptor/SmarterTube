package com.liskovsoft.smartyoutubetv2.mobile.ui.base;

import android.content.Context;
import android.content.res.Configuration;
import com.liskovsoft.sharedutils.locale.LocaleUpdater;

import java.util.Locale;

/**
 * Activities that extend MotherActivity get the in-app language from it. Plain AppCompat
 * activities, services, workers and the application context don't, so they take it from here.
 */
public final class AppLanguage {
    private AppLanguage() {
    }

    /** {@code context} with the in-app language applied; unchanged when it follows the system. */
    public static Context wrap(Context context) {
        Locale locale = LocaleUpdater.getSavedLocale(context);
        if (locale == null) {
            return context;
        }
        // Override the locale only: anything else set here would stick across rotation and theme
        // changes (a fontScale of 0 means "not set").
        Configuration override = new Configuration();
        override.fontScale = 0;
        override.setLocale(locale);
        return context.createConfigurationContext(override);
    }

    public static String getString(Context context, int resId, Object... args) {
        return wrap(context).getResources().getString(resId, args);
    }
}
