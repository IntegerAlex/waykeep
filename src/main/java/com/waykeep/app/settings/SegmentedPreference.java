package com.waykeep.app.settings;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.waykeep.app.R;

/**
 * A preference shown as one tonal segmented control (the app's standard control language)
 * instead of a list dialog. The layout provides three segments; entries may use fewer.
 *
 * <p>Storage stays with the caller: the preference is not persistent, it reports the chosen
 * value through {@link OnValueChangedListener}.</p>
 */
public class SegmentedPreference extends Preference {

    public interface OnValueChangedListener {
        void onValueChanged(@NonNull String value);
    }

    private static final int SEGMENTS = 3;

    private CharSequence[] entries = new CharSequence[0];
    private String[] values = new String[0];
    private String value = "";
    @Nullable
    private OnValueChangedListener valueChangedListener;
    @Nullable
    private MaterialButtonToggleGroup group;
    private boolean binding;

    private final MaterialButtonToggleGroup.OnButtonCheckedListener checkedListener = (toggleGroup, checkedId, isChecked) -> {
        if (!isChecked || binding) {
            return;
        }
        View checked = toggleGroup.findViewById(checkedId);
        if (checked == null || checked.getTag() == null) {
            return;
        }
        value = (String) checked.getTag();
        if (valueChangedListener != null) {
            valueChangedListener.onValueChanged(value);
        }
    };

    public SegmentedPreference(@NonNull Context context, AttributeSet attrs) {
        super(context, attrs);
        setPersistent(false);
    }

    /** Sets the segment labels and the values they stand for, in order. */
    public void setEntries(@NonNull CharSequence[] entries, @NonNull String[] values) {
        if (entries.length != values.length) {
            throw new IllegalArgumentException("entries and values must line up");
        }
        this.entries = entries;
        this.values = values;
        notifyChanged();
    }

    public void setValue(@NonNull String value) {
        this.value = value;
        if (group != null) {
            binding = true;
            group.check(segmentForValue(value));
            binding = false;
        }
    }

    @NonNull
    public String getValue() {
        return value;
    }

    public void setOnValueChangedListener(@Nullable OnValueChangedListener listener) {
        this.valueChangedListener = listener;
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        group = (MaterialButtonToggleGroup) holder.findViewById(R.id.segmented_group);
        if (group == null) {
            return;
        }

        for (int i = 0; i < SEGMENTS; i++) {
            MaterialButton button = (MaterialButton) group.getChildAt(i);
            if (i < entries.length) {
                button.setVisibility(View.VISIBLE);
                button.setText(entries[i]);
                button.setTag(values[i]);
            } else {
                button.setVisibility(View.GONE);
                button.setTag(null);
            }
        }

        binding = true;
        group.check(segmentForValue(value));
        binding = false;

        // Holders are shared between preferences with the same layout; never leave another
        // instance's listener attached to this toggle group.
        group.clearOnButtonCheckedListeners();
        group.addOnButtonCheckedListener(checkedListener);
    }

    private int segmentForValue(@NonNull String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return ((MaterialButton) group.getChildAt(i)).getId();
            }
        }
        return View.NO_ID;
    }
}
