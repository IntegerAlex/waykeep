/*
 * Copyright 2012 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package com.waykeep.app.settings;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.SharedPreferences.Editor;
import android.content.res.Resources;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.DynamicColors;

import java.text.NumberFormat;
import java.text.ParsePosition;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.waykeep.app.R;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.HeartRate;
import com.waykeep.app.data.models.HeartRateZones;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.io.file.TrackFileFormat;
import com.waykeep.app.io.file.TrackFilenameGenerator;
import com.waykeep.app.sensors.driver.SensorType;
import com.waykeep.app.ui.customRecordingLayout.DataField;
import com.waykeep.app.ui.customRecordingLayout.RecordingLayout;
import com.waykeep.app.ui.customRecordingLayout.RecordingLayoutIO;
import com.waykeep.app.ui.trackmap.RouteColor;
import com.waykeep.app.ui.util.HapticPattern;

/**
 * Utilities to access preferences stored in {@link SharedPreferences}.
 *
 * @author Jimmy Shih
 */
//TODO Separate layout-related preferences into a class
public class PreferencesUtils {

    private final static String TAG = PreferencesUtils.class.getSimpleName();
    private static final double MIN_CUSTOM_VOICE_ANNOUNCEMENT_DISTANCE = 0.1;
    private static final long MIN_WEEKLY_GOAL_METERS = 1000;
    static final int MIN_HEART_RATE_ALERT_PERCENT = 80;
    static final int MAX_HEART_RATE_ALERT_PERCENT = 100;

    private static final int PREFERENCES_VERSION = 2;

    private PreferencesUtils() {
    }

    private static SharedPreferences sharedPreferences;

    private static Resources resources;

    /**
     * Must be called during application startup.
     */
    public static void initPreferences(final Context context) {
        PreferencesUtils.resources = context.getResources();
        PreferencesUtils.sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);

        PreferencesOpenHelper.newInstance(PREFERENCES_VERSION).check();
    }

    public static void registerOnSharedPreferenceChangeListener(SharedPreferences.OnSharedPreferenceChangeListener changeListener) {
        sharedPreferences.registerOnSharedPreferenceChangeListener(changeListener);
        changeListener.onSharedPreferenceChanged(sharedPreferences, null);
    }

    public static void registerOnSharedPreferenceChangeListenerSilent(SharedPreferences.OnSharedPreferenceChangeListener changeListener) {
        sharedPreferences.registerOnSharedPreferenceChangeListener(changeListener);
    }

    public static void unregisterOnSharedPreferenceChangeListener(SharedPreferences.OnSharedPreferenceChangeListener changeListener) {
        sharedPreferences.unregisterOnSharedPreferenceChangeListener(changeListener);
    }

    public static String getDefaultActivityTypeLocalized() {
        return getString(R.string.default_activity_key, resources.getString(R.string.default_activity_default));
    }

    public static void setDefaultActivityLocalized(String newDefaultActivity) {
        setString(R.string.default_activity_key, newDefaultActivity);
    }

    public static boolean isGpsAltitudeFallbackEnabled() {
        return getBoolean(R.string.gps_altitude_fallback_key, false);
    }

    /**
     * #1879: user-defined activity types, stored name\u0001iconEnumName per line.
     * Migrates the earlier comma-separated preference on first read.
     */
    @NonNull
    public static List<String> getCustomActivityTypes() {
        return parseCustomActivityTypes().stream().map(e -> e[0]).toList();
    }

    @Nullable
    public static String getCustomActivityTypeIconName(@NonNull String name) {
        return parseCustomActivityTypes().stream()
                .filter(e -> e[0].equals(name))
                .map(e -> e[1])
                .findFirst()
                .orElse(null);
    }

    public static void addCustomActivityType(@NonNull String name, @Nullable String iconActivityTypeName) {
        List<String[]> entries = parseCustomActivityTypes();
        entries.removeIf(e -> e[0].equalsIgnoreCase(name));
        entries.add(new String[]{name, iconActivityTypeName == null ? "" : iconActivityTypeName});
        storeCustomActivityTypes(entries);
    }

    public static void removeCustomActivityType(@NonNull String name) {
        List<String[]> entries = parseCustomActivityTypes();
        entries.removeIf(e -> e[0].equals(name));
        storeCustomActivityTypes(entries);
    }

    /**
     * Renames a custom type in the picker. Track records already saved keep the old name
     * (activity types are stored as free text on each track).
     */
    public static void renameCustomActivityType(@NonNull String oldName, @NonNull String newName) {
        List<String[]> entries = parseCustomActivityTypes();
        for (String[] entry : entries) {
            if (entry[0].equals(oldName)) {
                entry[0] = newName;
            }
        }
        storeCustomActivityTypes(entries);
    }

    public static void setCustomActivityTypeIcon(@NonNull String name, @Nullable String iconActivityTypeName) {
        List<String[]> entries = parseCustomActivityTypes();
        for (String[] entry : entries) {
            if (entry[0].equals(name)) {
                entry[1] = iconActivityTypeName == null ? "" : iconActivityTypeName;
            }
        }
        storeCustomActivityTypes(entries);
    }

    @NonNull
    private static List<String[]> parseCustomActivityTypes() {
        List<String[]> entries = new ArrayList<>();
        String raw = getString(R.string.custom_activity_types_v2_key, "");
        if (raw.isBlank()) {
            // One-time migration from the earlier comma-separated preference.
            String legacy = getString(R.string.custom_activity_types_key, "");
            if (!legacy.isBlank()) {
                for (String name : legacy.split(",")) {
                    String trimmed = name.trim();
                    if (!trimmed.isEmpty()) {
                        entries.add(new String[]{trimmed, ""});
                    }
                }
                storeCustomActivityTypes(entries);
            }
            return entries;
        }
        for (String line : raw.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            String[] parts = line.split("\u0001", -1);
            entries.add(new String[]{parts[0], parts.length > 1 ? parts[1] : ""});
        }
        return entries;
    }

    private static void storeCustomActivityTypes(@NonNull List<String[]> entries) {
        StringBuilder builder = new StringBuilder();
        for (String[] entry : entries) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(entry[0]).append('\u0001').append(entry[1]);
        }
        setString(R.string.custom_activity_types_v2_key, builder.toString());
    }

    /**
     * The built-in activity types followed by the user's custom ones (deduplicated).
     */
    @NonNull
    public static List<String> getActivityTypeChoices() {
        List<String> all = new ArrayList<>(ActivityType.getLocalizedStrings(resources));
        for (String custom : getCustomActivityTypes()) {
            if (!all.contains(custom)) {
                all.add(custom);
            }
        }
        return all;
    }

    /**
     * Gets a preference key
     *
     * @param keyId the key id
     */
    private static String getKey(int keyId) {
        return resources.getString(keyId);
    }

    /**
     * Compares if keyId and key belong to the same shared preference key.
     *
     * @param keyId The resource id of the key
     * @param key   The key of the preference
     * @return true if key == null or key belongs to keyId
     */
    public static boolean isKey(int keyId, String key) {
        return key == null || key.equals(getKey(keyId));
    }

    public static boolean isKey(List<Integer> keyIds, String key) {
        for (int keyId : keyIds) {
            if (isKey(keyId, key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean getBoolean(int keyId, boolean defaultValue) {
        return sharedPreferences.getBoolean(getKey(keyId), defaultValue);
    }

    static int getInt(int keyId, int defaultValue) {
        try {
            return sharedPreferences.getInt(getKey(keyId), defaultValue);
        } catch (ClassCastException e) {
            //Ignore
        }

        //NOTE: We assume that the data was stored as String due to use of ListPreference.
        try {
            String stringValue = sharedPreferences.getString(getKey(keyId), null);
            return Integer.parseInt(stringValue);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static float getFloat(int keyId, float defaultValue) {
        try {
            return sharedPreferences.getFloat(getKey(keyId), defaultValue);
        } catch (ClassCastException e) {
            //Ignore
        }

        //NOTE: We assume that the data was stored as String due to use of ListPreference.
        try {
            String stringValue = sharedPreferences.getString(getKey(keyId), null);
            return Float.parseFloat(stringValue);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static long getLong(int keyId, long defaultValue) {
        try {
            return sharedPreferences.getLong(getKey(keyId), defaultValue);
        } catch (ClassCastException e) {
            // Ignore.
        }

        try {
            String stringValue = sharedPreferences.getString(getKey(keyId), null);
            return Long.parseLong(stringValue);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static String getString(int keyId, String defaultValue) {
        return sharedPreferences.getString(getKey(keyId), defaultValue);
    }

    /** True unless the user hid the GPS confidence line on saved activities. */
    public static boolean shouldShowGpsConfidence() {
        return getBoolean(R.string.settings_recording_gps_confidence_key, true);
    }

    /** True unless the user opted out of the accidental-pause guard. */
    public static boolean shouldConfirmPause() {
        return getBoolean(R.string.settings_recording_pause_confirmation_key, true);
    }

    /** Recording feedback mode; falls back to distinct patterns for an unrecognised stored value. */
    public static HapticPattern.Mode getHapticMode() {
        String value = getString(R.string.settings_recording_haptics_key,
                resources.getString(R.string.settings_recording_haptics_default));
        try {
            return HapticPattern.Mode.valueOf(value);
        } catch (IllegalArgumentException e) {
            return HapticPattern.Mode.DISTINCT;
        }
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    public static void setString(int keyId, String value) {
        Editor editor = sharedPreferences.edit();
        editor.putString(getKey(keyId), value);
        editor.apply();
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    public static void setString(int keyId, int valueId) {
        setString(keyId, resources.getString(valueId));
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PACKAGE_PRIVATE)
    public static void setBoolean(int keyId, Boolean value) {
        Editor editor = sharedPreferences.edit();
        editor.putBoolean(getKey(keyId), value);
        editor.apply();
    }

    static void setInt(int keyId, int value) {
        Editor editor = sharedPreferences.edit();
        editor.putInt(getKey(keyId), value);
        editor.apply();
    }

    private static void setLong(int keyId, long value) {
        Editor editor = sharedPreferences.edit();
        editor.putLong(getKey(keyId), value);
        editor.apply();
    }

    public static boolean isPublicAPIenabled() {
        return getBoolean(R.string.publicapi_enabled_key, resources.getBoolean(R.bool.publicapi_enabled_default));
    }

    public static boolean isPublicAPIDashboardEnabled() {
        return getBoolean(R.string.publicapi_dashboard_enabled_key, resources.getBoolean(R.bool.publicapi_dashboard_enabled_default));
    }

    public static boolean shouldShowIntroduction() {
        return getBoolean(R.string.show_introduction_screen_key, resources.getBoolean(R.bool.show_introduction_screen_default));
    }

    public static void setShowIntroduction(boolean introduction) {
        setBoolean(R.string.show_introduction_screen_key, introduction);
    }

    public static boolean shouldShowTour() {
        return getBoolean(R.string.show_tour_key, resources.getBoolean(R.bool.show_tour_default));
    }

    public static void setShowTour(boolean tour) {
        setBoolean(R.string.show_tour_key, tour);
    }

    public static UnitSystem getUnitSystem() {
        final String STATS_UNIT_DEFAULT = resources.getString(R.string.stats_units_default);

        final String VALUE = getString(R.string.stats_units_key, STATS_UNIT_DEFAULT);
        return Arrays.stream(UnitSystem.values())
                .filter(d -> VALUE.equals(resources.getString(d.getPreferenceId(), STATS_UNIT_DEFAULT)))
                .findFirst()
                .orElse(UnitSystem.defaultUnitSystem()); //TODO This AGAIN defines the default
    }

    public static void setUnit(UnitSystem unitSystem) {
        setString(R.string.stats_units_key, unitSystem.getPreferenceId());
    }

    //TODO Check if actually needed or can be superseeded by a flexible default in getUnit()
    public static void applyDefaultUnit() {
        if (getString(R.string.stats_units_key, "").isEmpty()) {
            if (!Locale.US.equals(Locale.getDefault())) {
                setUnit(UnitSystem.METRIC);
            } else {
                setUnit(UnitSystem.METRIC);
            }
        }
    }

    public static boolean isReportSpeed(String activityTypeLocalized) {
        final String STATS_RATE_DEFAULT = resources.getString(R.string.stats_rate_default);
        String currentStatsRate = getString(R.string.stats_rate_key, STATS_RATE_DEFAULT);
        if (currentStatsRate.equals(getString(R.string.stats_rate_speed_or_pace_default, STATS_RATE_DEFAULT))) {
            return ActivityType.findByLocalizedString(resources, activityTypeLocalized)
                    .isShowSpeedPreferred();
        }

        return currentStatsRate.equals(resources.getString(R.string.stats_rate_speed));
    }

    public static boolean isReportSpeed(Track track) {
        return isReportSpeed(track.activityTypeLocalized());
    }

    public static SensorType getSensorType(String address) {
        return Arrays.stream(SensorType.values())
                .filter(it -> it.getPreferenceValue().equals(address))
                .findFirst()
                .orElse(SensorType.REMOTE);
    }

    public static Distance getWheelCircumference() {
        final int DEFAULT = Integer.parseInt(resources.getString(R.string.settings_sensor_bluetooth_cycling_speed_wheel_circumference_default));
        return Distance.ofMM(getInt(R.string.settings_sensor_bluetooth_cycling_speed_wheel_circumference_key, DEFAULT));
    }

    public static boolean getBluetoothFilterEnabled() {
        final boolean DEFAULT = resources.getBoolean(R.bool.settings_sensor_bluetooth_service_filter_enabled_default);
        return getBoolean(R.string.settings_sensor_bluetooth_service_filter_enabled_key, DEFAULT);
    }

    public static HeartRateZones getHeartRateZones() {
        final int DEFAULT = Integer.parseInt(resources.getString(R.string.settings_sensor_heart_rate_max_default));
        int value = getInt(R.string.settings_sensor_heart_rate_max_key, DEFAULT);
        return new HeartRateZones(HeartRate.of(value));
    }

    public static boolean isHeartRateAlertEnabled() {
        return getBoolean(R.string.settings_heart_rate_alert_enabled_key, false);
    }

    /**
     * Percentage of maximum heart rate used as the one-shot alert threshold.
     * Values outside 80–100 are clamped so a bad entry cannot disable or spam the alert.
     */
    public static int getHeartRateAlertThresholdPercent() {
        int defaultValue = Integer.parseInt(resources.getString(R.string.settings_heart_rate_alert_threshold_percent_default));
        int value = getInt(R.string.settings_heart_rate_alert_threshold_percent_key, defaultValue);
        return Math.max(MIN_HEART_RATE_ALERT_PERCENT, Math.min(MAX_HEART_RATE_ALERT_PERCENT, value));
    }

    public static boolean shouldShowStatsOnLockscreen() {
        final boolean STATS_SHOW_ON_LOCKSCREEN_DEFAULT = resources.getBoolean(R.bool.stats_show_on_lockscreen_while_recording_default);
        return getBoolean(R.string.stats_show_on_lockscreen_while_recording_key, STATS_SHOW_ON_LOCKSCREEN_DEFAULT);
    }

    public static boolean shouldKeepScreenOn() {
        final boolean DEFAULT = resources.getBoolean(R.bool.stats_keep_screen_on_while_recording_default);
        return getBoolean(R.string.stats_keep_screen_on_while_recording_key, DEFAULT);
    }

    public static boolean isMapOfflineOnly() {
        final boolean DEFAULT = resources.getBoolean(R.bool.map_offline_only_default);
        return getBoolean(R.string.map_offline_only_key, DEFAULT);
    }

    public static boolean isMapRotateWithHeading() {
        final boolean DEFAULT = resources.getBoolean(R.bool.map_rotate_with_heading_default);
        return getBoolean(R.string.map_rotate_with_heading_key, DEFAULT);
    }

    public static RouteColor getRouteColor() {
        return RouteColor.fromPreference(
                getString(R.string.settings_route_color_key, resources.getString(R.string.settings_route_color_default)));
    }

    public static final String MAP_STYLE_CYCLOSM = "cyclosm";
    public static final String MAP_STYLE_HOT = "hot";
    public static final String MAP_STYLE_MINIMAL = "minimal";

    public static String getMapStyle() {
        return getString(R.string.map_style_key, MAP_STYLE_CYCLOSM);
    }

    public static void setMapStyle(String style) {
        Editor editor = sharedPreferences.edit();
        editor.putString(getKey(R.string.map_style_key), style);
        editor.apply();
    }

    public static boolean shouldUseFullscreen() {
        final boolean DEFAULT = resources.getBoolean(R.bool.stats_fullscreen_while_recording_default);
        return getBoolean(R.string.stats_fullscreen_while_recording_key, DEFAULT);
    }

    public static boolean shouldShowGpsDisabledWarning() {
        final boolean DEFAULT = resources.getBoolean(R.bool.stats_show_gps_disabled_warnings_default);
        return getBoolean(R.string.stats_show_gps_disabled_warnings_key, DEFAULT);
    }

    public static boolean shouldShowElevation() {
        final boolean DEFAULT = resources.getBoolean(R.bool.chart_display_elevation_default);
        return getBoolean(R.string.chart_display_elevation_key, DEFAULT);
    }

    public static boolean shouldShowPaceOrSpeed() {
        final boolean DEFAULT = resources.getBoolean(R.bool.chart_display_pace_or_speed_default);
        return getBoolean(R.string.chart_display_pace_or_speed_key, DEFAULT);
    }

    public static boolean shouldShowHeartRate() {
        final boolean DEFAULT = resources.getBoolean(R.bool.chart_display_heart_rate_default);
        return getBoolean(R.string.chart_display_heart_rate_key, DEFAULT);
    }

    public static boolean shouldVoiceAnnouncementOnDeviceSpeaker() {
        final boolean DEFAULT = resources.getBoolean(R.bool.voice_on_device_speaker_default);
        return getBoolean(R.string.voice_on_device_speaker_key, DEFAULT);
    }

    public static boolean shouldVoiceAnnouncementIdle() {
        return getBoolean(R.string.voice_announce_idle_key, resources.getBoolean(R.bool.voice_announce_idle_default));
    }

    public static boolean shouldVoiceAnnounceTime() {
        return getBoolean(R.string.voice_announce_time_key, true);
    }

    public static boolean shouldVoiceAnnounceUnit() {
        return getBoolean(R.string.voice_announce_unit_key, true);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceUnit(boolean value) {
        setBoolean(R.string.voice_announce_unit_key, value);
    }

    public static Duration getVoiceAnnouncementFrequency() {
        final int DEFAULT = Integer.parseInt(resources.getString(R.string.voice_announcement_frequency_default));
        int value = getInt(R.string.voice_announcement_frequency_key, DEFAULT);
        return Duration.ofSeconds(value);
    }

    static String[] getVoiceAnnouncementFrequencyEntries() {
        String[] entryValues = resources.getStringArray(R.array.voice_announcement_frequency_values);
        String[] entries = new String[entryValues.length];
        for (int i = 0; i < entryValues.length; i++) {
            if (resources.getString(R.string.announcement_off).equals(entryValues[i])) {
                entries[i] = resources.getString(R.string.value_off);
            } else {
                int value = Integer.parseInt(entryValues[i]);
                entries[i] = resources.getString(R.string.value_integer_minute, Duration.ofSeconds(value).toMinutes());
            }
        }
        return entries;
    }

    /**
     * @return Result depends on getUnitSystem
     */
    // #2400: the custom distance continues to override only the legacy/global lap length.
    public static Distance getVoiceAnnouncementDistance() {
        final float DEFAULT = Integer.parseInt(resources.getString(R.string.voice_announcement_distance_default));
        float presetValue = getFloat(R.string.voice_announcement_distance_key, DEFAULT);
        double value = resolveVoiceAnnouncementDistance(
                getString(R.string.voice_announcement_custom_distance_key, ""), presetValue);
        return Distance.one(getUnitSystem()).multipliedBy(value);
    }

    public static Distance getVoiceAnnouncementRecentPaceDistance() {
        String defaultValue = resources.getString(R.string.voice_announcement_recent_pace_distance_default);
        double value = resolveVoiceAnnouncementDistance(
                getString(R.string.voice_announcement_recent_pace_distance_key, defaultValue),
                Double.parseDouble(defaultValue));
        return Distance.one(getUnitSystem()).multipliedBy(value);
    }

    @Nullable
    static Double parseCustomVoiceAnnouncementDistance(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String text = value.trim();
        NumberFormat numberFormat = NumberFormat.getNumberInstance();
        numberFormat.setGroupingUsed(false);
        ParsePosition position = new ParsePosition(0);
        Number parsed = numberFormat.parse(text, position);
        if (parsed == null || position.getIndex() != text.length()) {
            return null;
        }

        double distance = parsed.doubleValue();
        return Double.isFinite(distance) && distance >= MIN_CUSTOM_VOICE_ANNOUNCEMENT_DISTANCE ? distance : null;
    }

    static boolean isValidCustomVoiceAnnouncementDistance(@Nullable String value) {
        return value == null || value.isBlank() || parseCustomVoiceAnnouncementDistance(value) != null;
    }

    static double resolveVoiceAnnouncementDistance(@Nullable String customValue, double presetValue) {
        Double customDistance = parseCustomVoiceAnnouncementDistance(customValue);
        return customDistance == null ? presetValue : customDistance;
    }

    /**
     * @return Result depends on getUnitSystem
     */
    static String[] getVoiceAnnouncementDistanceEntries() {
        String[] entryValues = resources.getStringArray(R.array.voice_announcement_distance_values);
        String[] entries = new String[entryValues.length];
        UnitSystem unitSystem = getUnitSystem();

        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setDecimalPlaces(0)
                .setUnit(unitSystem)
                .build(resources);
        for (int i = 0; i < entryValues.length; i++) {
            if (resources.getString(R.string.announcement_off).equals(entryValues[i])) {
                entries[i] = resources.getString(R.string.value_off);
            } else {
                Distance distance = Distance.one(unitSystem).multipliedBy(Double.parseDouble(entryValues[i]));
                entries[i] = formatter.formatDistance(distance);
            }
        }
        return entries;
    }

    public static String[] getVoiceAnnouncementScheduleEntries() {
        String[] values = resources.getStringArray(R.array.voice_announcement_schedule_values);
        String[] entries = new String[values.length];
        UnitSystem unitSystem = getUnitSystem();
        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setDecimalPlaces(1)
                .setThreshold(0)
                .setUnit(unitSystem)
                .build(resources);

        for (int i = 0; i < values.length; i++) {
            String value = values[i];
            if ("global".equals(value)) {
                entries[i] = resources.getString(R.string.settings_announcements_schedule_global);
            } else if ("off".equals(value)) {
                entries[i] = resources.getString(R.string.settings_announcements_schedule_off);
            } else if (value.startsWith("time:")) {
                long seconds = Long.parseLong(value.substring("time:".length()));
                entries[i] = resources.getString(R.string.settings_announcements_schedule_every_minutes,
                        Duration.ofSeconds(seconds).toMinutes());
            } else {
                double amount = Double.parseDouble(value.substring("distance:".length()));
                Distance distance = Distance.one(unitSystem).multipliedBy(amount);
                entries[i] = resources.getString(R.string.settings_announcements_schedule_every_distance,
                        formatter.formatDistance(distance));
            }
        }
        return entries;
    }

    public static float getVoiceSpeedRate() {
        final float DEFAULT = Float.parseFloat(resources.getString(R.string.voice_speed_rate_default));
        return getFloat(R.string.voice_speed_rate_key, DEFAULT);
    }

    public static boolean shouldVoiceAnnounceTotalDistance() {
        return getBoolean(R.string.voice_announce_total_distance_key, true);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceTotalDistance(boolean value) {
        setBoolean(R.string.voice_announce_total_distance_key, value);
    }

    public static boolean shouldVoiceAnnounceMovingTime() {
        return getBoolean(R.string.voice_announce_moving_time_key, true);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceMovingTime(boolean value) {
        setBoolean(R.string.voice_announce_moving_time_key, value);
    }

    public static boolean shouldVoiceAnnounceAverageSpeedPace() {
        return getBoolean(R.string.voice_announce_average_speed_pace_key, true);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceAverageSpeedPace(boolean value) {
        setBoolean(R.string.voice_announce_average_speed_pace_key, value);
    }

    public static boolean shouldVoiceAnnounceLapSpeedPace() {
        return getBoolean(R.string.voice_announce_lap_speed_pace_key, true);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceLapSpeedPace(boolean value) {
        setBoolean(R.string.voice_announce_lap_speed_pace_key, value);
    }

    public static boolean shouldVoiceAnnounceLapPower() {
        return getBoolean(R.string.voice_announce_lap_power_key, getBoolean(R.bool.voice_announce_lap_power_default, false));
    }

    public static boolean shouldVoiceAnnounceHeartRateCurrent() {
        return getBoolean(R.string.voice_announce_heart_rate_current_key, false);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceHeartRateCurrent(boolean value) {
        setBoolean(R.string.voice_announce_heart_rate_current_key, value);
    }

    public static boolean shouldVoiceAnnounceLapHeartRate() {
        return getBoolean(R.string.voice_announce_lap_heart_rate_key, false);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceLapHeartRate(boolean value) {
        setBoolean(R.string.voice_announce_lap_heart_rate_key, value);
    }

    public static boolean shouldVoiceAnnounceAverageHeartRate() {
        return getBoolean(R.string.voice_announce_average_heart_rate_key, false);
    }

    @VisibleForTesting
    public static void setVoiceAnnounceAverageHeartRate(boolean value) {
        setBoolean(R.string.voice_announce_average_heart_rate_key, value);
    }

    public static Distance getRecordingDistanceInterval() {
        return Distance.of(getInt(R.string.recording_distance_interval_key, getRecordingDistanceIntervalDefaultInternal()));
    }

    /**
     * Weekly distance goal in metres. Zero means the goal is off.
     */
    public static Distance getWeeklyGoalDistance() {
        long defaultMeters = Long.parseLong(resources.getString(R.string.settings_weekly_goal_default));
        return Distance.of(getLong(R.string.settings_weekly_goal_key, defaultMeters));
    }

    /**
     * Stores the weekly distance goal in metres, in the same string form the old text field
     * wrote. Zero turns the goal off.
     */
    public static void setWeeklyGoalDistance(@NonNull Distance distance) {
        setString(R.string.settings_weekly_goal_key, String.valueOf(Math.round(distance.toM())));
    }

    /**
     * A weekly goal is either off (0) or at least 1 km.
     */
    static boolean isValidWeeklyGoalMeters(@Nullable String value) {
        if (value == null) {
            return false;
        }
        try {
            long meters = Long.parseLong(value.trim());
            return meters == 0 || meters >= MIN_WEEKLY_GOAL_METERS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static Distance getRecordingDistanceIntervalDefault() {
        return Distance.of(getRecordingDistanceIntervalDefaultInternal());
    }

    private static int getRecordingDistanceIntervalDefaultInternal() {
        return Integer.parseInt(resources.getString(R.string.recording_distance_interval_default));
    }

    static String[] getRecordingDistanceIntervalEntries() {
        String[] entryValues = resources.getStringArray(R.array.recording_distance_interval_values);
        String[] entries = new String[entryValues.length];

        final int recordingDistanceIntervalDefault = (int) getRecordingDistanceIntervalDefault().toM();
        UnitSystem unitSystem = getUnitSystem();

        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(unitSystem)
                .setDecimalPlaces(0)
                .setThreshold(Double.MAX_VALUE)
                .build(resources);
        for (int i = 0; i < entryValues.length; i++) {
            int value = Integer.parseInt(entryValues[i]);
            Distance distance = Distance.of(1).multipliedBy(value);

            String displayValue = formatter.formatDistance(distance);
            switch (unitSystem) {
                case METRIC, IMPERIAL_METER -> {
                    if (value == recordingDistanceIntervalDefault) {
                        entries[i] = resources.getString(R.string.value_integer_meter_recommended, value);
                    } else {
                        entries[i] = displayValue;
                    }
                }
                case IMPERIAL_FEET, NAUTICAL_IMPERIAL -> {
                    if (value == recordingDistanceIntervalDefault) {
                        entries[i] = resources.getString(R.string.value_integer_feet_recommended, (int) distance.toFT());
                    } else {
                        entries[i] = displayValue;
                    }
                }
                default -> throw new RuntimeException("Not implemented");
            }
        }

        return entries;
    }

    public static Distance getMaxRecordingDistance() {
        final int MAX_RECORDING_DISTANCE = Integer.parseInt(resources.getString(R.string.max_recording_distance_default));
        return Distance.of(getInt(R.string.max_recording_distance_key, MAX_RECORDING_DISTANCE));
    }

    static String[] getMaxRecordingDistanceEntries() {
        String[] entryValues = resources.getStringArray(R.array.max_recording_distance_values);
        String[] entries = new String[entryValues.length];

        final int maxRecordingDistanceDefault = Integer.parseInt(resources.getString(R.string.max_recording_distance_default));
        final int maxRecordingDistanceOff = Integer.parseInt(resources.getString(R.string.max_recording_distance_off));
        UnitSystem unitSystem = getUnitSystem();

        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setDecimalPlaces(0)
                .setThreshold(Double.MAX_VALUE)
                .setUnit(unitSystem)
                .build(resources);
        for (int i = 0; i < entryValues.length; i++) {
            int value = Integer.parseInt(entryValues[i]);
            Distance distance = Distance.of(1).multipliedBy(value);

            String displayValue = formatter.formatDistance(distance);
            switch (unitSystem) {
                case METRIC, IMPERIAL_METER -> {
                    if (value == maxRecordingDistanceDefault) {
                        entries[i] = resources.getString(R.string.value_integer_meter_recommended, value);
                    }
                    if (value == maxRecordingDistanceOff) {
                        entries[i] = resources.getString(R.string.value_off);
                    } else {
                        entries[i] = displayValue;
                    }
                }
                case IMPERIAL_FEET, NAUTICAL_IMPERIAL -> {
                    if (value == maxRecordingDistanceDefault) {
                        entries[i] = resources.getString(R.string.value_integer_feet_recommended, (int) distance.toFT());
                    }
                    if (value == maxRecordingDistanceOff) {
                        entries[i] = resources.getString(R.string.value_off);
                    } else {
                        entries[i] = displayValue;
                    }
                }
                default -> throw new RuntimeException("Not implemented");
            }
        }

        return entries;
    }

    //TODO Rename to getGpsMinSamplingInterval
    public static Duration getMinSamplingInterval() {
        final Duration MIN_SAMPLING_INTERVAL = getMinSamplingIntervalDefault();
        return Duration.ofSeconds(getInt(R.string.min_sampling_interval_key, (int) MIN_SAMPLING_INTERVAL.getSeconds()));
    }

    public static Duration getMinSamplingIntervalDefault() {
        return Duration.ofSeconds(Integer.parseInt(resources.getString(R.string.min_sampling_interval_default)));
    }

    static String[] getMinSamplingIntervalEntries() {
        String[] entryValues = resources.getStringArray(R.array.min_sampling_interval_values);
        long recommended = PreferencesUtils.getMinSamplingIntervalDefault().getSeconds();
        String[] entries = new String[entryValues.length];
        for (int i = 0; i < entryValues.length; i++) {
            int value = Integer.parseInt(entryValues[i]);

            if (value == recommended) {
                entries[i] = resources.getString(R.string.value_smallest_recommended);
            } else {
                entries[i] = value < 60 ? resources.getString(R.string.value_integer_second, value) : resources.getString(R.string.value_integer_minute, value / 60);
            }
        }

        return entries;
    }

    public static Distance getThresholdHorizontalAccuracy() {
        final int RECORDING_GPS_ACCURACY = Integer.parseInt(resources.getString(R.string.recording_gps_accuracy_default));
        return Distance.of(getInt(R.string.recording_gps_accuracy_key, RECORDING_GPS_ACCURACY));
    }

    static String[] getThresholdHorizontalAccuracyEntries() {
        String[] entryValues = resources.getStringArray(R.array.recording_gps_accuracy_values);
        String[] entries = new String[entryValues.length];

        final int recordingGPSAccuracyDefault = Integer.parseInt(resources.getString(R.string.recording_gps_accuracy_default));
        final int recordingGPSAccuracyExcellent = Integer.parseInt(resources.getString(R.string.recording_gps_accuracy_excellent));
        final int recordingGPSAccuracyPoor = Integer.parseInt(resources.getString(R.string.recording_gps_accuracy_poor));

        UnitSystem unitSystem = getUnitSystem();

        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setDecimalPlaces(0)
                .setThreshold(Double.MAX_VALUE)
                .setUnit(unitSystem)
                .build(resources);

        for (int i = 0; i < entryValues.length; i++) {
            int value = Integer.parseInt(entryValues[i]);
            Distance distance = Distance.of(1).multipliedBy(value);

            String displayValue = formatter.formatDistance(distance);
            switch (unitSystem) {
                case METRIC, IMPERIAL_METER -> {
                    if (value == recordingGPSAccuracyDefault) {
                        entries[i] = resources.getString(R.string.value_integer_meter_recommended, value);
                    } else if (value == recordingGPSAccuracyExcellent) {
                        entries[i] = resources.getString(R.string.value_integer_meter_excellent_gps, value);
                    } else if (value == recordingGPSAccuracyPoor) {
                        entries[i] = resources.getString(R.string.value_integer_meter_poor_gps, value);
                    } else {
                        entries[i] = displayValue;
                    }
                }
                case IMPERIAL_FEET, NAUTICAL_IMPERIAL -> {
                    if (value == recordingGPSAccuracyDefault) {
                        entries[i] = resources.getString(R.string.value_integer_feet_recommended, (int) distance.toFT());
                    } else if (value == recordingGPSAccuracyExcellent) {
                        entries[i] = resources.getString(R.string.value_integer_feet_excellent_gps, (int) distance.toFT());
                    } else {
                        entries[i] = displayValue;
                    }
                }
                default -> throw new RuntimeException("Not implemented");
            }
        }

        return entries;
    }

    public static Duration getIdleDurationTimeout() {
        final int DEFAULT = Integer.parseInt(resources.getString(R.string.idle_duration_default));
        int value = getInt(R.string.idle_duration_key, DEFAULT);
        return Duration.ofSeconds(value);
    }

    static String[] getIdleDurationEntries() {
        String[] entryValues = resources.getStringArray(R.array.idle_duration_values);
        String[] entries = new String[entryValues.length];

        final int idleDurationDefault = Integer.parseInt(resources.getString(R.string.idle_duration_default));

        for (int i = 0; i < entryValues.length; i++) {
            int value = Integer.parseInt(entryValues[i]);

            if (resources.getString(R.string.announcement_off).equals(entryValues[i])) {
                entries[i] = resources.getString(R.string.value_off);
            } else if (value == idleDurationDefault) {
                entries[i] = resources.getString(R.string.value_int_seconds, value);
            } else {
                entries[i] = value < 60 ? resources.getString(R.string.value_integer_second, value) : resources.getString(R.string.value_integer_minute, value / 60);
            }
        }

        return entries;
    }

    public static boolean shouldInstantExportToFile() {
        final boolean INSTANT_POST_WORKOUT_EXPORT_DEFAULT = resources.getBoolean(R.bool.post_workout_export_enabled_default);
        return getBoolean(R.string.post_workout_export_enabled_key, INSTANT_POST_WORKOUT_EXPORT_DEFAULT) && isDefaultExportDirectoryUri();
    }

    public static boolean isAutoBackupEnabled() {
        final boolean AUTO_BACKUP_ENABLED_DEFAULT = resources.getBoolean(R.bool.auto_backup_enabled_default);
        return getBoolean(R.string.auto_backup_enabled_key, AUTO_BACKUP_ENABLED_DEFAULT);
    }

    public static String getBackupLastTrackState() {
        return getString(R.string.backup_last_track_state_key, "");
    }

    public static void setBackupLastTrackState(String state) {
        setString(R.string.backup_last_track_state_key, state);
    }

    public static boolean shouldInstantExportToHealthConnect() {
        final boolean DEFAULT = resources.getBoolean(R.bool.post_workout_export_health_connect_enabled_default);
        return getBoolean(R.string.post_workout_export_health_connect_enabled_key, DEFAULT);
    }

    public static TrackFilenameGenerator getTrackFileformatGenerator() {
        String DEFAULT = resources.getString(R.string.export_filename_format_default);
        TrackFilenameGenerator generator = new TrackFilenameGenerator(getString(R.string.export_filename_format_key, DEFAULT));
        if (generator.isValid()) {
            return generator;
        } else {
            return new TrackFilenameGenerator(DEFAULT);
        }
    }

    public static TrackFileFormat getExportTrackFileFormat() {
        final String TRACKFILEFORMAT_NAME_DEFAULT = getString(R.string.export_trackfileformat_default, null);
        String trackFileFormatName = getString(R.string.export_trackfileformat_key, TRACKFILEFORMAT_NAME_DEFAULT);
        return Arrays.stream(TrackFileFormat.values())
                .filter(format -> format.getPreferenceId().equals(trackFileFormatName))
                .findFirst().orElse(TrackFileFormat.KMZ_WITH_TRACKDETAIL_AND_SENSORDATA_AND_PICTURES);
    }

    public static boolean getPreventReimportTracks() {
        final boolean defaultValue = getBoolean(R.bool.import_prevent_reimport_default, false);
        return getBoolean(R.string.import_prevent_reimport_key, defaultValue);
    }

    record ThemeConfig(int themeResourceId, int dayNight, boolean dynamicColor) {
    }

    public static final int THEME_MODE_SYSTEM = 0;
    public static final int THEME_MODE_DAY = 1;
    public static final int THEME_MODE_NIGHT = 2;
    public static final int THEME_MODE_OLED = 3;

    /**
     * The stored theme packs the mode and dynamic colour into one value: {@code mode * 2 + dynamic}.
     * Mode: 0 system, 1 day, 2 night, 3 OLED night.
     */
    static int themeValue(int mode, boolean dynamicColor) {
        int clamped = Math.max(THEME_MODE_SYSTEM, Math.min(THEME_MODE_OLED, mode));
        return clamped * 2 + (dynamicColor ? 1 : 0);
    }

    static int themeModeOf(int value) {
        return Math.max(THEME_MODE_SYSTEM, Math.min(THEME_MODE_OLED, value / 2));
    }

    static boolean themeDynamicOf(int value) {
        return value % 2 == 1;
    }

    /** Raw value stored under {@code theme_key}; 0 when it cannot be read. */
    public static int getThemeValue() {
        try {
            return Integer.parseInt(getString(R.string.theme_key, resources.getString(R.string.theme_default)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static void setThemeValue(int value) {
        setString(R.string.theme_key, String.valueOf(value));
    }

    private static ThemeConfig getThemeMode() {
        int value = getThemeValue();
        int mode = themeModeOf(value);
        boolean dynamicColor = themeDynamicOf(value);

        int themeResourceId = switch (mode) {
            case THEME_MODE_OLED -> dynamicColor ? R.style.NightOledDynamicTheme : R.style.NightOledColorTheme;
            case THEME_MODE_DAY, THEME_MODE_NIGHT ->
                    dynamicColor ? R.style.DayNightDynamicTheme : R.style.DayNightColorTheme;
            default -> dynamicColor ? R.style.DayNightDynamicTheme : R.style.DayNightColorTheme;
        };
        int dayNight = switch (mode) {
            case THEME_MODE_DAY -> AppCompatDelegate.MODE_NIGHT_NO;
            case THEME_MODE_NIGHT, THEME_MODE_OLED -> AppCompatDelegate.MODE_NIGHT_YES;
            default -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        };
        return new ThemeConfig(themeResourceId, dayNight, dynamicColor);
    }

    public static void applyTheme(Context context) {
        context.setTheme(getThemeMode().themeResourceId());
    }

    public static void applyNightMode() {
        ThemeConfig themeConfig = getThemeMode();

        AppCompatDelegate.setDefaultNightMode(themeConfig.dayNight);
    }

    public static void applyNightModeAndDynamicColors(Application application) {
        ThemeConfig themeConfig = getThemeMode();

        applyNightMode();

        if (application != null && themeConfig.dynamicColor)
            DynamicColors.applyToActivitiesIfAvailable(application);
    }

    public static void resetPreferences(Context context, boolean readAgain) {
        if (readAgain) {
            // We want to really clear settings now.
            sharedPreferences.edit().clear().commit();
        }

        // Each setting file must be mentioned here: see xml/settings.xml
        PreferenceManager.setDefaultValues(context, R.xml.settings, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_defaults, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_user_interface, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_recording, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_sensors, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_announcements, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_import_export, readAgain);
        PreferenceManager.setDefaultValues(context, R.xml.settings_public_api, readAgain);
    }

    public static Uri getDefaultExportDirectoryUri() {
        String singleExportDirectory = getString(R.string.settings_default_export_directory_key, null);
        if (singleExportDirectory == null) {
            return null;
        }
        try {
            Log.d(TAG, "DefaultExportDirectoryUri: " + singleExportDirectory);
            return Uri.parse(singleExportDirectory);
        } catch (Exception e) {
            Log.w(TAG, "Could not parse default export directory Uri: " + e.getMessage());
        }
        return null;
    }

    public static void setDefaultExportDirectoryUri(Uri directoryUri) {
        String value = directoryUri != null ? directoryUri.toString() : null;
        Log.d(TAG, "Set ExportDirectoryUri: " + directoryUri);

        setString(R.string.settings_default_export_directory_key, value);
    }

    public static boolean isDefaultExportDirectoryUri() {
        return getDefaultExportDirectoryUri() != null;
    }

    public static RecordingLayout getDefaultLayout() {
        //TODO We could merge this with Mapping, right?
        // Five registers are what a glance can use: distance (hero), moving time, current speed,
        // average speed, gain. Everything else stays available in the custom layout editor.
        List<DataField> defaultFields = List.of(
                new DataField(resources.getString(R.string.stats_custom_layout_distance_key), true, true, false),
                new DataField(resources.getString(R.string.stats_custom_layout_moving_time_key), true, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_speed_key), true, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_average_speed_key), true, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_gain_key), true, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_total_time_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_max_speed_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_average_moving_speed_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_altitude_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_loss_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_pace_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_average_moving_pace_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_average_pace_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_average_segment_pace_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_elapsed_segment_time_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_fastest_pace_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_coordinates_key), false, false, true),
                new DataField(resources.getString(R.string.stats_custom_layout_heart_rate_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_average_heart_rate_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_cadence_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_power_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_clock_key), false, false, false),
                new DataField(resources.getString(R.string.stats_custom_layout_temperature_key), false, false, false)
        );

        RecordingLayout defaultLayout = new RecordingLayout(resources.getString(R.string.stats_custom_layout_default_layout), 2);
        defaultLayout.addFields(defaultFields);
        return defaultLayout;
    }

    static String buildDefaultLayout() {
        return RecordingLayoutIO.toCSV(List.of(getDefaultLayout()));
    }

    public static RecordingLayout getCustomLayout() {
        String selectedLayout = getSelectedLayoutName();
        String csvCustomLayouts = getString(R.string.stats_custom_layouts_key, buildDefaultLayout());

        List<RecordingLayout> recordingLayouts = RecordingLayoutIO.fromCsv(csvCustomLayouts, resources);

        RecordingLayout fallback = !recordingLayouts.isEmpty() ? recordingLayouts.get(0) : getDefaultLayout();

        return recordingLayouts.stream()
                .filter(it -> it.sameName(selectedLayout))
                .findFirst()
                .orElse(fallback);
    }

    public static void updateCustomLayouts(@NonNull List<RecordingLayout> recordingLayouts) {
        setString(R.string.stats_custom_layouts_key, RecordingLayoutIO.toCSV(recordingLayouts));
    }

    public static void updateCustomLayout(@NonNull RecordingLayout recordingLayout) {
        List<RecordingLayout> preferenceRecordingLayouts = PreferencesUtils.getAllCustomLayouts();
        Optional<RecordingLayout> layoutToBeUpdated = preferenceRecordingLayouts.stream().filter(l -> l.sameName(recordingLayout)).findFirst();
        if (layoutToBeUpdated.isPresent()) {
            layoutToBeUpdated.get().replaceAllFields(recordingLayout.getFields());
            layoutToBeUpdated.get().setColumnsPerRow(recordingLayout.getColumnsPerRow());
            PreferencesUtils.updateCustomLayouts(preferenceRecordingLayouts);
        }
    }

    public static void addCustomLayout(@NonNull String layoutName) {
        ArrayList<RecordingLayout> currentLayouts = new ArrayList<>(PreferencesUtils.getAllCustomLayouts());

        RecordingLayout newCustomLayout = RecordingLayout.fromDefault(layoutName);

        currentLayouts.add(newCustomLayout);

        setString(R.string.stats_custom_layouts_key, RecordingLayoutIO.toCSV(currentLayouts));
    }

    @Nullable
    public static String getSelectedLayoutName() {
        return getString(R.string.stats_custom_layout_selected_layout_key, null);
    }

    public static void setSelectedLayoutName(String layoutName) {
        setString(R.string.stats_custom_layout_selected_layout_key, layoutName);
    }

    public static List<RecordingLayout> getAllCustomLayouts() {
        String csvCustomLayouts = getString(R.string.stats_custom_layouts_key, buildDefaultLayout());

        return RecordingLayoutIO.fromCsv(csvCustomLayouts, resources);
    }

    public static void resetCustomLayoutPreferences() {
        if (sharedPreferences.contains(resources.getString(R.string.stats_custom_layouts_key))) {
            SharedPreferences.Editor editor = sharedPreferences.edit();
            editor.remove(resources.getString(R.string.stats_custom_layouts_key));
            editor.commit();
        }
    }

    public static int getTotalRowsDeleted() {
        return getInt(R.string.total_rows_deleted_key, 0);
    }

    public static void addTotalRowsDeleted(final int totalRowsDeletedToAdd) {
        int newTotalRowsDeleted = getTotalRowsDeleted() + totalRowsDeletedToAdd;
        setInt(R.string.total_rows_deleted_key, newTotalRowsDeleted);
    }

    public static void resetTotalRowsDeleted() {
        setInt(R.string.total_rows_deleted_key, 0);
    }

}
