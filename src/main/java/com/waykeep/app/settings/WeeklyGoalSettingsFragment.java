package com.waykeep.app.settings;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.slider.Slider;
import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.TrackListIterator;
import com.waykeep.app.data.insights.WeekDays;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.databinding.FragmentWeeklyGoalBinding;
import com.waykeep.app.ui.widget.GoalWidgetProvider;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The weekly goal control: one big value, a slider, steppers, presets and an explanation of
 * everything the goal drives, previewed with the real Home week profile.
 *
 * <p>The goal is stored as metres in the same preference the old text field used, so the
 * hero, the streak, the widget and the share card keep reading it unchanged.</p>
 */
public class WeeklyGoalSettingsFragment extends Fragment {

    private static final long STEP_M = 5_000;
    private static final long[] PRESETS_M = {10_000, 20_000, 42_000, 50_000};
    private static final float MIN_SLIDER_MAX_KM = 150;

    private FragmentWeeklyGoalBinding viewBinding;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private ExecutorService executor;
    @Nullable
    private WeekDays weekDays;
    @Nullable
    private DistanceFormatter formatter;
    @Nullable
    private DistanceFormatter presetFormatter;

    /** Value shown on screen; equals the stored goal except while the slider is being dragged. */
    private long goalM;
    private long storedGoalM;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        viewBinding = FragmentWeeklyGoalBinding.inflate(inflater, container, false);
        return viewBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        executor = Executors.newSingleThreadExecutor();
        formatter = DistanceFormatter.Builder()
                .setUnit(PreferencesUtils.getUnitSystem())
                .setDecimalPlaces(1)
                .build(requireContext());
        presetFormatter = DistanceFormatter.Builder()
                .setUnit(PreferencesUtils.getUnitSystem())
                .setDecimalPlaces(0)
                .build(requireContext());

        storedGoalM = Math.round(PreferencesUtils.getWeeklyGoalDistance().toM());
        goalM = storedGoalM;
        viewBinding.weeklyGoalSlider.setValueTo(
                Math.max(MIN_SLIDER_MAX_KM, (float) Math.ceil(storedGoalM / 1000.0)));
        viewBinding.weeklyGoalSlider.setValue(snapKm(storedGoalM));

        viewBinding.weeklyGoalSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser) {
                renderGoal(Math.round(value * 1000));
            }
        });
        viewBinding.weeklyGoalSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                commitGoal(Math.round(slider.getValue() * 1000));
            }
        });
        // Keyboard users never get a touch-stop event; persist when the slider loses focus.
        viewBinding.weeklyGoalSlider.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                commitGoal(Math.round(viewBinding.weeklyGoalSlider.getValue() * 1000));
            }
        });

        viewBinding.weeklyGoalDecrease.setOnClickListener(v -> commitGoal(goalM - STEP_M));
        viewBinding.weeklyGoalIncrease.setOnClickListener(v -> commitGoal(goalM + STEP_M));

        Chip[] presetChips = {
                viewBinding.weeklyGoalPreset10,
                viewBinding.weeklyGoalPreset20,
                viewBinding.weeklyGoalPreset42,
                viewBinding.weeklyGoalPreset50
        };
        for (int i = 0; i < PRESETS_M.length; i++) {
            long preset = PRESETS_M[i];
            presetChips[i].setText(presetFormatter.formatDistance(Distance.of(preset)));
            presetChips[i].setOnClickListener(v -> commitGoal(preset));
        }

        long defaultM = Long.parseLong(getString(R.string.settings_weekly_goal_default));
        viewBinding.weeklyGoalResetValue.setText(formatter.formatDistance(Distance.of(defaultM)));
        viewBinding.weeklyGoalReset.setOnClickListener(v -> commitGoal(defaultM));

        renderGoal(goalM);
        loadWeekPreview();
    }

    @Override
    public void onStart() {
        super.onStart();
        ((SettingsActivity) requireActivity()).getSupportActionBar()
                .setTitle(R.string.settings_weekly_goal_title);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        mainHandler.removeCallbacksAndMessages(null);
        viewBinding = null;
    }

    private void commitGoal(long meters) {
        long clamped = Math.max(0, Math.min(sliderMaxM(), meters));
        renderGoal(clamped);
        if (clamped == storedGoalM) {
            return;
        }
        storedGoalM = clamped;
        PreferencesUtils.setWeeklyGoalDistance(Distance.of(clamped));
        GoalWidgetProvider.requestRefresh(requireContext().getApplicationContext());
    }

    private void renderGoal(long meters) {
        goalM = meters;
        DistanceFormatter distanceFormatter = formatter;
        if (viewBinding == null || distanceFormatter == null) {
            return;
        }
        viewBinding.weeklyGoalValue.setText(meters == 0
                ? getString(R.string.settings_weekly_goal_off)
                : distanceFormatter.formatDistance(Distance.of(meters)));

        float km = snapKm(meters);
        if (Math.abs(viewBinding.weeklyGoalSlider.getValue() - km) > 0.05f) {
            viewBinding.weeklyGoalSlider.setValue(km);
        }
        viewBinding.weeklyGoalPreset10.setChecked(goalM == PRESETS_M[0]);
        viewBinding.weeklyGoalPreset20.setChecked(goalM == PRESETS_M[1]);
        viewBinding.weeklyGoalPreset42.setChecked(goalM == PRESETS_M[2]);
        viewBinding.weeklyGoalPreset50.setChecked(goalM == PRESETS_M[3]);
        updatePreview();
    }

    private void updatePreview() {
        if (viewBinding == null) {
            return;
        }
        WeekDays days = weekDays;
        viewBinding.weeklyGoalPreview.setValues(
                days != null ? days.metersByDay() : new double[WeekDays.DAYS],
                goalM,
                days != null ? days.today() : LocalDate.now());
    }

    /**
     * Loads the same rolling seven-day window the Home hero uses, off the main thread, so the
     * preview is the real profile at the chosen goal rather than a drawing of one.
     */
    private void loadWeekPreview() {
        ExecutorService background = executor;
        if (background == null) {
            return;
        }
        Context context = requireContext().getApplicationContext();
        background.execute(() -> {
            List<TrackListIterator.Item> items = new ArrayList<>();
            try (TrackListIterator iterator = new ContentProviderUtils(context).searchTracks(null)) {
                while (iterator.hasNext()) {
                    items.add(iterator.next());
                }
            } catch (RuntimeException e) {
                return;
            }
            WeekDays days = WeekDays.compute(items, Instant.now(), ZoneId.systemDefault());
            mainHandler.post(() -> {
                if (viewBinding == null) {
                    return;
                }
                weekDays = days;
                updatePreview();
            });
        });
    }

    private long sliderMaxM() {
        return (long) (viewBinding.weeklyGoalSlider.getValueTo() * 1000);
    }

    /** The slider moves in 0.1 km steps; stored goals may carry any metre value. */
    private static float snapKm(long meters) {
        return Math.round(meters / 100f) / 10f;
    }
}
