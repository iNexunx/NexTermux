package com.termux.app.fragments.settings;

import android.os.Bundle;

import androidx.annotation.Keep;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import com.termux.app.fragments.settings.M3PreferenceFragment;
import androidx.preference.PreferenceManager;

import com.termux.R;
import com.termux.app.theme.M3ColorUtils;
import com.termux.app.theme.M3ThemeHelper;

@Keep
public class M3AppearancePreferencesFragment extends M3PreferenceFragment {

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.m3_appearance_preferences, rootKey);

        bindSummary("m3_accent");
        bindSummary("m3_theme_mode");
        bindSummary("m3_language");
        bindSummary("terminal_font");
        bindSummary("terminal_color_scheme");
        bindTerminalViewSwitch("terminal_margin_adjustment");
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
                    .apply();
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
                    .apply();
                setValueSilently(preference, val);
                M3ThemeHelper.applyMode(requireContext());
                M3ThemeHelper.recreateInstantly(getActivity());
                com.termux.app.TermuxActivity.updateTermuxActivityStyling(requireContext(), true);
                return false;
            }
            if ("m3_language".equals(key)) {
                String current = PreferenceManager.getDefaultSharedPreferences(requireContext()).getString(M3ThemeHelper.PREF_LANGUAGE, "system");
                if (val.equals(current)) return false;
                PreferenceManager.getDefaultSharedPreferences(requireContext()).edit().putString(M3ThemeHelper.PREF_LANGUAGE, val).apply();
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
