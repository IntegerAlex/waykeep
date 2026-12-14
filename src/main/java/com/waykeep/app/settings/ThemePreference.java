package com.waykeep.app.settings;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.waykeep.app.R;

/**
 * Theme setting as what it actually is: one mode (system / day / night), plus OLED-friendly
 * black and dynamic colour. All three compose the single value stored under {@code theme_key}.
 */
public class ThemePreference extends Preference {

    private MaterialButtonToggleGroup modeGroup;
    private MaterialSwitch oledSwitch;
    private MaterialSwitch dynamicSwitch;
    private boolean binding;

    private final MaterialButtonToggleGroup.OnButtonCheckedListener modeListener = (group, checkedId, isChecked) -> {
        if (!isChecked || binding || modeGroup == null || dynamicSwitch == null || oledSwitch == null) {
            return;
        }
        int mode;
        if (checkedId == R.id.theme_mode_day) {
            mode = PreferencesUtils.THEME_MODE_DAY;
        } else if (checkedId == R.id.theme_mode_night) {
            mode = oledSwitch.isChecked()
                    ? PreferencesUtils.THEME_MODE_OLED : PreferencesUtils.THEME_MODE_NIGHT;
        } else {
            mode = PreferencesUtils.THEME_MODE_SYSTEM;
        }
        oledSwitch.setEnabled(isNight(mode));
        write(mode, dynamicSwitch.isChecked());
    };

    public ThemePreference(@NonNull Context context, AttributeSet attrs) {
        super(context, attrs);
        setPersistent(false);
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        modeGroup = (MaterialButtonToggleGroup) holder.findViewById(R.id.theme_mode_group);
        oledSwitch = (MaterialSwitch) holder.findViewById(R.id.theme_oled);
        dynamicSwitch = (MaterialSwitch) holder.findViewById(R.id.theme_dynamic);
        if (modeGroup == null || oledSwitch == null || dynamicSwitch == null) {
            return;
        }

        int value = PreferencesUtils.getThemeValue();
        int mode = PreferencesUtils.themeModeOf(value);

        binding = true;
        modeGroup.check(segmentOf(mode));
        oledSwitch.setChecked(mode == PreferencesUtils.THEME_MODE_OLED);
        oledSwitch.setEnabled(isNight(mode));
        dynamicSwitch.setChecked(PreferencesUtils.themeDynamicOf(value));
        binding = false;

        modeGroup.removeOnButtonCheckedListener(modeListener);
        modeGroup.addOnButtonCheckedListener(modeListener);
        oledSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            write(checked ? PreferencesUtils.THEME_MODE_OLED : PreferencesUtils.THEME_MODE_NIGHT,
                    dynamicSwitch.isChecked());
        });
        dynamicSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            write(PreferencesUtils.themeModeOf(PreferencesUtils.getThemeValue()), checked);
        });
    }

    private void write(int mode, boolean dynamicColor) {
        int value = PreferencesUtils.themeValue(mode, dynamicColor);
        if (value != PreferencesUtils.getThemeValue()) {
            PreferencesUtils.setThemeValue(value);
        }
    }

    private static boolean isNight(int mode) {
        return mode == PreferencesUtils.THEME_MODE_NIGHT || mode == PreferencesUtils.THEME_MODE_OLED;
    }

    private static int segmentOf(int mode) {
        if (mode == PreferencesUtils.THEME_MODE_DAY) {
            return R.id.theme_mode_day;
        }
        if (isNight(mode)) {
            return R.id.theme_mode_night;
        }
        return R.id.theme_mode_system;
    }
}
