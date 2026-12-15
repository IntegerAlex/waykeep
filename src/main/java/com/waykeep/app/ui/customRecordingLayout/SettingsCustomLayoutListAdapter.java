package com.waykeep.app.ui.customRecordingLayout;

import android.content.Context;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import com.waykeep.app.R;
import com.waykeep.app.databinding.CustomLayoutItemBinding;
import com.waykeep.app.settings.PreferencesUtils;

public class SettingsCustomLayoutListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private List<RecordingLayout> recordingLayoutList;
    private final Context context;
    private final SettingsCustomLayoutProfileClickListener itemClickListener;

    public SettingsCustomLayoutListAdapter(Context context, SettingsCustomLayoutProfileClickListener itemClickListener) {
        this.context = context;
        this.itemClickListener = itemClickListener;
        recordingLayoutList = PreferencesUtils.getAllCustomLayouts();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(CustomLayoutItemBinding.inflate(LayoutInflater.from(context), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ViewHolder viewHolder = (ViewHolder) holder;
        CustomLayoutItemBinding binding = viewHolder.viewBinding;
        RecordingLayout recordingLayout = recordingLayoutList.get(position);

        binding.customLayoutTitle.setText(recordingLayout.getName());

        int rows = recordingLayout.getFields().size();
        binding.customLayoutMeta.setText(context.getResources().getQuantityString(R.plurals.custom_layout_rows_count, rows, rows));
        binding.customLayoutMeta.setVisibility(View.VISIBLE);

        binding.customLayoutActionEdit.setVisibility(View.VISIBLE);
        binding.customLayoutActionEdit.setOnClickListener(view -> {
            int currentPosition = viewHolder.getBindingAdapterPosition();
            if (currentPosition != RecyclerView.NO_POSITION) {
                showRenameDialog(currentPosition);
            }
        });

        binding.customLayoutActionDelete.setVisibility(View.VISIBLE);
        binding.customLayoutActionDelete.setOnClickListener(view -> {
            int currentPosition = viewHolder.getBindingAdapterPosition();
            if (currentPosition != RecyclerView.NO_POSITION) {
                deleteLayoutWithUndo(view, currentPosition);
            }
        });

        viewHolder.itemView.setOnClickListener(view -> {
            int currentPosition = viewHolder.getBindingAdapterPosition();
            if (currentPosition != RecyclerView.NO_POSITION) {
                itemClickListener.onSettingsCustomLayoutProfileClicked(recordingLayoutList.get(currentPosition));
            }
        });
    }

    @Override
    public int getItemCount() {
        if (recordingLayoutList == null) {
            return 0;
        }
        return recordingLayoutList.size();
    }

    public List<RecordingLayout> getLayouts() {
        return recordingLayoutList;
    }

    public void reloadLayouts() {
        recordingLayoutList = PreferencesUtils.getAllCustomLayouts();
        notifyDataSetChanged();
    }

    public void removeLayout(int position) {
        recordingLayoutList.remove(position);
        PreferencesUtils.updateCustomLayouts(recordingLayoutList);
        notifyDataSetChanged();
    }

    public void restoreItem(RecordingLayout recordingLayout, int position) {
        recordingLayoutList.add(position, recordingLayout);
        PreferencesUtils.updateCustomLayouts(recordingLayoutList);
        notifyDataSetChanged();
    }

    /**
     * Removes the layout and offers an undo, anchored on the row that was acted on.
     */
    public void deleteLayoutWithUndo(View anchor, int position) {
        if (position < 0 || position >= recordingLayoutList.size()) {
            return;
        }

        final RecordingLayout item = recordingLayoutList.get(position);
        removeLayout(position);

        Snackbar snackbar = Snackbar.make(anchor, context.getString(R.string.custom_layout_list_layout_removed), Snackbar.LENGTH_LONG);
        snackbar.setAction(context.getString(R.string.generic_undo).toUpperCase(), view -> {
            restoreItem(item, position);
            if (anchor instanceof RecyclerView) {
                ((RecyclerView) anchor).scrollToPosition(position);
            }
        });
        snackbar.show();
    }

    private void showRenameDialog(int position) {
        RecordingLayout recordingLayout = recordingLayoutList.get(position);

        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(recordingLayout.getName());
        input.setSelection(input.getText().length());
        int padding = Math.round(context.getResources().getDisplayMetrics().density * 20);
        input.setPadding(padding, padding / 2, padding, padding / 2);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.custom_layout_rename_title)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.custom_layout_rename, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String newName = input.getText().toString().trim();
            if (newName.isEmpty()) {
                input.setError(context.getString(R.string.custom_layout_name_empty));
                return;
            }
            if (!recordingLayout.sameName(newName) && recordingLayoutList.stream().anyMatch(item -> item.sameName(newName))) {
                input.setError(context.getString(R.string.custom_layout_name_exists));
                return;
            }

            renameLayout(position, recordingLayout, newName);
            dialog.dismiss();
        }));

        dialog.show();
    }

    private void renameLayout(int position, RecordingLayout recordingLayout, String newName) {
        if (recordingLayout.sameName(newName)) {
            return;
        }

        RecordingLayout renamed = new RecordingLayout(newName, recordingLayout.getColumnsPerRow());
        renamed.addFields(recordingLayout.getFields());
        recordingLayoutList.set(position, renamed);
        PreferencesUtils.updateCustomLayouts(recordingLayoutList);

        if (recordingLayout.getName().equals(PreferencesUtils.getSelectedLayoutName())) {
            PreferencesUtils.setSelectedLayoutName(newName);
        }

        notifyItemChanged(position);
    }

    private static class ViewHolder extends RecyclerView.ViewHolder {

        final CustomLayoutItemBinding viewBinding;

        ViewHolder(@NonNull CustomLayoutItemBinding viewBinding) {
            super(viewBinding.getRoot());
            this.viewBinding = viewBinding;
        }
    }

    public interface SettingsCustomLayoutProfileClickListener {
        void onSettingsCustomLayoutProfileClicked(@NonNull RecordingLayout recordingLayout);
    }
}
