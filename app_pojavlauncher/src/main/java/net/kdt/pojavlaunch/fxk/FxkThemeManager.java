package net.kdt.pojavlaunch.fxk;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.widget.TooltipCompat;
import androidx.core.widget.TextViewCompat;
import androidx.preference.PreferenceManager;

import net.kdt.pojavlaunch.R;

import java.io.File;

/**
 * Runtime themes and backgrounds for the FXK launcher, mirroring the PC FXK Visuals look:
 * accent palettes, gradient backgrounds, hero image and custom user background.
 */
public final class FxkThemeManager {
    public static final String PREF_THEME = "fxk_theme";
    public static final String PREF_BACKGROUND = "fxk_background";
    public static final String PREF_BG_DIM = "fxk_bg_dim";
    public static final String PREF_SNOWFALL = "fxk_snowfall";
    public static final String CUSTOM_BG_FILE = "fxk_background_custom.img";

    public static final class ThemePalette {
        public final String id;
        public final int bgDeep, bgMid, bgGlow;
        public final int accent, accentSoft, accentAlt;
        public final int playStart, playEnd;
        public final int textPrimary, textMuted;

        ThemePalette(String id, int bgDeep, int bgMid, int bgGlow,
                     int accent, int accentSoft, int accentAlt,
                     int playStart, int playEnd, int textMuted) {
            this.id = id;
            this.bgDeep = bgDeep;
            this.bgMid = bgMid;
            this.bgGlow = bgGlow;
            this.accent = accent;
            this.accentSoft = accentSoft;
            this.accentAlt = accentAlt;
            this.playStart = playStart;
            this.playEnd = playEnd;
            this.textPrimary = 0xFFF7F2FF;
            this.textMuted = textMuted;
        }
    }

    private static final ThemePalette NEW_YEAR = new ThemePalette("new_year",
            0xFF081326, 0xFF0D1D36, 0xFF122A45,
            0xFF57D5FA, 0xFF99F1FF, 0xFF559FFF,
            0xFF8EF5E1, 0xFF5ACFFF, 0xFFBDCEE4);
    private static final ThemePalette PURPLE = new ThemePalette("purple",
            0xFF07050D, 0xFF10081C, 0xFF1C0E2D,
            0xFFEC4899, 0xFFF0ABFC, 0xFFA855F7,
            0xFFF472B6, 0xFFEC4899, 0xFFA99BC4);
    private static final ThemePalette ROSE = new ThemePalette("rose",
            0xFF10050F, 0xFF1E0A22, 0xFF31103A,
            0xFFF43F5E, 0xFFFDA4AF, 0xFFD946EF,
            0xFFFB7185, 0xFFF43F5E, 0xFFB9A8C4);
    private static final ThemePalette OCEAN = new ThemePalette("ocean",
            0xFF040A16, 0xFF08172C, 0xFF0C2544,
            0xFF3B82F6, 0xFF93C5FD, 0xFF06B6D4,
            0xFF60A5FA, 0xFF3B82F6, 0xFF9FB3D1);
    private static final ThemePalette EMERALD = new ThemePalette("emerald",
            0xFF04120C, 0xFF082018, 0xFF0C3327,
            0xFF10B981, 0xFF6EE7B7, 0xFF34D399,
            0xFF34D399, 0xFF10B981, 0xFF9DC4B5);
    private static final ThemePalette SUNSET = new ThemePalette("sunset",
            0xFF140905, 0xFF241009, 0xFF3A1A0C,
            0xFFF97316, 0xFFFDBA74, 0xFFEF4444,
            0xFFFB923C, 0xFFF97316, 0xFFCDB0A0);
    private static final ThemePalette GRAPHITE = new ThemePalette("graphite",
            0xFF06070A, 0xFF0D0F14, 0xFF171A22,
            0xFF818CF8, 0xFFC7D2FE, 0xFF64748B,
            0xFFA5B4FC, 0xFF818CF8, 0xFFA5ACBA);

    private FxkThemeManager() {
    }

    private static SharedPreferences prefs(Context context) {
        if (net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF != null) {
            return net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF;
        }
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    public static String getSavedThemeId(Context context) {
        return prefs(context).getString(PREF_THEME, NEW_YEAR.id);
    }

    public static boolean isNewYear(Context context) {
        return NEW_YEAR.id.equals(getSavedThemeId(context));
    }

    public static String getSavedBackgroundId(Context context) {
        String bg = prefs(context).getString(PREF_BACKGROUND, "hero");
        return bg == null ? "hero" : bg;
    }

    public static boolean isDimEnabled(Context context) {
        return prefs(context).getBoolean(PREF_BG_DIM, true);
    }

    public static ThemePalette getTheme(Context context) {
        String id = getSavedThemeId(context);
        if (NEW_YEAR.id.equals(id)) return NEW_YEAR;
        if ("rose".equals(id)) return ROSE;
        if ("ocean".equals(id)) return OCEAN;
        if ("emerald".equals(id)) return EMERALD;
        if ("sunset".equals(id)) return SUNSET;
        if ("graphite".equals(id)) return GRAPHITE;
        return PURPLE;
    }

    public static File getCustomBackgroundFile(Context context) {
        return new File(context.getFilesDir(), CUSTOM_BG_FILE);
    }

    public static boolean hasCustomBackground(Context context) {
        File file = getCustomBackgroundFile(context);
        return file.isFile() && file.length() > 0;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int a = (int) (Color.alpha(c1) * inv + Color.alpha(c2) * ratio);
        int r = (int) (Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = (int) (Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = (int) (Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.argb(a, r, g, b);
    }

    private static int darken(int color, float factor) {
        int r = (int) (Color.red(color) * (1f - factor));
        int g = (int) (Color.green(color) * (1f - factor));
        int b = (int) (Color.blue(color) * (1f - factor));
        return Color.argb(Color.alpha(color), r, g, b);
    }

    private static GradientDrawable gradient(GradientDrawable.Orientation orientation, int[] colors) {
        return new GradientDrawable(orientation, colors);
    }

    private static GradientDrawable roundedSolid(int color, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable rootGradient(Context context) {
        ThemePalette t = getTheme(context);
        String bg = getSavedBackgroundId(context);
        int[] colors;
        if ("aurora".equals(bg)) {
            colors = new int[]{0xFF04121A, 0xFF0A1B33, 0xFF1B1245};
        } else if ("nebula".equals(bg)) {
            colors = new int[]{0xFF12051F, 0xFF2A0B3D, 0xFF0B1233};
        } else if ("midnight".equals(bg)) {
            colors = new int[]{0xFF020617, 0xFF0B1220, 0xFF1E293B};
        } else {
            colors = new int[]{t.bgDeep, t.bgMid, t.bgGlow};
        }
        return gradient(GradientDrawable.Orientation.TL_BR, colors);
    }

    private static int[] heroGradientColors(String bg) {
        if ("aurora".equals(bg)) return new int[]{0xFF0B4A6F, 0xFF312E81, 0xFF5B21B6};
        if ("nebula".equals(bg)) return new int[]{0xFF3B0764, 0xFF831843, 0xFF1E1B4B};
        if ("midnight".equals(bg)) return new int[]{0xFF0F172A, 0xFF1E293B, 0xFF0F172A};
        return null;
    }

    private static GradientDrawable cardGradient(Context context, ThemePalette t) {
        GradientDrawable drawable = gradient(GradientDrawable.Orientation.TL_BR, new int[]{
                withAlpha(blend(t.bgGlow, t.accentAlt, 0.08f), 0xF5),
                withAlpha(t.bgMid, 0xED)
        });
        drawable.setCornerRadius(dp(context, 18));
        drawable.setStroke(dp(context, 1), 0x19FFFFFF);
        return drawable;
    }

    private static GradientDrawable sidebarBackground(ThemePalette t) {
        return gradient(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{
                withAlpha(t.bgDeep, 0xFA), withAlpha(blend(t.bgDeep, t.bgMid, .6f), 0xF5)
        });
    }

    public static GradientDrawable createNavActive(Context context) {
        ThemePalette t = getTheme(context);
        GradientDrawable drawable = gradient(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{
                withAlpha(t.accent, 0x35), withAlpha(t.accentAlt, 0x28)
        });
        drawable.setCornerRadius(dp(context, 11));
        return drawable;
    }

    private static Drawable ripple(ThemePalette t, Drawable surface) {
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(t.accentSoft, 0x38)), surface, null);
    }

    public static Drawable createRowBackground(Context context, boolean clickable, boolean accent) {
        ThemePalette t = getTheme(context);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, 10));
        if (clickable) {
            drawable.setColor(accent ? withAlpha(t.accentAlt, 0x26) : withAlpha(t.accentAlt, 0x14));
            drawable.setStroke(dp(context, 1), withAlpha(t.accentSoft, accent ? 0x66 : 0x33));
        } else {
            drawable.setColor(0x12FFFFFF);
            drawable.setStroke(dp(context, 1), 0x14FFFFFF);
        }
        return clickable ? ripple(t, drawable) : drawable;
    }

    private static GradientDrawable playButtonDrawable(Context context, int start, int end) {
        GradientDrawable drawable = gradient(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{start, end});
        drawable.setCornerRadius(dp(context, 12));
        return drawable;
    }

    public static Drawable createPlayButtonBackground(Context context) {
        ThemePalette t = getTheme(context);
        StateListDrawable stateList = new StateListDrawable();
        GradientDrawable disabled = roundedSolid(blend(t.bgMid, t.accentSoft, .32f), 12, context);
        stateList.addState(new int[]{-android.R.attr.state_enabled}, disabled);
        GradientDrawable pressed = playButtonDrawable(context, darken(t.playStart, 0.22f), darken(t.playEnd, 0.30f));
        stateList.addState(new int[]{android.R.attr.state_pressed}, pressed);
        stateList.addState(new int[]{}, playButtonDrawable(context, t.playStart, t.playEnd));
        return stateList;
    }

    public static void applyActivityBackground(Activity activity) {
        ThemePalette t = getTheme(activity);
        activity.getWindow().setStatusBarColor(t.bgDeep);
        activity.getWindow().setNavigationBarColor(t.bgDeep);
        View content = activity.findViewById(android.R.id.content);
        if (content != null) content.setBackground(rootGradient(activity));
        View launcherRoot = activity.findViewById(R.id.launcher_root);
        if (launcherRoot != null) launcherRoot.setBackground(rootGradient(activity));
        android.widget.Spinner account = activity.findViewById(R.id.account_spinner);
        if (account != null) {
            account.setBackground(new InsetDrawable(ripple(t, roundedSolid(0x0EFFFFFF, 11, activity)),
                    0, dp(activity, 3), 0, dp(activity, 3)));
            account.setPopupBackgroundDrawable(roundedSolid(t.bgGlow, 12, activity));
        }
        ImageView settings = activity.findViewById(R.id.setting_button);
        if (settings != null) settings.setImageTintList(ColorStateList.valueOf(t.textMuted));
    }

    private static Bitmap customBackground(Context context, String background) {
        return "custom".equals(background) && hasCustomBackground(context)
                ? decodeCustomBackground(getCustomBackgroundFile(context)) : null;
    }

    private static Drawable createRootBackground(Context context, Bitmap bitmap) {
        if (bitmap == null) return rootGradient(context);
        BitmapDrawable image = new BitmapDrawable(context.getResources(), bitmap);
        image.setGravity(Gravity.FILL);
        if (!isDimEnabled(context)) return image;
        return new LayerDrawable(new Drawable[]{image, new ColorDrawable(0x99000000)});
    }

    public static void applyToPreferenceRoot(View root) {
        if (root == null) return;
        Context context = root.getContext();
        root.setBackground(createRootBackground(context, customBackground(context, getSavedBackgroundId(context))));
        remapTextColors(root, getTheme(context));
    }

    private static void remapTextColors(View view, ThemePalette t) {
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            Object tag = tv.getTag(R.id.fxk_theme_color_tag);
            int baseColor;
            if (tag instanceof Integer) {
                baseColor = (Integer) tag;
            } else {
                baseColor = tv.getCurrentTextColor();
                tv.setTag(R.id.fxk_theme_color_tag, baseColor);
            }
            Integer mapped = mapColor(baseColor, t);
            if (mapped != null) tv.setTextColor(mapped);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                remapTextColors(group.getChildAt(i), t);
            }
        }
    }

    private static Integer mapColor(int color, ThemePalette t) {
        if (color == 0xFFF0ABFC || color == 0xFFC9B8E6) return t.accentSoft;
        if (color == 0xFFF472B6) return t.playStart;
        if (color == 0xFFEC4899) return t.accent;
        if (color == 0xFFA855F7 || color == 0xFF8B5CF6) return t.accentAlt;
        if (color == 0xFFA99BC4) return t.textMuted;
        return null;
    }

    public static void toggleSnow(View root) {
        SharedPreferences preferences = prefs(root.getContext());
        boolean enabled = !preferences.getBoolean(PREF_SNOWFALL, true);
        preferences.edit().putBoolean(PREF_SNOWFALL, enabled).apply();
        applySnow(root, getTheme(root.getContext()), enabled);
    }

    private static void applySnow(View root, ThemePalette t, boolean enabled) {
        Context context = root.getContext();
        root.findViewById(R.id.fxk_snowfall).setVisibility(enabled ? View.VISIBLE : View.GONE);
        ImageView toggle = root.findViewById(R.id.fxk_snow_toggle);
        toggle.setSelected(enabled);
        int inset = dp(context, 5);
        toggle.setBackground(new InsetDrawable(ripple(t, roundedSolid(
                enabled ? withAlpha(t.accent, 0x28) : 0x0EFFFFFF, 12, context)), inset));
        toggle.setImageTintList(ColorStateList.valueOf(enabled ? t.accentSoft : t.textMuted));
        toggle.setContentDescription(context.getString(enabled ? R.string.fxk_snow_off : R.string.fxk_snow_on));
        TooltipCompat.setTooltipText(toggle, toggle.getContentDescription());
    }

    private static void applyArtwork(View root, ThemePalette t, String background, Bitmap custom) {
        Context context = root.getContext();
        boolean festive = t == NEW_YEAR;
        ImageView logo = root.findViewById(R.id.fxk_brand_icon);
        logo.setImageResource(festive ? R.drawable.ic_fxk_winter : R.drawable.fxk_logo);
        TextView title = root.findViewById(R.id.fxk_hero_title);
        String first = context.getString(festive ? R.string.fxk_new_year_1 : R.string.fxk_hero_title_1);
        String second = context.getString(festive ? R.string.fxk_new_year_2 : R.string.fxk_hero_title_2);
        SpannableString greeting = new SpannableString(first + "\n" + second);
        greeting.setSpan(new ForegroundColorSpan(festive ? t.accentSoft : t.playStart),
                first.length() + 1, greeting.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(greeting);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, festive ? R.drawable.ic_fxk_sparks : 0, 0);

        // The original "hero" preference follows the theme. Explicit wallpapers always win.
        boolean winter = "winter".equals(background) || ("hero".equals(background) && festive);
        ImageView image = root.findViewById(R.id.fxk_hero_image);
        int[] colors = heroGradientColors(background);
        if (custom != null) image.setImageBitmap(custom);
        else if (colors != null) image.setImageDrawable(gradient(GradientDrawable.Orientation.TL_BR, colors));
        else image.setImageResource(winter ? R.drawable.fxk_winter : R.drawable.fxk_hero);

        View home = root.findViewById(R.id.fxk_section_home);
        home.setBackground(roundedSolid(t.bgDeep, 18, context));
        home.setClipToOutline(true);
        int shade = custom != null && isDimEnabled(context) ? 0x50 : 0;
        int base = winter ? NEW_YEAR.bgDeep : t.bgDeep;
        GradientDrawable overlay = gradient(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{
                withAlpha(base, 0xE8), withAlpha(base, 0xAB), withAlpha(base, shade + 0x0C), withAlpha(base, shade)
        });
        overlay.setCornerRadius(dp(context, 18));
        overlay.setStroke(dp(context, 1), withAlpha(t.accentSoft, 0x30));
        root.findViewById(R.id.fxk_hero_overlay_view).setBackground(overlay);
        View details = root.findViewById(R.id.fxk_version_card);
        details.setBackground(ripple(t, roundedSolid(0x90071429, 12, context)));
        TooltipCompat.setTooltipText(details, context.getString(R.string.fxk_build_info));
    }

    public static void applyToMainMenu(View root) {
        Context context = root.getContext();
        ThemePalette t = getTheme(context);
        String background = getSavedBackgroundId(context);
        Bitmap custom = customBackground(context, background);
        root.setBackground(createRootBackground(context, custom));
        root.findViewById(R.id.fxk_sidebar).setBackground(sidebarBackground(t));
        root.findViewById(R.id.fxk_section_content).setBackground(cardGradient(context, t));
        root.findViewById(R.id.fxk_section_action).setBackground(createRowBackground(context, true, true));
        root.findViewById(R.id.fxk_park_button).setBackground(createRowBackground(context, true, true));
        root.findViewById(R.id.play_button).setBackground(createPlayButtonBackground(context));
        remapTextColors(root, t);
        applyArtwork(root, t, background, custom);
        applySnow(root, t, prefs(context).getBoolean(PREF_SNOWFALL, true));

        SeekBar memory = root.findViewById(R.id.fxk_ram_seekbar);
        memory.setProgressTintList(ColorStateList.valueOf(t.accent));
        memory.setThumbTintList(ColorStateList.valueOf(t.accentSoft));
        TextView play = root.findViewById(R.id.fxk_play_label);
        play.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{t.textPrimary, t.bgDeep}));
        TextViewCompat.setCompoundDrawableTintList(play, play.getTextColors());
    }

    private static Bitmap decodeCustomBackground(File file) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
            int sample = 1;
            while (maxSide / sample > 1920) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static int getThemeTextColor(Context context, boolean muted) {
        ThemePalette t = getTheme(context);
        return muted ? t.textMuted : t.textPrimary;
    }

}
