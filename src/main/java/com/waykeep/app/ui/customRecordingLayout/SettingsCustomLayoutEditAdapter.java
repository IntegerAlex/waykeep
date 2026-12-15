package com.waykeep.app.ui.customRecordingLayout;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.waykeep.app.R;
import com.waykeep.app.databinding.CustomLayoutItemBinding;

public class SettingsCustomLayoutEditAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private RecordingLayout recordingLayout;
    private final Context context;
    private final SettingsCustomLayoutItemClickListener itemClickListener;

    public SettingsCustomLayoutEditAdapter(Context context, SettingsCustomLayoutItemClickListener itemClickListener, RecordingLayout recordingLayout) {
        this.context = context;
        this.itemClickListener = itemClickListener;
        this.recordingLayout = recordingLayout;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        CustomLayoutItemBinding binding = CustomLayoutItemBinding.inflate(LayoutInflater.from(context), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ViewHolder viewHolder = (ViewHolder) holder;
        CustomLayoutItemBinding binding = viewHolder.viewBinding;
        DataField field = recordingLayout.getFields().get(position);

        binding.customLayoutTitle.setText(DataFieldLabels.labelFor(field.getKey()));

        boolean primary = field.isVisible() && field.isPrimary();
        binding.customLayoutMeta.setText(R.string.custom_layout_primary);
        binding.customLayoutMeta.setVisibility(primary ? View.VISIBLE : View.GONE);

        binding.customLayoutDragHandle.setVisibility(field.isVisible() ? View.VISIBLE : View.GONE);

        binding.customLayoutActionToggle.setVisibility(View.VISIBLE);
        binding.customLayoutActionToggle.setImageResource(field.isVisible() ? R.drawable.ic_baseline_visibility_off_24 : R.drawable.ic_baseline_add_24);
        binding.customLayoutActionToggle.setContentDescription(context.getString(field.isVisible() ? R.string.custom_layout_remove_field : R.string.custom_layout_add_field));

        holder.itemView.setOnClickListener(view -> itemClickListener.onSettingsCustomLayoutItemClicked(field));
        binding.customLayoutActionToggle.setOnClickListener(view -> {
            if (field.isVisible()) {
                itemClickListener.onSettingsCustomLayoutItemRemoved(field);
            } else {
                itemClickListener.onSettingsCustomLayoutItemClicked(field);
            }
        });
    }

    @Override
    public int getItemCount() {
        if (recordingLayout == null) {
            return 0;
        } else {
            return recordingLayout.getFields().size();
        }
    }

    public void swapValues(RecordingLayout data) {
        this.recordingLayout = data;
        if (this.recordingLayout != null) {
            this.notifyDataSetChanged();
        }
    }

    public RecordingLayout move(int fromPosition, int toPosition) {
        recordingLayout.moveField(fromPosition, toPosition);
        notifyItemMoved(fromPosition, toPosition);
        return recordingLayout;
    }

    private static class ViewHolder extends RecyclerView.ViewHolder {

        final CustomLayoutItemBinding viewBinding;

        ViewHolder(@NonNull CustomLayoutItemBinding viewBinding) {
            super(viewBinding.getRoot());
            this.viewBinding = viewBinding;
        }
    }

    public interface SettingsCustomLayoutItemClickListener {
        void onSettingsCustomLayoutItemClicked(@NonNull DataField field);

        void onSettingsCustomLayoutItemRemoved(@NonNull DataField field);
    }
}
