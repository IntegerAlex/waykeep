package com.waykeep.app.settings;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.waykeep.app.R;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;

public class MainSettingsFragment extends PreferenceFragmentCompat {

    private static final String TAG = MainSettingsFragment.class.getSimpleName();

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.settings);

        findPreference(getString(R.string.settings_defaults_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_defaults_key));
            return true;
        });

        findPreference(getString(R.string.settings_units_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_units_key));
            return true;
        });

        findPreference(getString(R.string.settings_ui_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_ui_key));
            return true;
        });

        findPreference(getString(R.string.settings_weekly_goal_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_weekly_goal_key));
            return true;
        });

        findPreference(getString(R.string.settings_gps_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_gps_key));
            return true;
        });

        findPreference(getString(R.string.settings_sensors_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_sensors_key));
            return true;
        });

        findPreference(getString(R.string.settings_map_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_map_key));
            return true;
        });

        findPreference(getString(R.string.settings_announcements_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_announcements_key));
            return true;
        });

        findPreference(getString(R.string.settings_import_export_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_import_export_key));
            return true;
        });

        findPreference(getString(R.string.settings_api_key)).setOnPreferenceClickListener(preference -> {
            ((SettingsActivity) getActivity()).openScreen(getString(R.string.settings_api_key));
            return true;
        });

        findPreference(getString(R.string.settings_support_key)).setOnPreferenceClickListener(preference -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.support_url))));
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not open the support page.", e);
            }
            return true;
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        ((SettingsActivity) getActivity()).getSupportActionBar().setTitle(R.string.menu_settings);
        updateSummaries();
    }

    /**
     * Puts the current value under each row, so the main screen answers the common questions
     * (units, theme, goal, API) without opening a sub-screen.
     */
    private void updateSummaries() {
        Preference appearance = findPreference(getString(R.string.settings_ui_key));
        if (appearance != null) {
            String[] themes = getResources().getStringArray(R.array.night_mode_options);
            int index = 0;
            try {
                index = Integer.parseInt(PreferencesUtils.getString(R.string.theme_key,
                        getString(R.string.theme_default)));
            } catch (NumberFormatException ignored) {
                // Keep the first entry for an unreadable value.
            }
            appearance.setSummary(themes[Math.max(0, Math.min(themes.length - 1, index))]);
        }

        Preference units = findPreference(getString(R.string.settings_units_key));
        if (units != null) {
            units.setSummary(switch (PreferencesUtils.getUnitSystem()) {
                case METRIC -> R.string.settings_stats_units_metric;
                case IMPERIAL_FEET -> R.string.settings_stats_units_imperial;
                case IMPERIAL_METER -> R.string.settings_stats_units_imperial_meter;
                case NAUTICAL_IMPERIAL -> R.string.settings_stats_units_nautical;
            });
        }

        Preference goal = findPreference(getString(R.string.settings_weekly_goal_key));
        if (goal != null) {
            Distance distance = PreferencesUtils.getWeeklyGoalDistance();
            if (distance.isZero()) {
                goal.setSummary(R.string.settings_goal_row_off);
            } else {
                DistanceFormatter formatter = DistanceFormatter.Builder()
                        .setUnit(PreferencesUtils.getUnitSystem())
                        .setDecimalPlaces(1)
                        .build(requireContext());
                goal.setSummary(getString(R.string.settings_goal_row_summary,
                        formatter.formatDistance(distance)));
            }
        }

        Preference api = findPreference(getString(R.string.settings_api_key));
        if (api != null) {
            api.setSummary(PreferencesUtils.isPublicAPIenabled()
                    ? R.string.settings_summary_on
                    : R.string.settings_summary_off);
        }
    }

    @Override
    public void onDisplayPreferenceDialog(@NonNull Preference preference) {
        DialogFragment dialogFragment = null;

        if (preference instanceof ResetDialogPreference) {
            dialogFragment = ResetDialogPreference.ResetPreferenceDialog.newInstance(preference.getKey());
        }

        if (dialogFragment != null) {
            dialogFragment.setTargetFragment(this, 0);
            dialogFragment.show(getParentFragmentManager(), getClass().getSimpleName());
            return;
        }

        super.onDisplayPreferenceDialog(preference);
    }
}
