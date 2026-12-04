package com.termux.app.fragments.settings;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Keep;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceManager;

import com.termux.R;
import com.termux.app.theme.M3ColorUtils;
import com.termux.app.theme.M3ThemeHelper;
import com.termux.app.theme.TerminalWallpaperHelper;

@Keep
public class M3AppearancePreferencesFragment extends M3PreferenceFragment {

    private ActivityResultLauncher<String[]> mWallpaperPicker;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mWallpaperPicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onWallpaperPicked);
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.m3_appearance_preferences, rootKey);

        bindSummary("m3_accent");
        bindSummary("m3_theme_mode");
        bindSummary("m3_language");
        bindSummary("terminal_font");
        bindSummary("terminal_color_scheme");
        bindWallpaperPreference();
        bindTerminalViewSwitch("terminal_margin_adjustment");
    }

    private void bindWallpaperPreference() {
        Preference p = findPreference("m3_terminal_wallpaper");
        if (p == null) return;
        updateWallpaperSummary(p);
        p.setOnPreferenceClickListener(pref -> {
            showWallpaperDialog();
            return true;
        });
    }

    private void updateWallpaperSummary(Preference p) {
        boolean has = TerminalWallpaperHelper.hasWallpaper(requireContext());
        p.setSummary(has ? R.string.m3_terminal_wallpaper_summary_set : R.string.m3_terminal_wallpaper_summary_default);
    }

    private void showWallpaperDialog() {
        android.content.Context ctx = requireContext();
        View content = LayoutInflater.from(ctx).inflate(R.layout.m3_context_menu, null, false);
        android.widget.LinearLayout items = content.findViewById(R.id.m3_context_menu_items);
        com.google.android.material.textview.MaterialTextView header = new com.google.android.material.textview.MaterialTextView(ctx);
        header.setText(R.string.m3_terminal_wallpaper_dialog);
        header.setTextAppearance(ctx, com.google.android.material.R.style.TextAppearance_MaterialComponents_Headline6);
        header.setTextColor(com.termux.shared.theme.ThemeUtils.getSystemAttrColor(ctx, R.attr.colorOnSurface, 0xFF222222));
        int hp = dp(4), hb = dp(12);
        header.setPadding(hp, hp, hp, hb);
        items.addView(header);

        final androidx.appcompat.app.AlertDialog[] dlg = new androidx.appcompat.app.AlertDialog[1];
        boolean has = TerminalWallpaperHelper.hasWallpaper(ctx);

        if (has) {
            addWallpaperAction(items, R.drawable.ic_m3_wallpaper, getString(R.string.m3_terminal_wallpaper_change), () -> {
                if (dlg[0] != null) dlg[0].dismiss();
                try { mWallpaperPicker.launch(new String[]{"image/*"}); }
                catch (Throwable t) { Toast.makeText(ctx, R.string.m3_terminal_wallpaper_failed, Toast.LENGTH_SHORT).show(); }
            });
            addWallpaperAction(items, R.drawable.ic_m3_restart, getString(R.string.m3_terminal_wallpaper_remove), () -> {
                TerminalWallpaperHelper.clearWallpaper(ctx);
                Preference p = findPreference("m3_terminal_wallpaper");
                if (p != null) updateWallpaperSummary(p);
                com.termux.app.TermuxActivity.updateTermuxActivityStyling(ctx, true);
                Toast.makeText(ctx, R.string.m3_terminal_wallpaper_cleared, Toast.LENGTH_SHORT).show();
                if (dlg[0] != null) dlg[0].dismiss();
            });
        } else {
            addWallpaperAction(items, R.drawable.ic_m3_wallpaper, getString(R.string.m3_terminal_wallpaper_pick), () -> {
                if (dlg[0] != null) dlg[0].dismiss();
                try { mWallpaperPicker.launch(new String[]{"image/*"}); }
                catch (Throwable t) { Toast.makeText(ctx, R.string.m3_terminal_wallpaper_failed, Toast.LENGTH_SHORT).show(); }
            });
        }

        dlg[0] = new com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx).setView(content).create();
        try { com.termux.shared.view.M3DialogUtils.applyM3Window(dlg[0], true); } catch (Throwable ignored) {}
        dlg[0].show();
    }

    private void addWallpaperAction(android.widget.LinearLayout items, int iconRes, String text, Runnable action) {
        android.content.Context ctx = requireContext();
        View item = LayoutInflater.from(ctx).inflate(R.layout.m3_context_menu_item, items, false);
        android.widget.ImageView icon = item.findViewById(R.id.menu_item_icon);
        icon.setImageResource(iconRes);
        icon.setVisibility(View.VISIBLE);
        ((android.widget.TextView) item.findViewById(R.id.menu_item_text)).setText(text);
        item.findViewById(R.id.menu_item_switch).setVisibility(View.GONE);
        item.setOnClickListener(v -> action.run());
        items.addView(item);
    }

    private void onWallpaperPicked(Uri uri) {
        if (uri == null || !isAdded()) return;
        android.content.Context ctx = requireContext();
        try {
            try { ctx.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Throwable ignored) {}
            boolean ok = TerminalWallpaperHelper.importWallpaper(ctx, uri);
            if (!ok) {
                Toast.makeText(ctx, R.string.m3_terminal_wallpaper_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            Preference p = findPreference("m3_terminal_wallpaper");
            if (p != null) updateWallpaperSummary(p);
            com.termux.app.TermuxActivity.updateTermuxActivityStyling(ctx, true);
        } catch (Throwable t) {
            Toast.makeText(ctx, R.string.m3_terminal_wallpaper_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void bindTerminalViewSwitch(String key) {
        androidx.preference.SwitchPreferenceCompat p = findPreference(key);
        if (p == null) return;
        com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences prefs = com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences.build(requireContext(), true);
        if (prefs == null) return;
        p.setChecked(prefs.isTerminalMarginAdjustmentEnabled());
        p.setOnPreferenceChangeListener((pref, newValue) -> {
            boolean v = Boolean.TRUE.equals(newValue);
            com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences pr = com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences.build(requireContext(), true);
            if (pr == null) return false;
            pr.setTerminalMarginAdjustment(v);
            if (getActivity() instanceof com.termux.app.TermuxActivity) ((com.termux.app.TermuxActivity) getActivity()).reloadTerminalStyling();
            return true;
        });
    }

    private void bindSummary(String key) {
        ListPreference preference = findPreference(key);
        if (preference == null) return;

        preference.setSummaryProvider(new Preference.SummaryProvider<ListPreference>() {
            @Override
            public CharSequence provideSummary(ListPreference p) {
                return p.getEntry() != null ? p.getEntry() : "";
            }
        });

        preference.setOnPreferenceChangeListener((p, newValue) -> {
            if (!isAdded()) return true;
            String val = String.valueOf(newValue);
            if ("m3_accent".equals(key)) {
                String current = PreferenceManager.getDefaultSharedPreferences(requireContext()).getString(M3ThemeHelper.PREF_ACCENT, "default");
                if (val.equals(current)) return false;
                PreferenceManager.getDefaultSharedPreferences(requireContext())
                    .edit()
                    .putString(M3ThemeHelper.PREF_ACCENT, val)
                    .putString(M3ThemeHelper.PREF_SEED_COLOR, M3ThemeHelper.getSeedColor(val))
                    .commit();
                setValueSilently(preference, val);
                M3ThemeHelper.recreateInstantly(getActivity());
                com.termux.app.TermuxActivity.updateTermuxActivityStyling(requireContext(), true);
                return false;
            }
            if ("m3_theme_mode".equals(key)) {
                String current = PreferenceManager.getDefaultSharedPreferences(requireContext()).getString(M3ThemeHelper.PREF_MODE, "system");
                if (val.equals(current)) return false;
                PreferenceManager.getDefaultSharedPreferences(requireContext())
                    .edit()
                    .putString(M3ThemeHelper.PREF_MODE, val)
                    .commit();
                setValueSilently(preference, val);
                M3ThemeHelper.applyMode(requireContext());
                M3ThemeHelper.recreateInstantly(getActivity());
                com.termux.app.TermuxActivity.updateTermuxActivityStyling(requireContext(), true);
                return false;
            }
            if ("m3_language".equals(key)) {
                String current = PreferenceManager.getDefaultSharedPreferences(requireContext()).getString(M3ThemeHelper.PREF_LANGUAGE, "system");
                if (val.equals(current)) return false;
                android.content.SharedPreferences.Editor e = PreferenceManager.getDefaultSharedPreferences(requireContext()).edit();
                if ("system".equals(val) || val.isEmpty()) e.remove(M3ThemeHelper.PREF_LANGUAGE);
                else e.putString(M3ThemeHelper.PREF_LANGUAGE, val);
                e.commit();
                setValueSilently(preference, val);
                M3ThemeHelper.applyLanguage(requireContext());
                M3ThemeHelper.recreateInstantly(getActivity());
                com.termux.app.TermuxActivity.updateTermuxActivityStyling(requireContext(), true);
                return false;
            }
            if ("terminal_font".equals(key) || "terminal_color_scheme".equals(key)) {
                String prefKey = "terminal_font".equals(key) ? com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP.KEY_TERMINAL_FONT : com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP.KEY_TERMINAL_COLOR_SCHEME;
                String current = PreferenceManager.getDefaultSharedPreferences(requireContext()).getString(prefKey, "terminal_font".equals(key) ? "monospace" : "termux");
                if (val.equals(current)) return false;
                PreferenceManager.getDefaultSharedPreferences(requireContext()).edit().putString(prefKey, val).apply();
                M3ColorUtils.refreshTerminalColorScheme(requireContext());
                com.termux.app.TermuxActivity.updateTermuxActivityStyling(requireContext(), true);
                return true;
            }
            return true;
        });
    }

    private static void setValueSilently(ListPreference preference, String value) {
        Preference.OnPreferenceChangeListener listener = preference.getOnPreferenceChangeListener();
        preference.setOnPreferenceChangeListener(null);
        preference.setValue(value);
        preference.setOnPreferenceChangeListener(listener);
    }
}
