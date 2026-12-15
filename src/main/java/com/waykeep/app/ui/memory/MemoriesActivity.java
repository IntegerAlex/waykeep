package com.waykeep.app.ui.memory;

import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.waykeep.app.R;
import com.waykeep.app.TrackRecordedActivity;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.RunMemoryStore;
import com.waykeep.app.data.TrackListIterator;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.data.models.RunMemory;
import com.waykeep.app.databinding.ActivityMemoriesBinding;
import com.waykeep.app.databinding.MemoryItemBinding;
import com.waykeep.app.databinding.MemoryMonthHeaderBinding;
import com.waykeep.app.settings.PreferencesUtils;
import com.waykeep.app.ui.trackmap.TrackThumbnailLoader;
import com.waykeep.app.util.FileUtils;
import com.waykeep.app.util.IntentUtils;

/**
 * Private timeline of how runs felt: route, mood badge and an optional photo,
 * newest first and grouped by month. Tapping a memory opens the track.
 */
public class MemoriesActivity extends AppCompatActivity {

    private ActivityMemoriesBinding viewBinding;
    private TrackThumbnailLoader thumbnailLoader;

    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewBinding = ActivityMemoriesBinding.inflate(getLayoutInflater());
        setContentView(viewBinding.getRoot());

        thumbnailLoader = new TrackThumbnailLoader(this);

        viewBinding.memoriesToolbar.setNavigationOnClickListener(v -> finish());

        viewBinding.memoriesList.setLayoutManager(new LinearLayoutManager(this));
        loadMemories();
    }

    private void loadMemories() {
        RunMemoryStore memoryStore = new RunMemoryStore(this);
        memoryStore.pruneOrphans();
        Map<Long, RunMemory> memories = memoryStore.getAll();

        List<TrackListIterator.Item> tracks = new ArrayList<>();
        try (TrackListIterator iterator = new ContentProviderUtils(this).searchTracks(null)) {
            while (iterator.hasNext()) {
                tracks.add(iterator.next());
            }
        }

        List<TrackListIterator.Item> withMemories = new ArrayList<>(tracks.stream()
                .filter(item -> memories.containsKey(item.id().id()))
                .toList());
        Collections.reverse(withMemories); // newest first

        List<Row> rows = new ArrayList<>();
        String lastMonth = null;
        for (TrackListIterator.Item item : withMemories) {
            String month = monthLabel(item);
            if (!month.equals(lastMonth)) {
                rows.add(Row.header(month));
                lastMonth = month;
            }
            rows.add(Row.memory(item));
        }

        viewBinding.memoriesEmpty.setVisibility(withMemories.isEmpty() ? View.VISIBLE : View.GONE);
        viewBinding.memoriesList.setAdapter(new MemoriesAdapter(rows, memories));
    }

    private static String monthLabel(TrackListIterator.Item item) {
        ZonedDateTime time = item.startTime().atZone(item.zoneOffset());
        return time.getMonth().getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + time.getYear();
    }

    private static String dayLabel(TrackListIterator.Item item) {
        ZonedDateTime time = item.startTime().atZone(item.zoneOffset());
        return time.getDayOfMonth() + " "
                + time.getMonth().getDisplayName(TextStyle.SHORT, Locale.getDefault());
    }

    /** A list row: either a month header or one memory. */
    private record Row(int type, String header, TrackListIterator.Item item) {
        static final int TYPE_HEADER = 0;
        static final int TYPE_MEMORY = 1;

        static Row header(String label) {
            return new Row(TYPE_HEADER, label, null);
        }

        static Row memory(TrackListIterator.Item item) {
            return new Row(TYPE_MEMORY, null, item);
        }
    }

    private class MemoriesAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private final List<Row> rows;
        private final Map<Long, RunMemory> memories;

        MemoriesAdapter(List<Row> rows, Map<Long, RunMemory> memories) {
            this.rows = rows;
            this.memories = memories;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == Row.TYPE_HEADER) {
                return new MonthViewHolder(MemoryMonthHeaderBinding.inflate(inflater, parent, false));
            }
            return new MemoryViewHolder(MemoryItemBinding.inflate(inflater, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);
            if (holder instanceof MonthViewHolder monthHolder) {
                monthHolder.binding.memoryMonthTitle.setText(row.header());
                return;
            }

            TrackListIterator.Item item = row.item();
            RunMemory memory = memories.get(item.id().id());
            Context context = holder.itemView.getContext();
            MemoryItemBinding binding = ((MemoryViewHolder) holder).binding;

            binding.memoryItemName.setText(item.name());
            DistanceFormatter formatter = DistanceFormatter.Builder()
                    .setUnit(PreferencesUtils.getUnitSystem())
                    .build(context);
            binding.memoryItemDetail.setText(dayLabel(item) + " · "
                    + formatter.formatDistance(item.totalDistance()));

            binding.memoryItemMood.setImageResource(moodDrawable(memory != null ? memory.mood() : -1));

            List<String> photoNames = memory != null ? memory.photoNames() : List.of();
            File photo = photoNames.isEmpty() ? null
                    : new File(FileUtils.getPhotoDir(context, item.id()), photoNames.get(0));
            if (photo != null && photo.isFile()) {
                binding.memoryItemPhoto.setImageURI(Uri.fromFile(photo));
                binding.memoryItemPhoto.setVisibility(View.VISIBLE);
            } else {
                binding.memoryItemPhoto.setImageDrawable(null);
                binding.memoryItemPhoto.setVisibility(View.GONE);
            }

            int side = Math.round(56 * context.getResources().getDisplayMetrics().density);
            thumbnailLoader.load(item.id(), side, side, bitmap ->
                    binding.memoryItemRoute.setImageBitmap(bitmap));

            holder.itemView.setOnClickListener(v -> startActivity(
                    IntentUtils.newIntent(MemoriesActivity.this, TrackRecordedActivity.class)
                            .putExtra(TrackRecordedActivity.EXTRA_TRACK_ID, item.id())));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }

    private static int moodDrawable(int mood) {
        return switch (mood) {
            case 0 -> R.drawable.mood_rough_static;
            case 1 -> R.drawable.mood_meh_static;
            case 2 -> R.drawable.mood_okay_static;
            case 3 -> R.drawable.mood_good_static;
            case 4 -> R.drawable.mood_great_static;
            default -> R.drawable.mood_okay_static;
        };
    }

    private static class MonthViewHolder extends RecyclerView.ViewHolder {

        final MemoryMonthHeaderBinding binding;

        MonthViewHolder(@NonNull MemoryMonthHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    private static class MemoryViewHolder extends RecyclerView.ViewHolder {

        final MemoryItemBinding binding;

        MemoryViewHolder(@NonNull MemoryItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
