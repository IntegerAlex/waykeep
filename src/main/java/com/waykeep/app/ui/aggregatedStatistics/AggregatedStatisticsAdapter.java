package com.waykeep.app.ui.aggregatedStatistics;

import android.content.Context;
import android.util.Pair;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.waykeep.app.R;
import com.waykeep.app.data.AggregatedStatistic;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.SpeedFormatter;
import com.waykeep.app.databinding.AggregatedStatsListItemBinding;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.util.AltitudeGainLossSourceLabels;
import com.waykeep.app.util.StringUtils;

public class AggregatedStatisticsAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private List<AggregatedStatistic> aggregatedStatistics;
    private final Context context;
    /** Which activity sections have their reference metrics open. */
    private final Set<Integer> expandedPositions = new HashSet<>();

    public AggregatedStatisticsAdapter(Context context, @NonNull List<AggregatedStatistic> aggregatedStatistics) {
        this.context = context;
        this.aggregatedStatistics = aggregatedStatistics;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AggregatedStatsListItemBinding.inflate(LayoutInflater.from(parent.getContext())));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ViewHolder viewHolder = (ViewHolder) holder;

        AggregatedStatistic aggregatedStatistic = aggregatedStatistics.get(position);

        String type = aggregatedStatistic.activityTypeLocalized();
        if (ActivityType.findByLocalizedString(context, type).isShowSpeedPreferred()) {
            viewHolder.setSpeed(aggregatedStatistic);
        } else {
            viewHolder.setPace(aggregatedStatistic);
        }

        boolean expanded = expandedPositions.contains(position);
        viewHolder.bindExpansion(expanded, v -> {
            if (!expandedPositions.remove(position)) {
                expandedPositions.add(position);
            }
            notifyItemChanged(position);
        });
    }

    @Override
    public int getItemCount() {
        return aggregatedStatistics.size();
    }

    public void swapData(List<AggregatedStatistic> aggregatedStatistics) {
        this.aggregatedStatistics = aggregatedStatistics;
        expandedPositions.clear();
        this.notifyDataSetChanged();
    }

    public List<String> getCategories() {
        return aggregatedStatistics.stream()
                .map(AggregatedStatistic::activityTypeLocalized)
                .toList();
    }

    private class ViewHolder extends RecyclerView.ViewHolder {
        private final AggregatedStatsListItemBinding viewBinding;
        private UnitSystem unitSystem = UnitSystem.defaultUnitSystem();
        private boolean reportSpeed;

        public ViewHolder(AggregatedStatsListItemBinding viewBinding) {
            super(viewBinding.getRoot());
            this.viewBinding = viewBinding;
        }

        /** Reference metrics stay folded away until the runner asks for them. */
        void bindExpansion(boolean expanded, View.OnClickListener onMore) {
            viewBinding.aggregatedStatsMoreGroup.setVisibility(expanded ? View.VISIBLE : View.GONE);
            viewBinding.aggregatedStatsMore.setText(expanded ? R.string.stats_less : R.string.stats_more);
            viewBinding.aggregatedStatsMore.setOnClickListener(onMore);
        }

        public void setSpeed(AggregatedStatistic aggregatedStatistic) {
            setCommonValues(aggregatedStatistic);

            SpeedFormatter formatter = SpeedFormatter.Builder().setUnit(unitSystem).setReportSpeedOrPace(reportSpeed).build(context);
            {
                Pair<String, String> parts = formatter.getSpeedParts(aggregatedStatistic.getAverageMovingSpeed());
                viewBinding.aggregatedStatsAvgRate.setText(parts.first);
                viewBinding.aggregatedStatsAvgRateUnit.setText(parts.second);
                viewBinding.aggregatedStatsAvgRateLabel.setText(context.getString(R.string.stats_average_moving_speed));
            }

            {
                Pair<String, String> parts = formatter.getSpeedParts(aggregatedStatistic.maxSpeed());
                viewBinding.aggregatedStatsMaxRate.setText(parts.first);
                viewBinding.aggregatedStatsMaxRateUnit.setText(parts.second);
                viewBinding.aggregatedStatsMaxRateLabel.setText(context.getString(R.string.stats_max_speed));
            }
        }

        public void setPace(AggregatedStatistic aggregatedStatistic) {
            setCommonValues(aggregatedStatistic);

            SpeedFormatter formatter = SpeedFormatter.Builder().setUnit(unitSystem).setReportSpeedOrPace(reportSpeed).build(context);
            {
                Pair<String, String> parts = formatter.getSpeedParts(aggregatedStatistic.getAverageMovingSpeed());
                viewBinding.aggregatedStatsAvgRate.setText(parts.first);
                viewBinding.aggregatedStatsAvgRateUnit.setText(parts.second);
                viewBinding.aggregatedStatsAvgRateLabel.setText(context.getString(R.string.stats_average_moving_pace));
            }

            {
                Pair<String, String> parts = formatter.getSpeedParts(aggregatedStatistic.maxSpeed());
                viewBinding.aggregatedStatsMaxRate.setText(parts.first);
                viewBinding.aggregatedStatsMaxRateUnit.setText(parts.second);
                viewBinding.aggregatedStatsMaxRateLabel.setText(R.string.stats_fastest_pace);
            }
        }

        //TODO Check preference handling.
        private void setCommonValues(AggregatedStatistic aggregatedStatistic) {
            String activityType = aggregatedStatistic.activityTypeLocalized();

            reportSpeed = PreferencesUtils.isReportSpeed(activityType);
            unitSystem = PreferencesUtils.getUnitSystem();

            viewBinding.activityIcon.setImageResource(getIcon(aggregatedStatistic));
            viewBinding.aggregatedStatsTypeLabel.setText(activityType);
            viewBinding.aggregatedStatsNumTracks.setText(StringUtils.valueInParentheses(String.valueOf(aggregatedStatistic.countTracks())));

            Pair<String, String> parts = DistanceFormatter.Builder()
                    .setUnit(unitSystem)
                    .build(context).getDistanceParts(aggregatedStatistic.totalDistance());
            viewBinding.aggregatedStatsDistance.setText(parts.first);
            viewBinding.aggregatedStatsDistanceUnit.setText(parts.second);

            viewBinding.aggregatedStatsTime.setText(StringUtils.formatElapsedTime(aggregatedStatistic.totalMovingTime()));

            Pair<String, String> gainParts = StringUtils.getAltitudeParts(context, aggregatedStatistic.altitudeGain_m(), unitSystem);
            viewBinding.aggregatedStatsElevation.setText(gainParts.first);
            viewBinding.aggregatedStatsElevationUnit.setText(gainParts.second);
            viewBinding.aggregatedStatsElevationLabel.setText(R.string.stats_gain);
            viewBinding.aggregatedStatsElevationSource.setText(AltitudeGainLossSourceLabels.text(
                    context, aggregatedStatistic.altitudeGainLossSource()));
        }

        private int getIcon(AggregatedStatistic aggregatedStatistic) {
            String localizedActivityType = aggregatedStatistic.activityTypeLocalized();
            return ActivityType.findByLocalizedString(context, localizedActivityType)
                    .getIconDrawableId();
        }
    }
}
