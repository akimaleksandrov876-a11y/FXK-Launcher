package net.kdt.pojavlaunch.fxk;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Build;

import androidx.preference.PreferenceManager;

import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.util.Locale;

/** Launcher language selection (PC-like), stored in the default shared preferences. */
public final class FxkLocaleManager {
    public static final String PREF_LANGUAGE = "fxk_language";

    /** Must stay in sync with @array/fxk_language_values. */
    public static final String[] LANGUAGE_TAGS = {
            "system", "en", "ru", "uk", "kk", "de", "fr", "es", "it", "pt-BR", "pl", "nl",
            "sv", "cs", "tr", "ar", "hi", "in", "vi", "th", "zh-CN", "zh-TW", "ja", "ko"
    };

    private FxkLocaleManager() {
    }

    public static SharedPreferences prefs(Context context) {
        if (LauncherPreferences.DEFAULT_PREF != null) return LauncherPreferences.DEFAULT_PREF;
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    public static String getSavedTag(Context context) {
        String tag = prefs(context).getString(PREF_LANGUAGE, "system");
        if (tag == null) return "system";
        for (String candidate : LANGUAGE_TAGS) {
            if (candidate.equals(tag)) return tag;
        }
        return "system";
    }

    public static int getSelectedIndex(Context context) {
        String tag = getSavedTag(context);
        for (int i = 0; i < LANGUAGE_TAGS.length; i++) {
            if (LANGUAGE_TAGS[i].equals(tag)) return i;
        }
        return 0;
    }

    @SuppressWarnings("deprecation")
    public static Locale getSystemLocale() {
        try {
            Resources system = Resources.getSystem();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                return system.getConfiguration().getLocales().get(0);
            }
            return system.getConfiguration().locale;
        } catch (Throwable ignored) {
            return Locale.getDefault();
        }
    }

    /** Effective locale: explicit selection wins, then force-English on System, then system locale. */
    public static Locale resolveLocale(Context context) {
        String tag = getSavedTag(context);
        if (!"system".equals(tag)) {
            return Locale.forLanguageTag(tag);
        }
        if (LauncherPreferences.PREF_FORCE_ENGLISH || prefs(context).getBoolean("force_english", false)) {
            return Locale.ENGLISH;
        }
        return getSystemLocale();
    }

    public static String getDisplayCode(Context context) {
        Locale locale = resolveLocale(context);
        String language = locale.getLanguage();
        if (language == null || language.isEmpty()) return "RU";
        return language.toUpperCase(Locale.ROOT);
    }
}
