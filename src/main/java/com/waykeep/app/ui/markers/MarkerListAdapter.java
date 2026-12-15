package com.waykeep.app.ui.markers;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;
import android.util.SparseBooleanArray;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.recyclerview.widget.RecyclerView;

import java.io.IOException;
import java.io.InputStream;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import com.waykeep.app.R;
import com.waykeep.app.data.ContentProviderUtils;
import com.waykeep.app.data.MarkerIterator;
import com.waykeep.app.data.models.Marker;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.databinding.MarkerListItemBinding;
import com.waykeep.app.ui.util.ActivityUtils;
import com.waykeep.app.ui.util.ExecutorListViewService;
import com.waykeep.app.ui.util.ListItemUtils;
import com.waykeep.app.util.IntentUtils;

public class MarkerListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> implements ActionMode.Callback {

    private static final String TAG = MarkerListAdapter.class.getSimpleName();

    private final AppCompatActivity context;
    private final RecyclerView recyclerView;
    private final boolean showTrackName;
    private MarkerIterator markerIterator;
    private final SparseBooleanArray selection;
    private boolean selectionMode;
    private ActivityUtils.ContextualActionModeCallback actionModeCallback;
    private ActionMode actionMode;

    private final ExecutorListViewService<Marker.Id> executorService = new ExecutorListViewService<>(128);

    private final LruCache<Marker.Id, Bitmap> memoryCache;

    public MarkerListAdapter(AppCompatActivity context, RecyclerView recyclerView, MarkerIterator markerIterator, boolean showTrackName) {
        this.context = context;
        this.recyclerView = recyclerView;
        this.markerIterator = markerIterator;
        this.showTrackName = showTrackName;

        selection = new SparseBooleanArray();
        selectionMode = false;

        // Get max available VM memory, exceeding this amount will throw an OutOfMemory exception.
        final long usedMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        final int cacheSize = (int) (Runtime.getRuntime().maxMemory() - usedMemory) / 8;

        memoryCache = new LruCache<>(cacheSize) {
            @Override
            protected int sizeOf(Marker.Id key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    public void setActionModeCallback(ActivityUtils.ContextualActionModeCallback actionModeCallback) {
        this.actionModeCallback = actionModeCallback;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.marker_list_item, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ViewHolder viewHolder = (ViewHolder) holder;

        viewHolder.bind(markerIterator.get(position));
    }

    @Override
    public int getItemCount() {
        if (markerIterator == null) {
            return 0;
        }
        return markerIterator.getCount();
    }

    public void swapData(MarkerIterator markers) {
        this.markerIterator = markers;
        this.notifyDataSetChanged();
    }

    @Override
    public boolean onCreateActionMode(ActionMode actionMode, Menu menu) {
        actionMode.getMenuInflater().inflate(R.menu.list_context_menu, menu);
        return true;
    }

    @Override
    public boolean onPrepareActionMode(ActionMode actionMode, Menu menu) {
        selectionMode = true;
        actionModeCallback.onPrepare(menu, null, getCheckedIds(), true);
        return true;
    }

    @Override
    public boolean onActionItemClicked(ActionMode actionMode, MenuItem menuItem) {
        if (actionModeCallback.onClick(menuItem.getItemId(), null, getCheckedIds())) {
            actionMode.finish();
        }
        return true;
    }

    @Override
    public void onDestroyActionMode(ActionMode actionMode) {
        selectionMode = false;

        setAllSelected(false);

        actionModeCallback.onDestroy();
    }

    public void setAllSelected(boolean isSelected) {
        if (isSelected) {
            markerIterator.moveToFirst();
            while (markerIterator.hasNext()) {
                selection.put((int) markerIterator.get().id().id(), true);
                markerIterator.next();
            }
        } else {
            selection.clear();
        }

        for (int i = 0; i < recyclerView.getChildCount(); i++) {
            ViewHolder holder = (ViewHolder) recyclerView.getChildViewHolder(recyclerView.getChildAt(i));
            holder.setSelected(isSelected);
        }
    }

    private long[] getCheckedIds() {
        List<Long> ids = new ArrayList<>();

        for (int i = 0; i < selection.size(); i++) {
            if (selection.valueAt(i)) {
                ids.add((long) selection.keyAt(i));
            }
        }

        return ids.stream().mapToLong(i -> i).toArray();
    }

    public class ViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener {

        private final MarkerListItemBinding viewBinding;

        private Marker marker;

        public ViewHolder(@NonNull View view) {
            super(view);

            viewBinding = MarkerListItemBinding.bind(view);

            viewBinding.getRoot().setOnClickListener(this);
            viewBinding.getRoot().setOnLongClickListener(this);
        }

        public void bind(Marker marker) {
            this.marker = marker;

            boolean hasPhoto = marker.photoUrl() != null;
            viewBinding.markerListItemPhoto.setVisibility(hasPhoto ? View.VISIBLE : View.GONE);
            viewBinding.markerListItemBadge.setVisibility(hasPhoto ? View.GONE : View.VISIBLE);
            if (hasPhoto) {
                asyncLoadPhoto(viewBinding.markerListItemPhoto, marker.photoUrl(), marker.id());
            }

            viewBinding.markerListItemName.setText(marker.name());

            {
                Track track = new ContentProviderUtils(context).getTrack(marker.trackId());
                ZoneOffset timeZone = track != null ? track.zoneOffset() : ZoneOffset.UTC;
                ListItemUtils.setDateAndTime(context, viewBinding.markerListItemDate, viewBinding.markerListItemTime, marker.position().time(), timeZone);
                viewBinding.markerListItemTrack.setText(track != null ? track.name() : "");
                viewBinding.markerListItemTrack.setVisibility(showTrackName ? View.VISIBLE : View.GONE);
            }

            viewBinding.markerListItemDescription.setText(marker.description());
            viewBinding.markerListItemDescription.setVisibility(TextUtils.isEmpty(marker.description()) ? View.GONE : View.VISIBLE);
            viewBinding.markerListItemTypeLocalized.setText(marker.typeLocalized());

            setSelected(selection.get((int) getId()));
        }

        public void setSelected(boolean isSelected) {
            selection.put((int) getId(), isSelected);
            viewBinding.getRoot().setActivated(isSelected);
        }

        public long getId() {
            return marker.id().id();
        }

        @Override
        public void onClick(View view) {
            if (selectionMode) {
                setSelected(!view.isActivated());
                actionMode.invalidate();
            } else {
                Intent intent = IntentUtils.newIntent(context, MarkerDetailActivity.class)
                        .putExtra(MarkerDetailActivity.EXTRA_MARKER_ID, marker.id());
                context.startActivity(intent);
            }
        }

        @Override
        public boolean onLongClick(View view) {
            setSelected(!view.isActivated());
            if (!selectionMode) {
                actionMode = context.startSupportActionMode(MarkerListAdapter.this);
            } else {
                actionMode.invalidate();
            }
            return true;
        }
    }

    /**
     * It loads the photoUrl in the imageView from view.
     * It takes the photo from cache or from storage if isn't in the cache.
     *
     * @param imageView view object where photo will be loaded.
     * @param photoUri  photo's url.
     * @param id        marker's id where photo belong.
     */
    private void asyncLoadPhoto(ImageView imageView, Uri photoUri, Marker.Id id) {

        Bitmap bm = memoryCache.get(id);
        imageView.setImageBitmap(bm);
        if (bm != null) {
            return;
        }

        executorService.execute(id, () -> {
            try (InputStream inputStream = context.getContentResolver().openInputStream(photoUri)) {
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                int size = Math.round(44 * context.getResources().getDisplayMetrics().density);
                final Bitmap finalPhoto = ThumbnailUtils.extractThumbnail(bitmap, size, size);
                context.runOnUiThread(() -> imageView.setImageBitmap(finalPhoto));
                memoryCache.put(id, finalPhoto);
            } catch (IOException e) {
                Log.e(TAG, "Failed to image " + e);
            }
        });
    }
}
