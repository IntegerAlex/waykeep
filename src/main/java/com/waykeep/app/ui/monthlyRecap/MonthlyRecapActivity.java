package com.waykeep.app.ui.monthlyRecap;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.Pair;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.waykeep.app.AbstractActivity;
import com.waykeep.app.R;
import com.waykeep.app.TrackRecordedActivity;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.models.AltitudeGainLoss;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.databinding.ActivityMonthlyRecapBinding;
import com.waykeep.app.databinding.MonthlyCalendarCellBinding;
import com.waykeep.app.databinding.MonthlyDaySheetBinding;
import com.waykeep.app.databinding.MonthlyDaySheetTrackBinding;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.share.ShareImageStore;
import com.waykeep.app.share.ShareUtils;
import com.waykeep.app.share.TrackShareImageGenerator;
import com.waykeep.app.ui.trackmap.TrackThumbnailLoader;
import com.waykeep.app.util.AltitudeGainLossSourceLabels;
import com.waykeep.app.util.IntentUtils;
import com.waykeep.app.util.StringUtils;
import com.waykeep.app.util.TrackNameUtils;

/**
 * Month-in-sport view (concept A): the month's distance leads, the heat calendar is its evidence,
 * the supporting numbers stay quiet below it, and one share action closes the page.
 * All data comes from {@link ContentProviderUtils#getTracks()} filtered in memory.
 */
public class MonthlyRecapActivity extends AbstractActivity {

    private static final int SHARE_WIDTH_PX = 1080;
    private static final int SHARE_HEIGHT_PX = 1350;
    private static final DateTimeFormatter TIME_OF_DAY = DateTimeFormatter.ofPattern("HH:mm");

    private ActivityMonthlyRecapBinding viewBinding;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TrackThumbnailLoader thumbnailLoader;

    private YearMonth month = YearMonth.now();
    private List<Track> monthTracks = List.of();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        thumbnailLoader = new TrackThumbnailLoader(this);
        viewBinding.monthlyCalendar.setLayoutManager(new GridLayoutManager(this, 7));
        buildWeekdayHeader();
        viewBinding.monthlyPrev.setOnClickListener(v -> {
            month = month.minusMonths(1);
            loadMonth();
        });
        viewBinding.monthlyNext.setOnClickListener(v -> {
            month = month.plusMonths(1);
            loadMonth();
        });
        viewBinding.monthlyShare.setOnClickListener(v -> shareRecap());
        loadMonth();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        thumbnailLoader = null;
        viewBinding = null;
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = ActivityMonthlyRecapBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    /**
     * The grid is Monday-first like the rest of the recap; the labels come from the device
     * locale so a translated build does not show English initials.
     */
    private void buildWeekdayHeader() {
        LinearLayout header = viewBinding.monthlyWeekdays;
        header.removeAllViews();
        Locale locale = Locale.getDefault();
        for (int day = 1; day <= 7; day++) {
            TextView label = new TextView(this);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            label.setGravity(android.view.Gravity.CENTER);
            label.setTextAppearance(R.style.TextAppearance_OpenTracks_RecapWeekday);
            label.setText(DayOfWeek.of(day).getDisplayName(TextStyle.NARROW, locale));
            header.addView(label);
        }
    }

    private void loadMonth() {
        YearMonth selected = month;
        viewBinding.monthlyTitle.setText(monthTitle(selected));
        executor.execute(() -> {
            List<Track> tracks;
            try {
                tracks = tracksInMonth(new ContentProviderUtils(this).getTracks(), selected);
            } catch (RuntimeException e) {
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || viewBinding == null || !selected.equals(month)) {
                    return;
                }
                monthTracks = tracks;
                renderMonth(selected, tracks);
            });
        });
    }

    private void renderMonth(YearMonth selected, List<Track> tracks) {
        viewBinding.monthlyTitle.setText(monthTitle(selected));
        UnitSystem unitSystem = PreferencesUtils.getUnitSystem();
        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(unitSystem)
                .setDecimalPlaces(1)
                .build(this);

        Distance distance = Distance.ZERO;
        long movingSeconds = 0;
        double gain = 0;
        boolean hasGain = false;
        Map<Integer, Distance> distanceByDay = new HashMap<>();
        for (Track track : tracks) {
            Distance trackDistance = track.statistics().totalDistance();
            distance = distance.plus(trackDistance);
            movingSeconds += track.statistics().movingDuration().getSeconds();
            distanceByDay.merge(track.startTime().getDayOfMonth(), trackDistance, Distance::plus);
            if (track.statistics().altitudeGainLoss() != null) {
                gain += track.statistics().altitudeGainLoss().gain_m();
                hasGain = true;
            }
        }

        Pair<String, String> distanceParts = formatter.getDistanceParts(distance);
        viewBinding.monthlyDistance.setText(distanceParts.first);
        viewBinding.monthlyDistanceUnit.setText(distanceParts.second);

        List<String> meta = new ArrayList<>();
        meta.add(getResources().getQuantityString(
                R.plurals.monthly_recap_activity_count, tracks.size(), tracks.size()));
        meta.add(getString(R.string.monthly_recap_meta_moving,
                StringUtils.formatElapsedTime(Duration.ofSeconds(movingSeconds))));
        if (hasGain) {
            meta.add(getString(R.string.monthly_recap_meta_up,
                    StringUtils.formatAltitude(this, (float) gain, unitSystem)));
        }
        viewBinding.monthlyMeta.setText(TextUtils.join(" · ", meta));

        renderGoal(selected, distance, formatter);

        viewBinding.monthlyActivities.setText(String.valueOf(tracks.size()));
        viewBinding.monthlyTime.setText(StringUtils.formatElapsedTime(Duration.ofSeconds(movingSeconds)));
        if (hasGain) {
            Pair<String, String> gainParts = StringUtils.getAltitudeParts(this, (float) gain, unitSystem);
            viewBinding.monthlyElevation.setText(getString(R.string.altitude_with_unit, gainParts.first, gainParts.second));
            AltitudeGainLoss.Source source = altitudeSource(tracks);
            if (source == AltitudeGainLoss.Source.UNKNOWN) {
                viewBinding.monthlyElevationLabel.setText(R.string.stats_altitude);
            } else {
                viewBinding.monthlyElevationLabel.setText(getString(R.string.monthly_recap_elevation_label,
                        AltitudeGainLossSourceLabels.text(this, source)));
            }
        } else {
            viewBinding.monthlyElevation.setText(R.string.monthly_recap_value_none);
            viewBinding.monthlyElevationLabel.setText(R.string.stats_altitude);
        }

        Distance best = Distance.ZERO;
        int bestDay = 0;
        for (Map.Entry<Integer, Distance> entry : distanceByDay.entrySet()) {
            if (entry.getValue().greaterThan(best)) {
                best = entry.getValue();
                bestDay = entry.getKey();
            }
        }
        if (bestDay > 0) {
            viewBinding.monthlyBestDay.setText(formatter.formatDistance(best));
            String weekday = selected.atDay(bestDay).getDayOfWeek()
                    .getDisplayName(TextStyle.SHORT, Locale.getDefault());
            viewBinding.monthlyBestDayLabel.setText(getString(R.string.monthly_recap_best_day,
                    weekday + " " + bestDay));
        } else {
            viewBinding.monthlyBestDay.setText(R.string.monthly_recap_value_none);
            viewBinding.monthlyBestDayLabel.setText(R.string.monthly_recap_best_day_none);
        }

        viewBinding.monthlyCalendar.setAdapter(new CalendarAdapter(selected, tracks, formatter, this::openDay));

        boolean empty = tracks.isEmpty();
        if (empty) {
            viewBinding.monthlyEmpty.setText(month.isAfter(YearMonth.now())
                    ? R.string.monthly_recap_not_started : R.string.monthly_recap_empty);
        }
        viewBinding.monthlyEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        viewBinding.monthlyShare.setEnabled(!empty);
    }

    /**
     * The app's goal is a rolling seven-day distance, so the month target is that pace held for
     * the month's length. When the goal is off, the whole block stays out of the way.
     */
    private void renderGoal(YearMonth selected, Distance distance, DistanceFormatter formatter) {
        double weeklyM = PreferencesUtils.getWeeklyGoalDistance().toM();
        if (weeklyM <= 0) {
            viewBinding.monthlyGoalBlock.setVisibility(View.GONE);
            return;
        }
        viewBinding.monthlyGoalBlock.setVisibility(View.VISIBLE);
        double monthGoalM = weeklyM * selected.lengthOfMonth() / 7.0;
        int percent = (int) Math.round(100.0 * distance.toM() / monthGoalM);
        viewBinding.monthlyGoalPercent.setText(getString(R.string.monthly_recap_goal_percent, percent));
        viewBinding.monthlyGoalText.setText(getString(R.string.monthly_recap_goal_of,
                formatter.formatDistance(Distance.of(monthGoalM))));
        viewBinding.monthlyGoalBar.setProgress(Math.min(100, percent));

        YearMonth now = YearMonth.now();
        int daysIn = selected.equals(now)
                ? LocalDate.now().getDayOfMonth()
                : selected.isBefore(now) ? selected.lengthOfMonth() : 0;
        viewBinding.monthlyGoalDays.setText(getResources().getQuantityString(
                R.plurals.monthly_recap_days_in, daysIn, daysIn));
    }

    private void shareRecap() {
        if (monthTracks.isEmpty() || viewBinding == null) {
            return;
        }
        List<Track> tracks = new ArrayList<>(monthTracks);
        YearMonth selected = month;
        viewBinding.monthlyProgress.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            Bitmap bitmap;
            try {
                bitmap = MonthlyRecapShareImage.render(this, selected, tracks,
                        TrackShareImageGenerator.loadBackground(this), SHARE_WIDTH_PX, SHARE_HEIGHT_PX);
            } catch (RuntimeException e) {
                reportShareError();
                return;
            }
            File file = ShareImageStore.save(this, bitmap, "share-monthly-" + selected);
            bitmap.recycle();
            if (file == null) {
                reportShareError();
                return;
            }
            Uri uri = ShareImageStore.uri(this, file);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || viewBinding == null) {
                    return;
                }
                viewBinding.monthlyProgress.setVisibility(View.GONE);
                startActivity(ShareUtils.newShareImageChooser(uri,
                        getString(R.string.share_image_subject),
                        getString(R.string.monthly_recap_share_body, monthTitle(selected))));
            });
        });
    }

    private void reportShareError() {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed() && viewBinding != null) {
                viewBinding.monthlyProgress.setVisibility(View.GONE);
                // Step 4 triage: persistent Snackbar while the user stays on this screen.
                Snackbar.make(viewBinding.getRoot(), R.string.share_image_error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private static AltitudeGainLoss.Source altitudeSource(List<Track> tracks) {
        AltitudeGainLoss.Source source = null;
        for (Track track : tracks) {
            if (track.statistics().altitudeGainLoss() != null) {
                AltitudeGainLoss.Source next = track.statistics().altitudeGainLoss().source();
                source = source == null ? next : source.merge(next);
            }
        }
        return source == null ? AltitudeGainLoss.Source.UNKNOWN : source;
    }

    private static List<Track> tracksInMonth(@NonNull List<Track> tracks, @NonNull YearMonth month) {
        List<Track> result = new ArrayList<>();
        for (Track track : tracks) {
            if (YearMonth.from(track.startTime().toLocalDate()).equals(month)) {
                result.add(track);
            }
        }
        return result;
    }

    private static String monthTitle(YearMonth month) {
        return month.format(DateTimeFormatter.ofPattern("MMMM yyyy"));
    }

    private static long millis(LocalDate date) {
        return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** A day with tracks opens the day sheet; the sheet carries every track that day. */
    private void openDay(int day, List<Track> tracks) {
        if (tracks.isEmpty() || isFinishing() || isDestroyed() || viewBinding == null) {
            return;
        }
        LocalDate date = month.atDay(day);
        UnitSystem unitSystem = PreferencesUtils.getUnitSystem();
        DistanceFormatter formatter = DistanceFormatter.Builder()
                .setUnit(unitSystem)
                .setDecimalPlaces(1)
                .build(this);

        BottomSheetDialog dialog = new BottomSheetDialog(this);
        MonthlyDaySheetBinding sheet = MonthlyDaySheetBinding.inflate(getLayoutInflater());
        dialog.setContentView(sheet.getRoot());

        sheet.sheetDayTitle.setText(DateUtils.formatDateTime(this, millis(date),
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY));

        Distance total = Distance.ZERO;
        long movingSeconds = 0;
        for (Track track : tracks) {
            total = total.plus(track.statistics().totalDistance());
            movingSeconds += track.statistics().movingDuration().getSeconds();
        }
        List<String> meta = new ArrayList<>();
        meta.add(getResources().getQuantityString(
                R.plurals.monthly_recap_activity_count, tracks.size(), tracks.size()));
        meta.add(formatter.formatDistance(total));
        meta.add(StringUtils.formatElapsedTime(Duration.ofSeconds(movingSeconds)));
        sheet.sheetDayMeta.setText(TextUtils.join(" · ", meta));

        int thumbSize = getResources().getDimensionPixelSize(R.dimen.recap_sheet_thumb);
        for (Track track : tracks) {
            MonthlyDaySheetTrackBinding row = MonthlyDaySheetTrackBinding.inflate(
                    getLayoutInflater(), sheet.sheetTracks, false);
            OffsetDateTime start = track.startTime();
            row.sheetTrackName.setText(TrackNameUtils.isAutoGeneratedName(track.name(), start)
                    ? TrackNameUtils.formatListDate(start) : track.name());
            row.sheetTrackMeta.setText(getString(R.string.monthly_recap_day_detail,
                    start.format(TIME_OF_DAY),
                    StringUtils.formatElapsedTime(track.statistics().movingDuration())));
            row.sheetTrackDistance.setText(formatter.formatDistance(track.statistics().totalDistance()));
            row.getRoot().setOnClickListener(v -> {
                dialog.dismiss();
                openTrack(track);
            });
            if (thumbnailLoader != null) {
                thumbnailLoader.load(track.id(), thumbSize, thumbSize, bitmap -> {
                    if (bitmap != null) {
                        row.sheetTrackThumb.setImageBitmap(bitmap);
                    }
                });
            }
            sheet.sheetTracks.addView(row.getRoot());
        }

        if (tracks.size() == 1) {
            sheet.sheetOpen.setOnClickListener(v -> {
                dialog.dismiss();
                openTrack(tracks.get(0));
            });
        } else {
            sheet.sheetOpen.setVisibility(View.GONE);
        }
        sheet.sheetClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void openTrack(Track track) {
        startActivity(IntentUtils.newIntent(this, TrackRecordedActivity.class)
                .putExtra(TrackRecordedActivity.EXTRA_TRACK_ID, track.id()));
    }

    private interface DayClick {
        void onDayClick(int day, List<Track> tracks);
    }

    private static final class DayCell {
        final LocalDate date;
        final boolean inMonth;
        final boolean today;
        final boolean future;
        final List<Track> tracks;
        final Distance distance;
        final int level;
        final float fraction;

        DayCell(LocalDate date, boolean inMonth, boolean today, boolean future,
                List<Track> tracks, Distance distance, int level, float fraction) {
            this.date = date;
            this.inMonth = inMonth;
            this.today = today;
            this.future = future;
            this.tracks = tracks;
            this.distance = distance;
            this.level = level;
            this.fraction = fraction;
        }

        boolean active() {
            return distance != null && distance.toM() > 0;
        }
    }

    private static final class CalendarAdapter extends RecyclerView.Adapter<CalendarAdapter.ViewHolder> {
        private final List<DayCell> days = new ArrayList<>();
        private final DistanceFormatter formatter;
        private final DayClick dayClick;

        CalendarAdapter(YearMonth month, List<Track> tracks, DistanceFormatter formatter, DayClick dayClick) {
            this.formatter = formatter;
            this.dayClick = dayClick;

            Map<Integer, List<Track>> tracksByDay = new HashMap<>();
            for (Track track : tracks) {
                tracksByDay.computeIfAbsent(track.startTime().getDayOfMonth(), day -> new ArrayList<>()).add(track);
            }
            Map<Integer, Distance> distanceByDay = new HashMap<>();
            double maxDayM = 0;
            for (Map.Entry<Integer, List<Track>> entry : tracksByDay.entrySet()) {
                Distance total = Distance.ZERO;
                for (Track track : entry.getValue()) {
                    total = total.plus(track.statistics().totalDistance());
                }
                distanceByDay.put(entry.getKey(), total);
                maxDayM = Math.max(maxDayM, total.toM());
            }

            LocalDate today = LocalDate.now();
            LocalDate first = month.atDay(1);
            LocalDate gridStart = first.minusDays(first.getDayOfWeek().getValue() - 1L);
            int inMonthCount = month.lengthOfMonth();
            int cellCount = (int) (first.getDayOfWeek().getValue() - 1L) + inMonthCount;
            int trailing = (7 - cellCount % 7) % 7;
            for (int i = 0; i < cellCount + trailing; i++) {
                LocalDate date = gridStart.plusDays(i);
                boolean inMonth = YearMonth.from(date).equals(month);
                List<Track> dayTracks = inMonth ? tracksByDay.get(date.getDayOfMonth()) : null;
                Distance dayDistance = inMonth ? distanceByDay.get(date.getDayOfMonth()) : null;
                int level = dayDistance == null ? 0 : heatLevel(dayDistance.toM(), maxDayM);
                float fraction = dayDistance == null || maxDayM <= 0
                        ? 0f : (float) (dayDistance.toM() / maxDayM);
                days.add(new DayCell(date, inMonth, inMonth && date.equals(today),
                        date.isAfter(today), dayTracks, dayDistance, level, fraction));
            }
        }

        private static int heatLevel(double dayM, double maxM) {
            if (dayM <= 0 || maxM <= 0) {
                return 0;
            }
            double ratio = dayM / maxM;
            if (ratio <= 0.25) {
                return 1;
            }
            if (ratio <= 0.5) {
                return 2;
            }
            return ratio <= 0.75 ? 3 : 4;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(MonthlyCalendarCellBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            holder.bind(days.get(position), formatter, dayClick);
        }

        @Override
        public int getItemCount() {
            return days.size();
        }

        private static void setWeight(View view, float weight) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
            params.weight = weight;
            view.setLayoutParams(params);
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            private final MonthlyCalendarCellBinding binding;
            private final int todayRingPx;

            ViewHolder(MonthlyCalendarCellBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
                todayRingPx = binding.getRoot().getResources().getDimensionPixelSize(R.dimen.recap_today_ring);
            }

            void bind(DayCell cell, DistanceFormatter formatter, DayClick dayClick) {
                MaterialCardView root = binding.getRoot();
                Context context = root.getContext();
                binding.calendarDay.setText(String.valueOf(cell.date.getDayOfMonth()));

                int background;
                int textColor;
                float alpha = 1f;
                if (!cell.inMonth) {
                    background = Color.TRANSPARENT;
                    textColor = ContextCompat.getColor(context, R.color.track_ink_muted);
                    alpha = 0.45f;
                } else if (cell.future) {
                    background = Color.TRANSPARENT;
                    textColor = ContextCompat.getColor(context, R.color.track_ink_muted);
                    alpha = 0.55f;
                } else if (cell.active()) {
                    background = ContextCompat.getColor(context, heatColor(cell.level));
                    textColor = ContextCompat.getColor(context, cell.level >= 4
                            ? R.color.recap_heat_text_strong : R.color.recap_heat_text);
                } else {
                    background = ContextCompat.getColor(context, R.color.recap_cell_rest);
                    textColor = ContextCompat.getColor(context, R.color.track_ink_muted);
                }

                if (cell.today) {
                    root.setStrokeWidth(todayRingPx);
                    root.setStrokeColor(ContextCompat.getColor(context, R.color.track_ink));
                    if (!cell.active()) {
                        textColor = ContextCompat.getColor(context, R.color.track_ink);
                    }
                } else {
                    root.setStrokeWidth(0);
                }

                root.setCardBackgroundColor(background);
                binding.calendarDay.setTextColor(textColor);
                binding.calendarDay.setAlpha(alpha);

                if (cell.active()) {
                    binding.calendarDayBarRow.setVisibility(View.VISIBLE);
                    setWeight(binding.calendarDayBar, Math.max(0.05f, cell.fraction));
                    setWeight(binding.calendarDayBarRest, Math.max(0.05f, 1 - cell.fraction));
                    binding.calendarDayBar.setBackgroundTintList(ColorStateList.valueOf(textColor));
                } else {
                    binding.calendarDayBarRow.setVisibility(View.GONE);
                }
                boolean clickable = cell.inMonth && !cell.future && cell.tracks != null && !cell.tracks.isEmpty();
                root.setClickable(clickable);
                root.setFocusable(clickable);
                root.setOnClickListener(clickable
                        ? v -> dayClick.onDayClick(cell.date.getDayOfMonth(), cell.tracks) : null);

                if (!cell.inMonth) {
                    root.setContentDescription(null);
                } else {
                    String date = DateUtils.formatDateTime(context, millis(cell.date),
                            DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY);
                    String summary = cell.future
                            ? context.getString(R.string.monthly_recap_cell_future)
                            : cell.active()
                                    ? formatter.formatDistance(cell.distance)
                                    : context.getString(R.string.monthly_recap_cell_rest);
                    root.setContentDescription(context.getString(
                            R.string.monthly_recap_cell_description, date, summary));
                }
            }

            private static int heatColor(int level) {
                return switch (level) {
                    case 1 -> R.color.recap_heat_1;
                    case 2 -> R.color.recap_heat_2;
                    case 3 -> R.color.recap_heat_3;
                    default -> R.color.recap_heat_4;
                };
            }
        }
    }
}
