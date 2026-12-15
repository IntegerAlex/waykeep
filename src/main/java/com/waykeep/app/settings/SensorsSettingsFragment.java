package com.waykeep.app.settings;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import com.google.android.material.snackbar.Snackbar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import java.time.Duration;

import com.waykeep.app.R;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.sensors.driver.SensorType;
import com.waykeep.app.settings.bluetooth.BluetoothLeSensorPreference;
import com.waykeep.app.util.PermissionRequester;

public class SensorsSettingsFragment extends PreferenceFragmentCompat {

    private final static String TAG = SensorsSettingsFragment.class.getSimpleName();

    /** Roster order before pairing state is applied; paired sensors are listed first. */
    private static final int[] SENSOR_KEYS = {
            R.string.settings_sensor_bluetooth_heart_rate_key,
            R.string.settings_sensor_bluetooth_running_speed_and_cadence_key,
            R.string.settings_sensor_bluetooth_cycling_cadence_key,
            R.string.settings_sensor_bluetooth_cycling_power_key,
            R.string.settings_sensor_bluetooth_cycling_speed_key,
            R.string.settings_sensor_bluetooth_temperature_key,
            R.string.settings_sensor_bluetooth_pressure_key,
    };

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.settings_sensors);
        setWheelCircumferenceInputFilter();
        setHeartRateAlertThresholdInputFilter();

        UnitSystem unitSystem = PreferencesUtils.getUnitSystem();

        final DistanceFormatter formatter = DistanceFormatter.Builder()
                .setDecimalPlaces(0)
                .setUnit(unitSystem)
                .build(getContext());

        findPreference(getString(R.string.recording_gps_accuracy_key))
                .setSummaryProvider(
                        preference -> {
                            Distance distance = PreferencesUtils.getThresholdHorizontalAccuracy();
                            return getString(R.string.settings_recording_min_required_accuracy_summary, formatter.formatDistance(distance));
                        }
                );

        findPreference(getString(R.string.min_sampling_interval_key))
                .setSummaryProvider(
                        preference -> {
                            Duration interval = PreferencesUtils.getMinSamplingInterval();
                            return getString(R.string.settings_recording_location_frequency_summary, getString(R.string.value_integer_second, interval.getSeconds()));
                        }
                );
    }

    @Override
    public void onStart() {
        super.onStart();
        ((SettingsActivity) getActivity()).getSupportActionBar().setTitle(R.string.settings_sensors_title);
    }


    @Override
    public void onResume() {
        super.onResume();

        ListPreference minSamplingInterval = findPreference(getString(R.string.min_sampling_interval_key));
        minSamplingInterval.setEntries(PreferencesUtils.getMinSamplingIntervalEntries());

        ListPreference recordingGpsAccuracy = findPreference(getString(R.string.recording_gps_accuracy_key));
        recordingGpsAccuracy.setEntries(PreferencesUtils.getThresholdHorizontalAccuracyEntries());

        orderSensorsByConnection();
    }

    /**
     * Paired sensors lead the roster so the ones actually in use are the first thing on
     * screen; unpaired slots keep their canonical order below them.
     */
    private void orderSensorsByConnection() {
        int next = 0;
        for (int pass = 0; pass < 2; pass++) {
            boolean pairedPass = pass == 0;
            for (int key : SENSOR_KEYS) {
                Preference preference = findPreference(getString(key));
                if (preference != null && isPaired(key) == pairedPass) {
                    preference.setOrder(next++);
                }
            }
        }
        Preference wheel = findPreference(getString(R.string.settings_sensor_bluetooth_cycling_speed_wheel_circumference_key));
        if (wheel != null) {
            wheel.setOrder(100);
        }
    }

    private boolean isPaired(int key) {
        return isPaired(PreferencesUtils.getString(key, getString(R.string.sensor_type_value_none)),
                SensorType.NONE.getPreferenceValue());
    }

    /** A sensor slot is paired when it stores a real device value, not the empty sentinel. */
    static boolean isPaired(@Nullable String stored, @NonNull String noneValue) {
        return stored != null && !stored.isEmpty() && !noneValue.equals(stored);
    }

    @Override
    public void onDisplayPreferenceDialog(@NonNull Preference preference) {
        if (preference instanceof BluetoothLeSensorPreference) {
            if(!PermissionRequester.BLUETOOTH.hasPermission(preference.getContext())) {
                // TODO: maybe use requestPermissionsIfNeeded here or disable preferences at all
                // Actionable error (motion spec Step 4): persistent Snackbar whose action
                // opens this app's settings page, where the permission can be granted.
                View anchor = getView();
                if (anchor != null) {
                    Snackbar.make(anchor, R.string.permission_bluetooth_failed, Snackbar.LENGTH_LONG)
                            .setAction(R.string.menu_settings, v -> startActivity(new Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + requireContext().getPackageName()))))
                            .show();
                } else {
                    Toast.makeText(getActivity(), R.string.permission_bluetooth_failed, Toast.LENGTH_LONG).show();
                }
                return;
            }

            DialogFragment dialogFragment = ((BluetoothLeSensorPreference) preference).createInstance();

            // Deprecation not fixed upstream: https://issuetracker.google.com/issues/181793702
            dialogFragment.setTargetFragment(this, 0);
            dialogFragment.show(getParentFragmentManager(), getClass().getSimpleName());
            return;
        }

        super.onDisplayPreferenceDialog(preference);
    }

    private void setWheelCircumferenceInputFilter() {
        EditTextPreference wheelPreference = findPreference(getString(R.string.settings_sensor_bluetooth_cycling_speed_wheel_circumference_key));
        wheelPreference.setOnPreferenceChangeListener((preference, newValue) -> {
            if (newValue instanceof String newValueString) {
                try {
                    int newValueInt = Integer.parseInt(newValueString);
                    return newValueInt >= 100 && newValueInt < 4000;
                } catch (NumberFormatException e) {
                    Log.w(TAG, "Entered string is no number.");
                }
            }
            return false;
        });
    }

    private void setHeartRateAlertThresholdInputFilter() {
        EditTextPreference thresholdPreference = findPreference(getString(R.string.settings_heart_rate_alert_threshold_percent_key));
        thresholdPreference.setOnPreferenceChangeListener((preference, newValue) -> {
            if (newValue instanceof String newValueString) {
                try {
                    int percent = Integer.parseInt(newValueString);
                    return percent >= PreferencesUtils.MIN_HEART_RATE_ALERT_PERCENT
                            && percent <= PreferencesUtils.MAX_HEART_RATE_ALERT_PERCENT;
                } catch (NumberFormatException e) {
                    Log.w(TAG, "Entered heart rate alert percentage is no number.");
                }
            }
            return false;
        });
    }
}
