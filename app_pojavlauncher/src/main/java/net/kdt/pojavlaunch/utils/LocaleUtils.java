package net.kdt.pojavlaunch.utils;


import static net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF;
import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_FORCE_ENGLISH;

import android.content.*;
import android.content.res.*;
import android.os.Build;
import android.os.LocaleList;

import androidx.preference.*;

import net.kdt.pojavlaunch.fxk.FxkLocaleManager;

import java.util.*;

public class LocaleUtils extends ContextWrapper {

    public LocaleUtils(Context base) {
        super(base);
    }

    public static ContextWrapper setLocale(Context context) {
        try {
            if (DEFAULT_PREF == null) {
                DEFAULT_PREF = PreferenceManager.getDefaultSharedPreferences(context);
                // Too early to initialize all prefs here, as this is called by PojavApplication
                // before storage checks are done and before the storage paths are initialized.
                // So only initialize PREF_FORCE_ENGLISH for the check below.
                PREF_FORCE_ENGLISH = DEFAULT_PREF.getBoolean("force_english", false);
            }

            Locale locale = FxkLocaleManager.resolveLocale(context);
            if (locale != null) {
                Resources resources = context.getResources();
                Configuration configuration = new Configuration(resources.getConfiguration());
                configuration.setLocale(locale);
                try {
                    Locale.setDefault(locale);
                } catch (Throwable ignored) {
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    try {
                        LocaleList localeList = new LocaleList(locale);
                        LocaleList.setDefault(localeList);
                        configuration.setLocales(localeList);
                    } catch (Throwable ignored) {
                    }
                }
                try {
                    resources.updateConfiguration(configuration, resources.getDisplayMetrics());
                } catch (Throwable ignored) {
                }
                // Keep the application context (used by background helpers for status/toast strings)
                // in sync with the language picked in the running activity.
                try {
                    Context appContext = context.getApplicationContext();
                    if (appContext != null && appContext != context) {
                        Resources appResources = appContext.getResources();
                        appResources.updateConfiguration(configuration, appResources.getDisplayMetrics());
                    }
                } catch (Throwable ignored) {
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    try {
                        context = context.createConfigurationContext(configuration);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
            // Locale customisation must never prevent the launcher from starting.
        }

        return new LocaleUtils(context);
    }
}
