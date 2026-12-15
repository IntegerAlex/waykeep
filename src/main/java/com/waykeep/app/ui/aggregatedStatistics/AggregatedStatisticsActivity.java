package com.waykeep.app.ui.aggregatedStatistics;

import android.os.Bundle;
import android.util.Pair;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.waykeep.app.AbstractActivity;
import com.waykeep.app.R;
import com.waykeep.app.data.AggregatedStatistic;
import com.waykeep.app.data.TrackSelection;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.databinding.AggregatedStatsBinding;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.util.StringUtils;

public class AggregatedStatisticsActivity extends AbstractActivity implements FilterDialogFragment.FilterDialogListener {

    public static final String EXTRA_TRACK_IDS = "track_ids";

    static final String STATE_ARE_FILTERS_APPLIED = "areFiltersApplied";
    private static final String STATE_PERIOD_TITLE = "periodTitle";
    private static final String STATE_PERIOD_RANGE = "periodRange";
    private static final String STATE_PERIOD_BUTTON = "periodButton";

    private AggregatedStatsBinding viewBinding;

    private AggregatedStatisticsAdapter adapter;

    private AggregatedStatisticsModel viewModel;
    private TrackSelection selection = new TrackSelection();

    private boolean areFiltersApplied;
    private boolean syncingPeriodButtons;
    private MenuItem filterItem;
    private MenuItem clearFilterItem;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        areFiltersApplied = savedInstanceState != null && savedInstanceState.getBoolean(STATE_ARE_FILTERS_APPLIED);

        List<Track.Id> trackIds = getIntent().getParcelableArrayListExtra(EXTRA_TRACK_IDS);
        if (trackIds != null && !trackIds.isEmpty()) {
            trackIds.forEach(selection::addTrackId);
        }

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        adapter = new AggregatedStatisticsAdapter(this, null);
        viewBinding.aggregatedStatsList.setLayoutManager(layoutManager);
        viewBinding.aggregatedStatsList.setAdapter(adapter);

        viewModel = new ViewModelProvider(this).get(AggregatedStatisticsModel.class);
        viewModel.getAggregatedStats(selection).observe(this, aggregatedStatistics -> {
            adapter.swapData(aggregatedStatistics);
            showTotals(aggregatedStatistics);
            checkListEmpty();
        });

        setSupportActionBar(viewBinding.bottomAppBarLayout.bottomAppBar);

        if (savedInstanceState != null
                && savedInstanceState.getCharSequence(STATE_PERIOD_TITLE) != null) {
            showPeriod(savedInstanceState.getCharSequence(STATE_PERIOD_TITLE),
                    savedInstanceState.getCharSequence(STATE_PERIOD_RANGE));
        } else if (trackIds != null && !trackIds.isEmpty()) {
            showPeriod(R.string.aggregated_stats_period_selected);
            viewBinding.aggregatedStatsPeriodGroup.clearChecked();
        } else {
            showPeriod(R.string.aggregated_stats_period_all);
        }

        viewBinding.aggregatedStatsPeriodGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || syncingPeriodButtons) {
                return;
            }
            if (checkedId == R.id.aggregated_stats_period_all) {
                applyAllTimePeriod();
            } else if (checkedId == R.id.aggregated_stats_period_year) {
                applyPeriod(R.id.aggregated_statistics_period_year);
            } else if (checkedId == R.id.aggregated_stats_period_month) {
                applyPeriod(R.id.aggregated_statistics_period_month);
            }
        });
    }

    private void showTotals(@NonNull List<AggregatedStatistic> statistics) {
        Distance totalDistance = Distance.ZERO;
        long movingSeconds = 0;
        double elevationGain = 0;
        int activities = 0;
        for (AggregatedStatistic statistic : statistics) {
            totalDistance = totalDistance.plus(statistic.totalDistance());
            movingSeconds += statistic.totalMovingTime().getSeconds();
            elevationGain += statistic.altitudeGain_m();
            activities += statistic.countTracks();
        }

        UnitSystem unitSystem = PreferencesUtils.getUnitSystem();
        Pair<String, String> distanceParts = DistanceFormatter.Builder()
                .setDecimalPlaces(1)
                .setUnit(unitSystem)
                .build(this)
                .getDistanceParts(totalDistance);
        viewBinding.aggregatedStatsHeroDistance.setText(distanceParts.first);
        viewBinding.aggregatedStatsHeroUnit.setText(distanceParts.second);
        viewBinding.aggregatedStatsHeroMeta.setText(getString(R.string.aggregated_stats_hero_meta,
                activities,
                StringUtils.formatElapsedTime(Duration.ofSeconds(movingSeconds)),
                StringUtils.formatAltitude(this, (float) elevationGain, unitSystem)));
    }

    private void checkListEmpty() {
        boolean isEmpty = adapter.getItemCount() == 0;
        viewBinding.aggregatedStatsList.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        viewBinding.aggregatedStatsSectionLabel.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        viewBinding.aggregatedStatsEmptyContainer.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (isEmpty) {
            boolean isFiltered = !selection.isEmpty();
            viewBinding.aggregatedStatsEmptyView.setText(isFiltered
                    ? R.string.aggregated_stats_filter_no_results
                    : R.string.aggregated_stats_empty_message);
            viewBinding.aggregatedStatsEmptyHint.setVisibility(isFiltered ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ARE_FILTERS_APPLIED, areFiltersApplied);
        outState.putCharSequence(STATE_PERIOD_TITLE, viewBinding.aggregatedStatsPeriodTitle.getText());
        outState.putCharSequence(STATE_PERIOD_RANGE, viewBinding.aggregatedStatsPeriodRange.getText());
        outState.putInt(STATE_PERIOD_BUTTON, viewBinding.aggregatedStatsPeriodGroup.getCheckedButtonId());
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        // Re-applying a restored segment would reload a period the retained ViewModel already holds.
        syncingPeriodButtons = true;
        super.onRestoreInstanceState(savedInstanceState);
        int checkedButton = savedInstanceState.getInt(STATE_PERIOD_BUTTON, View.NO_ID);
        if (checkedButton == View.NO_ID) {
            viewBinding.aggregatedStatsPeriodGroup.clearChecked();
        } else {
            viewBinding.aggregatedStatsPeriodGroup.check(checkedButton);
        }
        syncingPeriodButtons = false;
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = AggregatedStatsBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.aggregated_statistics, menu);
        clearFilterItem = menu.findItem(R.id.aggregated_statistics_clear_filter);
        filterItem = menu.findItem(R.id.aggregated_statistics_filter);
        setMenuVisibility(areFiltersApplied);
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.aggregated_statistics_filter) {
            ArrayList<FilterDialogFragment.FilterItem> filterItems = new ArrayList<>();
            adapter.getCategories().forEach(activityType -> filterItems.add(new FilterDialogFragment.FilterItem(activityType, activityType, true)));
            FilterDialogFragment.showDialog(getSupportFragmentManager(), filterItems);
            return true;
        }

        if (item.getItemId() == R.id.aggregated_statistics_clear_filter) {
            setMenuVisibility(false);
            selection = new TrackSelection();
            showPeriod(R.string.aggregated_stats_period_all);
            checkPeriodButton(R.id.aggregated_stats_period_all);
            viewModel.clearSelection();
            return true;
        }

        int id = item.getItemId();
        if (id == R.id.aggregated_statistics_period_day
                || id == R.id.aggregated_statistics_period_week
                || id == R.id.aggregated_statistics_period_month
                || id == R.id.aggregated_statistics_period_year) {
            applyPeriod(id);
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    /**
     * #1872: one-tap day/week/month/year instead of picking dates in the filter dialog.
     */
    private void applyPeriod(int menuItemId) {
        LocalDate today = LocalDate.now();
        LocalDate from;
        int titleRes;
        if (menuItemId == R.id.aggregated_statistics_period_day) {
            from = today;
            titleRes = R.string.aggregated_stats_period_day;
        } else if (menuItemId == R.id.aggregated_statistics_period_week) {
            from = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
            titleRes = R.string.aggregated_stats_period_week;
        } else if (menuItemId == R.id.aggregated_statistics_period_month) {
            from = today.withDayOfMonth(1);
            titleRes = R.string.aggregated_stats_period_month;
        } else {
            from = today.withDayOfYear(1);
            titleRes = R.string.aggregated_stats_period_year;
        }

        selection.addDateRange(
                from.atStartOfDay(ZoneId.systemDefault()).toInstant(),
                Instant.now());
        setMenuVisibility(true);
        String title = periodTitle(today, menuItemId, Locale.getDefault());
        showPeriod(title != null ? title : getString(titleRes),
                StringUtils.formatDateRange(from, today, Locale.getDefault()));
        syncPeriodButton(menuItemId);
        viewModel.updateSelection(selection);
    }

    private void applyAllTimePeriod() {
        selection = new TrackSelection();
        setMenuVisibility(false);
        showPeriod(R.string.aggregated_stats_period_all);
        viewModel.updateSelection(selection);
    }

    /**
     * The segmented control only offers all time / this year / this month; day, week
     * and custom ranges clear it so it never claims a period it does not show.
     */
    private void syncPeriodButton(int menuItemId) {
        int buttonId = View.NO_ID;
        if (menuItemId == R.id.aggregated_statistics_period_month) {
            buttonId = R.id.aggregated_stats_period_month;
        } else if (menuItemId == R.id.aggregated_statistics_period_year) {
            buttonId = R.id.aggregated_stats_period_year;
        }
        checkPeriodButton(buttonId);
    }

    private void checkPeriodButton(int buttonId) {
        MaterialButtonToggleGroup group = viewBinding.aggregatedStatsPeriodGroup;
        if (group.getCheckedButtonId() == buttonId) {
            return;
        }
        syncingPeriodButtons = true;
        if (buttonId == View.NO_ID) {
            group.clearChecked();
        } else {
            group.check(buttonId);
        }
        syncingPeriodButtons = false;
    }

    /**
     * U8: only the month period needs a concrete month/year ("November 2026");
     * other periods keep their existing resource titles (null = use titleRes).
     */
    @Nullable
    static String periodTitle(LocalDate date, int menuItemId, Locale locale) {
        if (menuItemId == R.id.aggregated_statistics_period_month) {
            return DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(date);
        }
        return null;
    }

    private void showPeriod(@StringRes int titleRes) {
        showPeriod(getString(titleRes), null);
    }

    private void showPeriod(@StringRes int titleRes, @Nullable LocalDate from, @Nullable LocalDate to) {
        showPeriod(getString(titleRes), from == null || to == null
                ? null
                : StringUtils.formatDateRange(from, to, Locale.getDefault()));
    }

    private void showPeriod(@NonNull CharSequence title, @Nullable CharSequence range) {
        viewBinding.aggregatedStatsPeriodTitle.setText(title);
        boolean hasRange = range != null && range.length() > 0;
        viewBinding.aggregatedStatsPeriodRange.setText(hasRange ? range : null);
        viewBinding.aggregatedStatsPeriodRange.setVisibility(hasRange ? View.VISIBLE : View.GONE);
    }

    private void setMenuVisibility(boolean areFiltersApplied) {
        this.areFiltersApplied = areFiltersApplied;
        if (clearFilterItem != null && filterItem != null) {
            clearFilterItem.setVisible(this.areFiltersApplied);
            filterItem.setVisible(!this.areFiltersApplied);
        }
    }

    @Override
    public void onFilterDone(ArrayList<FilterDialogFragment.FilterItem> filterItems, LocalDateTime from, LocalDateTime to) {
        setMenuVisibility(true);
        showPeriod(R.string.aggregated_stats_period_custom, from.toLocalDate(), to.toLocalDate());
        checkPeriodButton(View.NO_ID);
        selection.addDateRange(from.atZone(ZoneId.systemDefault()).toInstant(), to.atZone(ZoneId.systemDefault()).toInstant());
        filterItems.stream().filter(fi -> fi.isChecked).forEach(fi -> selection.addActivityType(fi.value));
        viewModel.updateSelection(selection);
    }
}
