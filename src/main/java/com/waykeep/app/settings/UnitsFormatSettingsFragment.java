package com.waykeep.app.settings;

import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.preference.ListPreference;
import androidx.preference.PreferenceFragmentCompat;

import com.waykeep.app.R;

/**
 * Distance units and how rate is shown (pace or speed). The rate entries follow the unit system.
 */
public class UnitsFormatSettingsFragment extends PreferenceFragmentCompat {

    private final SharedPreferences.OnSharedPreferenceChangeListener sharedPreferenceChangeListener = (sharedPreferences, key) -> {
        if (PreferencesUtils.isKey(R.string.stats_units_key, key)) {
            getActivity().runOnUiThread(this::updateRateEntries);
        }
    };

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.settings_units_format);
    }

    @Override
    public void onStart() {
        super.onStart();
        ((SettingsActivity) getActivity()).getSupportActionBar().setTitle(R.string.settings_units_format_title);
    }

    @Override
    public void onResume() {
        super.onResume();
        PreferencesUtils.registerOnSharedPreferenceChangeListener(sharedPreferenceChangeListener);
        updateRateEntries();
    }

    @Override
    public void onPause() {
        super.onPause();
        PreferencesUtils.unregisterOnSharedPreferenceChangeListener(sharedPreferenceChangeListener);
    }

    private void updateRateEntries() {
        ListPreference statsRatePreferences = findPreference(getString(R.string.stats_rate_key));
        if (statsRatePreferences == null) {
            return;
        }

        int entriesId = switch (PreferencesUtils.getUnitSystem()) {
            case METRIC -> R.array.stats_rate_metric_options;
            case IMPERIAL_FEET, IMPERIAL_METER -> R.array.stats_rate_imperial_options;
            case NAUTICAL_IMPERIAL -> R.array.stats_rate_nautical_options;
        };

        statsRatePreferences.setEntries(getResources().getStringArray(entriesId));
        HackUtils.invalidatePreference(statsRatePreferences);
    }
}
