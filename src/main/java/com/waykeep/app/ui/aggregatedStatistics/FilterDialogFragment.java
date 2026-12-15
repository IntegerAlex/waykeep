package com.waykeep.app.ui.aggregatedStatistics;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.util.Pair;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.datepicker.MaterialDatePicker;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.TimeZone;

import com.waykeep.app.R;
import com.waykeep.app.databinding.FragmentFilterDialogBinding;
import com.waykeep.app.databinding.FragmentFilterDialogItemBinding;
import com.waykeep.app.util.StringUtils;

public class FilterDialogFragment extends DialogFragment {

    private static final String TAG = FilterDialogFragment.class.getSimpleName();
    public static final String KEY_FILTER_ITEMS = "filterItems";

    // "Any time" is an effectively unbounded range: TrackSelection only filters when both ends
    // exist and the callback requires non-null dates.
    // ponytail: epoch..tomorrow includes every real track; the stats header prints that wide range.
    private static final LocalDateTime ANY_TIME_START = LocalDateTime.of(1970, 1, 1, 0, 0);

    private FilterDialogListener filterDialogListener;
    private ArrayList<FilterItem> filterItems = new ArrayList<>();
    private MaterialDatePicker<Pair<Long, Long>> dateRangePicker;

    public static void showDialog(FragmentManager fragmentManager) {
        FilterDialogFragment filterDialogFragment = new FilterDialogFragment();
        filterDialogFragment.show(fragmentManager, TAG);
    }

    public static void showDialog(FragmentManager fragmentManager, ArrayList<FilterItem> items) {
        Bundle bundle = new Bundle();
        bundle.putParcelableArrayList(KEY_FILTER_ITEMS, items);

        FilterDialogFragment filterDialogFragment = new FilterDialogFragment();
        filterDialogFragment.setArguments(bundle);
        filterDialogFragment.show(fragmentManager, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        filterItems = getArguments().getParcelableArrayList(KEY_FILTER_ITEMS);

        FragmentFilterDialogBinding layout = FragmentFilterDialogBinding.inflate(getActivity().getLayoutInflater());

        setupDragHandle(layout);
        setupActivityChips(layout);
        setupDateRange(layout);

        layout.filterClear.setOnClickListener(v -> clearFilters(layout));
        layout.filterApply.setOnClickListener(v -> {
            Pair<LocalDateTime, LocalDateTime> range = selectedDateRange(layout);
            filterDialogListener.onFilterDone(filterItems, range.first, range.second);
            dismiss();
        });

        AlertDialog.Builder builder = new AlertDialog.Builder(getActivity());
        builder.setView(layout.getRoot(), 0, 0, 0, 0);

        return builder.create();
    }

    private void setupDragHandle(FragmentFilterDialogBinding layout) {
        GradientDrawable handle = new GradientDrawable();
        handle.setCornerRadius(2 * getResources().getDisplayMetrics().density);
        handle.setColor(MaterialColors.getColor(layout.filterDragHandle, com.google.android.material.R.attr.colorOutlineVariant));
        layout.filterDragHandle.setBackground(handle);
    }

    private void setupActivityChips(FragmentFilterDialogBinding layout) {
        for (FilterItem item : filterItems) {
            FragmentFilterDialogItemBinding view = FragmentFilterDialogItemBinding.inflate(getActivity().getLayoutInflater());
            Chip chip = view.getRoot();

            chip.setText(item.value);
            chip.setChecked(item.isChecked);
            chip.setOnClickListener(v -> {
                item.isChecked = chip.isChecked();
                layout.filterActivityAll.setChecked(areAllActivityChipsChecked(layout.filterItems));
            });

            layout.filterItems.addView(chip);
        }

        layout.filterActivityAll.setOnClickListener(v -> {
            boolean checkAll = !areAllActivityChipsChecked(layout.filterItems);
            for (int i = 0; i < layout.filterItems.getChildCount(); i++) {
                View child = layout.filterItems.getChildAt(i);
                if (child instanceof Chip chip && chip.getId() != R.id.filter_activity_all) {
                    chip.setChecked(checkAll);
                }
            }
            filterItems.forEach(item -> item.isChecked = checkAll);
            layout.filterActivityAll.setChecked(checkAll);
        });

        layout.filterActivityAll.setChecked(areAllActivityChipsChecked(layout.filterItems));
    }

    private static boolean areAllActivityChipsChecked(ChipGroup chipGroup) {
        for (int i = 0; i < chipGroup.getChildCount(); i++) {
            View child = chipGroup.getChildAt(i);
            if (child instanceof Chip chip && chip.getId() != R.id.filter_activity_all && !chip.isChecked()) {
                return false;
            }
        }
        return true;
    }

    private void setupDateRange(FragmentFilterDialogBinding layout) {
        // Interval is last 7 days.
        LocalDateTime initialToDate = LocalDate.now().atStartOfDay();
        LocalDateTime initialFromDate = initialToDate.minusDays(6);

        dateRangePicker = MaterialDatePicker.Builder
                .dateRangePicker()
                .setSelection(new Pair<>(
                        initialFromDate.toInstant(ZoneOffset.UTC).toEpochMilli(),
                        initialToDate.toInstant(ZoneOffset.UTC).toEpochMilli()))
                .build();

        layout.filterDateEditTextFrom.setText(StringUtils.formatLocalDateTime(initialFromDate));
        layout.filterDateEditTextTo.setText(StringUtils.formatLocalDateTime(initialToDate));

        dateRangePicker.addOnPositiveButtonClickListener(selection -> {
            Pair<LocalDateTime, LocalDateTime> range = to(dateRangePicker);

            layout.filterDateEditTextFrom.setText(StringUtils.formatLocalDateTime(range.first));
            layout.filterDateEditTextTo.setText(StringUtils.formatLocalDateTime(range.second));
            layout.filterDateCustom.setChecked(true);
        });

        View.OnClickListener openDatePicker = v -> dateRangePicker.show(getChildFragmentManager(), "DATE_PICKER");
        layout.filterDateEditTextFrom.setOnClickListener(openDatePicker);
        layout.filterDateEditTextTo.setOnClickListener(openDatePicker);

        layout.filterDatePresets.setOnCheckedStateChangeListener((group, checkedIds) ->
                layout.filterDateFields.setVisibility(checkedIds.contains(R.id.filter_date_custom) ? View.VISIBLE : View.GONE));
    }

    @NonNull
    private Pair<LocalDateTime, LocalDateTime> selectedDateRange(FragmentFilterDialogBinding layout) {
        int checkedId = layout.filterDatePresets.getCheckedChipId();
        LocalDate today = LocalDate.now();
        LocalDateTime endOfToday = today.plusDays(1).atStartOfDay();

        if (checkedId == R.id.filter_date_any_time) {
            return new Pair<>(ANY_TIME_START, endOfToday);
        }
        if (checkedId == R.id.filter_date_this_month) {
            return new Pair<>(today.withDayOfMonth(1).atStartOfDay(), endOfToday);
        }
        if (checkedId == R.id.filter_date_this_year) {
            return new Pair<>(today.withDayOfYear(1).atStartOfDay(), endOfToday);
        }
        return to(dateRangePicker);
    }

    private void clearFilters(FragmentFilterDialogBinding layout) {
        for (int i = 0; i < layout.filterItems.getChildCount(); i++) {
            View child = layout.filterItems.getChildAt(i);
            if (child instanceof Chip chip) {
                chip.setChecked(true);
            }
        }
        // Programmatic setChecked does not fire the click listeners that sync FilterItem.
        filterItems.forEach(item -> item.isChecked = true);

        layout.filterDatePresets.check(R.id.filter_date_any_time);
    }

    private static Pair<LocalDateTime, LocalDateTime> to(MaterialDatePicker<Pair<Long, Long>> dateRangePicker) {
        Pair<Long, Long> selection = dateRangePicker.getSelection();

        return new Pair<>(
                LocalDateTime.ofInstant(Instant.ofEpochMilli(selection.first), TimeZone.getDefault().toZoneId()),
                LocalDateTime.ofInstant(Instant.ofEpochMilli(selection.second), TimeZone.getDefault().toZoneId())
        );
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        try {
            filterDialogListener = (FilterDialogListener) context;
        } catch (ClassCastException e) {
            throw new ClassCastException(context + " must implement " + FilterDialogListener.class.getSimpleName());
        }
    }

    public interface FilterDialogListener {
        void onFilterDone(ArrayList<FilterItem> filters, LocalDateTime from, LocalDateTime to);
    }

    public static class FilterItem implements Parcelable {
        public final String id;
        public final String value;
        public boolean isChecked;

        public FilterItem(String id, String value, boolean isChecked) {
            this.id = id;
            this.value = value;
            this.isChecked = isChecked;
        }

        protected FilterItem(Parcel in) {
            id = in.readString();
            value = in.readString();
            isChecked = in.readByte() != 0;
        }

        public static final Creator<FilterItem> CREATOR = new Creator<>() {
            @Override
            public FilterItem createFromParcel(Parcel in) {
                return new FilterItem(in);
            }

            @Override
            public FilterItem[] newArray(int size) {
                return new FilterItem[size];
            }
        };

        @Override
        public int describeContents() {
            return 0;
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            dest.writeString(id);
            dest.writeString(value);
            dest.writeByte((byte) (isChecked ? 1 : 0));
        }
    }
}
