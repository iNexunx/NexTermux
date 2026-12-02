package com.termux.app.theme;

import android.content.Context;
import android.graphics.Color;
import android.view.ContextThemeWrapper;
import androidx.preference.PreferenceManager;
import com.termux.R;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants;
import com.termux.shared.theme.ThemeUtils;
import com.termux.terminal.TerminalColors;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

public final class M3ColorUtils {

    private static final String[][] TERMINAL_COLORS = {
        {"termux", "#000000", "#FFFFFF", "#FFFFFF"},
        {"black", "#000000", "#FFFFFF", "#FFFFFF"},
        {"solarized_dark", "#002B36", "#839496", "#93A1A1"},
        {"solarized_light", "#FDF6E3", "#657B83", "#586E75"},
        {"dracula", "#282A36", "#F8F8F2", "#F8F8F2"},
        {"nord", "#2E3440", "#D8DEE9", "#D8DEE9"},
        {"gruvbox_dark", "#282828", "#EBDBB2", "#EBDBB2"},
        {"gruvbox", "#282828", "#EBDBB2", "#EBDBB2"},
        {"gruvbox_light", "#FBF1C7", "#3C3836", "#3C3836"},
        {"monokai", "#272822", "#F8F8F2", "#F8F8F0"},
        {"one_dark", "#282C34", "#ABB2BF", "#528BFF"},
        {"tokyo_night", "#1A1B26", "#C0CAF5", "#C0CAF5"},
        {"catppuccin", "#1E1E2E", "#CDD6F4", "#F5E0DC"}
    };

    private static final String LOG_TAG = "M3ColorUtils";

    private M3ColorUtils() {}

    public static synchronized void refreshTerminalColorScheme(Context context) {
        try {
            Properties props = new Properties();
            File colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE;
            if (colorsFile.isFile()) {
                try (InputStream in = new FileInputStream(colorsFile)) {
                    props.load(in);
                }
            }
            String scheme = PreferenceManager.getDefaultSharedPreferences(context).getString(
                TermuxPreferenceConstants.TERMUX_APP.KEY_TERMINAL_COLOR_SCHEME,
                TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_TERMINAL_COLOR_SCHEME);
            applyTerminalColorScheme(props, scheme);
            TerminalColors.COLOR_SCHEME.updateWith(props);
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to refresh terminal color scheme", e);
        }
    }

    public static void applyTerminalColorScheme(Properties props, String scheme) {
        String[] colors = terminalHex(scheme);
        if (colors == null || props.containsKey("foreground") || props.containsKey("background")) return;
        props.put("background", colors[0]);
        props.put("foreground", colors[1]);
        props.put("cursor", colors[2]);
    }

    public static int[] terminalPreview(String scheme) {
        String[] colors = terminalHex(scheme);
        if (colors == null) colors = terminalHex("termux");
        return new int[] {Color.parseColor(colors[0]), Color.parseColor(colors[1]), Color.parseColor(colors[2])};
    }

    public static int[] accentPreview(Context context, String accent) {
        Context themed = accent == null || accent.isEmpty() || "default".equals(accent)
            ? context
            : new ContextThemeWrapper(context, M3ThemeHelper.getThemeResId(accent));
        int primary = ThemeUtils.getSystemAttrColor(themed, com.google.android.material.R.attr.colorPrimary, 0xFF6750A4);
        int onPrimary = ThemeUtils.getSystemAttrColor(themed, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF);
        int container = ThemeUtils.getSystemAttrColor(themed, R.attr.m3PrimaryContainer, 0xFFEADDFF);
        return new int[] {primary, onPrimary, container};
    }

    private static String[] terminalHex(String scheme) {
        if (scheme == null) return null;
        for (String[] colors : TERMINAL_COLORS) {
            if (colors[0].equals(scheme)) return new String[] {colors[1], colors[2], colors[3]};
        }
        return null;
    }
}
