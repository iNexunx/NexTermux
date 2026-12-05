package com.termux.app.theme;

import android.app.Activity;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.TypedValue;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.termux.R;

/** Applies the Material 3 theme, accent palette and night mode chosen by the user. */
public final class M3ThemeHelper {

    public static final String PREF_ACCENT = "m3_accent";
    public static final String PREF_MODE = "m3_theme_mode";
    public static final String PREF_LAST_SYSTEM_NIGHT = "m3_last_system_night";
    public static final String PREF_SEED_COLOR = "m3_seed_color";
    public static final String PREF_LANGUAGE = "m3_language";

    private static final String[] ACCENTS = {"default","blue","light_blue","cyan","teal","green","yellow","amber","orange","red","pink","purple","lavender","indigo","brown","gray"};
    private static final int[] SEEDS = {0xFF0B57D0,0xFF0B57D0,0xFF00639B,0xFF006874,0xFF006A6A,0xFF1B6C33,0xFF6D5E00,0xFF815600,0xFFA14000,0xFFB3261E,0xFFBC004B,0xFF6750A4,0xFF7D4EAC,0xFF4E5FC1,0xFF8D4E2C,0xFF5D5E62};

    private M3ThemeHelper() {}

    private static final java.util.Set<Activity> sRecreatePending =
        java.util.Collections.newSetFromMap(new java.util.WeakHashMap<Activity, Boolean>());

    public static boolean applyMode(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String mode = prefs.getString(PREF_MODE, "system");
        int desired = "yes".equals(getSystemNightName(context))
            ? AppCompatDelegate.MODE_NIGHT_YES
            : AppCompatDelegate.MODE_NIGHT_NO;
        String nightName = "system";
        if ("light".equals(mode)) { desired = AppCompatDelegate.MODE_NIGHT_NO; nightName = "false"; }
        else if ("dark".equals(mode)) { desired = AppCompatDelegate.MODE_NIGHT_YES; nightName = "true"; }
        else if ("amoled".equals(mode)) { desired = AppCompatDelegate.MODE_NIGHT_YES; nightName = "true"; }
        boolean changed = false;
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired);
            changed = true;
        }
        if (context instanceof androidx.appcompat.app.AppCompatActivity) {
            try {
                androidx.appcompat.app.AppCompatDelegate delegate = ((androidx.appcompat.app.AppCompatActivity) context).getDelegate();
                if (delegate.getLocalNightMode() != desired) {
                    delegate.setLocalNightMode(desired);
                    changed = true;
                }
            } catch (Throwable ignored) {}
        }
        try {
            Class<?> nm = Class.forName("com.termux.shared.theme.NightMode");
            nm.getMethod("setAppNightMode", String.class).invoke(null, nightName);
        } catch (Throwable ignored) {}
        return changed;
    }

    public static void recreateInstantly(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (!sRecreatePending.add(activity)) return;
        try {
            android.view.Window w = activity.getWindow();
            if (w != null) {
                w.setWindowAnimations(0);
                android.graphics.drawable.Drawable bg = w.getDecorView().getBackground();
                if (bg != null) w.setBackgroundDrawable(bg);
            }
            activity.overridePendingTransition(0, 0);
        } catch (Throwable ignored) {}
        activity.recreate();
    }

    public static void recreateForHomeReturn(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (!sRecreatePending.add(activity)) return;
        try {
            android.view.Window w = activity.getWindow();
            if (w != null) {
                w.setWindowAnimations(0);
                w.setBackgroundDrawable(new ColorDrawable(resolveWindowBackgroundColor(activity)));
            }
            activity.overridePendingTransition(0, 0);
        } catch (Throwable ignored) {}
        activity.recreate();
    }

    private static int resolveWindowBackgroundColor(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String accent = prefs.getString(PREF_ACCENT, "default");
        String mode = prefs.getString(PREF_MODE, "system");
        android.view.ContextThemeWrapper themed = new android.view.ContextThemeWrapper(context, R.style.Theme_TermuxApp_M3_Default);
        if (accent != null && !accent.isEmpty() && !"default".equals(accent) && !"material_you".equals(accent))
            themed.setTheme(getThemeResId(accent));
        if ("amoled".equals(mode)) {
            try { themed.getTheme().applyStyle(R.style.ThemeOverlay_Termux_M3_Amoled, true); } catch (Throwable ignored) {}
        }
        TypedValue value = new TypedValue();
        if (themed.getTheme().resolveAttribute(android.R.attr.windowBackground, value, true)) {
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT)
                return value.data;
            if (value.resourceId != 0) {
                Drawable drawable = ContextCompat.getDrawable(themed, value.resourceId);
                if (drawable instanceof ColorDrawable) return ((ColorDrawable) drawable).getColor();
            }
        }
        return 0xFF000000;
    }

    public static boolean isSystemMode(Context context) {
        String mode = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_MODE, "system");
        return "system".equals(mode) || "material_you".equals(mode);
    }

    public static boolean isNightMatchingSystem(Context context) {
        int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean appNight = night == Configuration.UI_MODE_NIGHT_YES;
        return appNight == "yes".equals(getSystemNightName(context));
    }

    private static String getSystemNightName(Context context) {
        int night = Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean systemNight = night == Configuration.UI_MODE_NIGHT_YES;
        boolean systemDay = night == Configuration.UI_MODE_NIGHT_NO;
        try {
            android.app.UiModeManager manager = (android.app.UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
            if (manager != null) {
                int mode = manager.getNightMode();
                if (systemNight || mode == android.app.UiModeManager.MODE_NIGHT_YES) return "yes";
                if (systemDay || mode == android.app.UiModeManager.MODE_NIGHT_NO) return "no";
            }
        } catch (Throwable ignored) {}
        return systemNight ? "yes" : "no";
    }

    /** Clear a manual light/dark override when the Android system theme changes. */
    public static boolean syncSystemNightMode(Context context) {
        String current = getSystemNightName(context);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String previous = prefs.getString(PREF_LAST_SYSTEM_NIGHT, null);
        if (previous != null && previous.equals(current)) return false;
        prefs.edit().putString(PREF_LAST_SYSTEM_NIGHT, current).apply();
        if (previous == null) return false;
        String mode = prefs.getString(PREF_MODE, "system");
        if ("light".equals(mode) || "dark".equals(mode) || "amoled".equals(mode))
            prefs.edit().putString(PREF_MODE, "system").apply();
        return true;
    }

    private static boolean isSystemLanguage(Context context) {
        String lang = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_LANGUAGE, "system");
        return lang == null || lang.isEmpty() || "system".equals(lang);
    }

    private static android.os.LocaleList getSystemLocaleList() {
        Configuration system = Resources.getSystem().getConfiguration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            android.os.LocaleList locales = system.getLocales();
            if (locales != null && !locales.isEmpty()) return locales;
            java.util.Locale locale = system.locale != null ? system.locale : java.util.Locale.getDefault();
            return new android.os.LocaleList(locale);
        }
        return null;
    }

    private static java.util.Locale getSystemPrimaryLocale() {
        Configuration system = Resources.getSystem().getConfiguration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            android.os.LocaleList locales = system.getLocales();
            if (locales != null && !locales.isEmpty()) return locales.get(0);
        }
        if (system.locale != null) return system.locale;
        return java.util.Locale.getDefault();
    }

    private static java.util.Locale getPrimaryLocale(android.os.LocaleList localeList) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && localeList != null && !localeList.isEmpty()) {
            return localeList.get(0);
        }
        return getSystemPrimaryLocale();
    }

    private static java.util.Locale resolveLocale(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String lang = prefs.getString(PREF_LANGUAGE, "system");
        if (lang != null && !lang.isEmpty() && !"system".equals(lang)) {
            try { return java.util.Locale.forLanguageTag(lang); } catch (Throwable ignored) {}
        }
        return getPrimaryLocale(getSystemLocaleList());
    }

    public static void applyLanguage(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String lang = prefs.getString(PREF_LANGUAGE, "system");
        boolean system = lang == null || lang.isEmpty() || "system".equals(lang);

        if (system) {
            // "system" = no manual override. Always follow the real system locale (never the
            // process Locale default, which may have been contaminated by a previous manual choice).
            android.os.LocaleList systemLocales = getSystemLocaleList();
            java.util.Locale primary = getSystemPrimaryLocale();
            java.util.Locale.setDefault(primary);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && systemLocales != null) {
                android.os.LocaleList.setDefault(systemLocales);
            }
            updateResourcesLocale(context, primary, systemLocales);
            Context app = context == null ? null : context.getApplicationContext();
            if (app != null && app != context) updateResourcesLocale(app, primary, systemLocales);
            return;
        }

        // Manual language: apply exactly the selected locale (no system fallback).
        java.util.Locale locale = java.util.Locale.forLanguageTag(lang);
        java.util.Locale.setDefault(locale);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            android.os.LocaleList localeList = new android.os.LocaleList(locale);
            android.os.LocaleList.setDefault(localeList);
            updateResourcesLocale(context, locale, localeList);
            Context app = context == null ? null : context.getApplicationContext();
            if (app != null && app != context) updateResourcesLocale(app, locale, localeList);
        } else {
            updateResourcesLocale(context, locale, null);
            Context app = context == null ? null : context.getApplicationContext();
            if (app != null && app != context) updateResourcesLocale(app, locale, null);
        }
    }

    private static void updateResourcesLocale(Context context, java.util.Locale locale, android.os.LocaleList localeList) {
        if (context == null || locale == null) return;
        try {
            android.content.res.Resources res = context.getResources();
            android.content.res.Configuration base = res.getConfiguration();
            android.content.res.Configuration config = new android.content.res.Configuration(base);
            config.setLocale(locale);
            config.setLayoutDirection(locale);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                android.os.LocaleList list = localeList != null ? localeList : new android.os.LocaleList(locale);
                android.os.LocaleList.setDefault(list);
                config.setLocales(list);
            }
            // updateConfiguration keeps existing Resources instances in sync (activities/services
            // that already hold a Resources reference), while createConfigurationContext is used
            // in attachBaseContext() for new contexts.
            res.updateConfiguration(config, res.getDisplayMetrics());
        } catch (Throwable ignored) {}
    }

    public static Context wrapContext(Context context) {
        if (isSystemLanguage(context)) {
            // "system" means no manual override: clear manual override and follow system locale.
            android.os.LocaleList systemLocales = getSystemLocaleList();
            java.util.Locale primary = getPrimaryLocale(systemLocales);
            java.util.Locale.setDefault(primary);
            Configuration config = new Configuration(context.getResources().getConfiguration());
            config.setLocale(primary);
            config.setLayoutDirection(primary);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && systemLocales != null) {
                config.setLocales(systemLocales);
                android.os.LocaleList.setDefault(systemLocales);
            }
            return context.createConfigurationContext(config);
        }

        java.util.Locale locale = resolveLocale(context);
        java.util.Locale.setDefault(locale);
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            android.os.LocaleList localeList = new android.os.LocaleList(locale);
            android.os.LocaleList.setDefault(localeList);
            config.setLocales(localeList);
        }
        return context.createConfigurationContext(config);
    }

    public static String getLanguage(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_LANGUAGE, "system");
    }

    /** Must be called before {@code super.onCreate()} of the activity. */
    public static void apply(Activity activity) {
        applyMode(activity);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        String accent = prefs.getString(PREF_ACCENT, "default");
        String mode = prefs.getString(PREF_MODE, "system");
        boolean dynamicMode = "material_you".equals(mode);
        boolean defaultAccent = accent == null || accent.isEmpty() || "default".equals(accent);
        if (dynamicMode) {
            activity.setTheme(R.style.Theme_TermuxApp_M3_Default);
            if (!applyDynamicColorsIfAvailable(activity)) {
                Integer argb = getWallpaperPrimaryColor(activity);
                if (argb != null) activity.setTheme(getThemeResId(ACCENTS[nearestAccentIndex(argb)]));
            }
        } else if (defaultAccent) {
            activity.setTheme(R.style.Theme_TermuxApp_M3_Default);
            if (!applyDynamicColorsIfAvailable(activity)) {
                Integer argb = getWallpaperPrimaryColor(activity);
                if (argb != null) activity.setTheme(getThemeResId(ACCENTS[nearestAccentIndex(argb)]));
            }
        } else {
            activity.setTheme(getThemeResId(accent));
        }
        if ("amoled".equals(mode)) {
            try { activity.getTheme().applyStyle(R.style.ThemeOverlay_Termux_M3_Amoled, true); } catch (Throwable ignored) {}
        }
    }

    private static boolean applyDynamicColorsIfAvailable(Activity activity) {
        if (Build.VERSION.SDK_INT < 31) return false;
        try {
            Class<?> dc = Class.forName("com.google.android.material.color.DynamicColors");
            java.lang.reflect.Method m = dc.getMethod("applyToActivityIfAvailable", Activity.class);
            m.invoke(null, activity);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public interface M3ThemeAware { void onM3ThemeChanged(); }

    public static int getThemeResId(String accent) {
        if ("blue".equals(accent)) return R.style.Theme_TermuxApp_M3_Blue;
        if ("light_blue".equals(accent)) return R.style.Theme_TermuxApp_M3_LightBlue;
        if ("cyan".equals(accent)) return R.style.Theme_TermuxApp_M3_Cyan;
        if ("teal".equals(accent)) return R.style.Theme_TermuxApp_M3_Teal;
        if ("green".equals(accent)) return R.style.Theme_TermuxApp_M3_Green;
        if ("yellow".equals(accent)) return R.style.Theme_TermuxApp_M3_Yellow;
        if ("amber".equals(accent)) return R.style.Theme_TermuxApp_M3_Amber;
        if ("orange".equals(accent)) return R.style.Theme_TermuxApp_M3_Orange;
        if ("red".equals(accent)) return R.style.Theme_TermuxApp_M3_Red;
        if ("pink".equals(accent) || "rose".equals(accent)) return R.style.Theme_TermuxApp_M3_Pink;
        if ("purple".equals(accent)) return R.style.Theme_TermuxApp_M3_Purple;
        if ("lavender".equals(accent)) return R.style.Theme_TermuxApp_M3_Lavender;
        if ("indigo".equals(accent)) return R.style.Theme_TermuxApp_M3_Indigo;
        if ("brown".equals(accent)) return R.style.Theme_TermuxApp_M3_Brown;
        if ("gray".equals(accent) || "grey".equals(accent)) return R.style.Theme_TermuxApp_M3_Gray;
        return R.style.Theme_TermuxApp_M3_Default;
    }

    public static String getSeedColor(String accent) {
        int index = 0;
        for (int i = 0; i < ACCENTS.length; i++) {
            if (ACCENTS[i].equals(accent)) {
                index = i;
                break;
            }
        }
        return String.format("%06X", SEEDS[index]);
    }

    private static Integer getWallpaperPrimaryColor(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            WallpaperColors colors = WallpaperManager.getInstance(context)
                .getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            if (colors != null && colors.getPrimaryColor() != null)
                return colors.getPrimaryColor().toArgb();
        }
        return null;
    }

    private static int nearestAccentIndex(int argb) {
        int targetR = (argb >> 16) & 0xFF;
        int targetG = (argb >> 8) & 0xFF;
        int targetB = argb & 0xFF;
        int bestIndex = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < SEEDS.length; i++) {
            long dr = targetR - ((SEEDS[i] >> 16) & 0xFF);
            long dg = targetG - ((SEEDS[i] >> 8) & 0xFF);
            long db = targetB - (SEEDS[i] & 0xFF);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                bestIndex = i;
            }
        }
        return bestIndex;
    }
}
