package com.waykeep.app.settings;

import android.os.Bundle;

import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.waykeep.app.R;

/**
 * Distance units, the imperial altitude variant, and how rate is shown (pace or speed).
 */
public class UnitsFormatSettingsFragment extends PreferenceFragmentCompat {

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.settings_units_format);

        SegmentedPreference units = findPreference(getString(R.string.stats_units_key));
        units.setEntries(
                new CharSequence[]{
                        getString(R.string.settings_units_segment_metric),
                        getString(R.string.settings_units_segment_imperial),
                        getString(R.string.settings_units_segment_nautical)},
                new String[]{
                        getString(R.string.stats_units_metric),
                        getString(R.string.stats_units_imperial_feet),
                        getString(R.string.stats_units_nautical)});
        units.setOnValueChangedListener(value -> {
            PreferencesUtils.setString(R.string.stats_units_key, value);
            syncUnits();
        });

        SwitchPreferenceCompat meters = findPreference(getString(R.string.stats_units_meter_key));
        meters.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean useMeters = newValue instanceof Boolean value && value;
            PreferencesUtils.setString(R.string.stats_units_key,
                    useMeters ? R.string.stats_units_imperial_meter : R.string.stats_units_imperial_feet);
            syncUnits();
            return true;
        });

        SegmentedPreference rate = findPreference(getString(R.string.stats_rate_key));
        rate.setEntries(
                new CharSequence[]{
                        getString(R.string.settings_rate_segment_auto),
                        getString(R.string.settings_rate_segment_speed),
                        getString(R.string.settings_rate_segment_pace)},
                getResources().getStringArray(R.array.stats_rate_values));
        rate.setOnValueChangedListener(value ->
                PreferencesUtils.setString(R.string.stats_rate_key, value));
    }

    @Override
    public void onStart() {
        super.onStart();
        ((SettingsActivity) getActivity()).getSupportActionBar()
                .setTitle(R.string.settings_units_format_title);
    }

    @Override
    public void onResume() {
        super.onResume();
        syncUnits();
        syncRate();
    }

    /**
     * Reflects the stored unit system: one segment for metric/imperial/nautical (both imperial
     * variants share the Imperial segment) and the altitude switch only for imperial.
     */
    private void syncUnits() {
        String raw = PreferencesUtils.getString(R.string.stats_units_key,
                getString(R.string.stats_units_default));
        boolean imperialFeet = raw.equals(getString(R.string.stats_units_imperial_feet));
        boolean imperialMeters = raw.equals(getString(R.string.stats_units_imperial_meter));

        SegmentedPreference units = findPreference(getString(R.string.stats_units_key));
        units.setValue(imperialMeters ? getString(R.string.stats_units_imperial_feet) : raw);

        SwitchPreferenceCompat meters = findPreference(getString(R.string.stats_units_meter_key));
        meters.setVisible(imperialFeet || imperialMeters);
        meters.setChecked(imperialMeters);
    }

    private void syncRate() {
        SegmentedPreference rate = findPreference(getString(R.string.stats_rate_key));
        rate.setValue(PreferencesUtils.getString(R.string.stats_rate_key,
                getString(R.string.stats_rate_default)));
    }
}
