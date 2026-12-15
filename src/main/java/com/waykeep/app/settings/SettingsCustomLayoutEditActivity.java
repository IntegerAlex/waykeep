package com.waykeep.app.settings;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.stream.IntStream;

import com.waykeep.app.AbstractActivity;
import com.waykeep.app.R;
import com.waykeep.app.databinding.ActivitySettingsCustomLayoutBinding;
import com.waykeep.app.ui.customRecordingLayout.DataField;
import com.waykeep.app.ui.customRecordingLayout.DataFieldLabels;
import com.waykeep.app.ui.customRecordingLayout.RecordingLayout;
import com.waykeep.app.ui.customRecordingLayout.SettingsCustomLayoutEditAdapter;
import com.waykeep.app.ui.util.ArrayAdapterFilterDisabled;

public class SettingsCustomLayoutEditActivity extends AbstractActivity implements SettingsCustomLayoutEditAdapter.SettingsCustomLayoutItemClickListener {

    public static final String EXTRA_LAYOUT = "extraLayout";

    private ActivitySettingsCustomLayoutBinding viewBinding;
    private SettingsCustomLayoutEditAdapter adapterFieldsVisible;
    private SettingsCustomLayoutEditAdapter adapterFieldsHidden;
    private ArrayAdapterFilterDisabled<Integer> rowsOptionAdapter;
    private String profile;
    private RecordingLayout recordingLayoutFieldsVisible;
    private RecordingLayout recordingLayoutFieldsHidden;
    private int numColumns;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        RecordingLayout recordingLayout = getIntent().getParcelableExtra(EXTRA_LAYOUT);
        profile = recordingLayout.getName();
        numColumns = recordingLayout.getColumnsPerRow();
        recordingLayoutFieldsVisible = recordingLayout.toRecordingLayout(true);
        recordingLayoutFieldsHidden = recordingLayout.toRecordingLayout(false);

        // Shown rows: drag to reorder, eye to hide, tap for primary/remove.
        adapterFieldsVisible = new SettingsCustomLayoutEditAdapter(this, this, recordingLayoutFieldsVisible);
        RecyclerView recyclerViewVisible = viewBinding.recyclerViewVisible;
        recyclerViewVisible.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewVisible.setAdapter(adapterFieldsVisible);

        ItemTouchHelper.SimpleCallback simpleCallback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.START | ItemTouchHelper.END, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                int fromPosition = viewHolder.getAbsoluteAdapterPosition();
                int toPosition = target.getAbsoluteAdapterPosition();
                recordingLayoutFieldsVisible = adapterFieldsVisible.move(fromPosition, toPosition);
                renderPreview();
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }
        };
        new ItemTouchHelper(simpleCallback).attachToRecyclerView(recyclerViewVisible);

        // Hidden rows: add action puts them back into the shown list.
        adapterFieldsHidden = new SettingsCustomLayoutEditAdapter(this, this, recordingLayoutFieldsHidden);
        RecyclerView recyclerViewNotVisible = viewBinding.recyclerViewNotVisible;
        recyclerViewNotVisible.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewNotVisible.setAdapter(adapterFieldsHidden);

        rowsOptionAdapter = new ArrayAdapterFilterDisabled<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                IntStream.of(getResources().getIntArray(R.array.stats_custom_layout_fields_columns_per_row)).boxed().toArray(Integer[]::new));
        viewBinding.rowsOptions.setAdapter(rowsOptionAdapter);
        viewBinding.rowsOptions.setOnItemClickListener((parent, view, position, id) -> {
            numColumns = position + 1;
            renderPreview();
        });
        showColumnsSelection();

        viewBinding.resetToDefault.setOnClickListener(view -> confirmResetToDefault());

        setSupportActionBar(viewBinding.bottomAppBarLayout.bottomAppBar);
        renderPreview();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!recordingLayoutFieldsVisible.getFields().isEmpty() || !recordingLayoutFieldsHidden.getFields().isEmpty()) {
            RecordingLayout recordingLayout = new RecordingLayout(profile, numColumns);
            recordingLayout.addFields(recordingLayoutFieldsVisible.getFields());
            recordingLayout.addFields(recordingLayoutFieldsHidden.getFields());
            PreferencesUtils.updateCustomLayout(recordingLayout);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        recordingLayoutFieldsVisible = null;
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = ActivitySettingsCustomLayoutBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    @Override
    public void onSettingsCustomLayoutItemClicked(@NonNull DataField field) {
        if (field.isVisible()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.generic_choose_an_option)
                    .setItems(new String[]{getString(field.isPrimary() ? R.string.field_set_secondary : R.string.field_set_primary), getString(R.string.field_remove_from_layout)}, (dialog, which) -> {
                        if (which == 0) {
                            field.togglePrimary();
                            if (field.isPrimary()) {
                                // One hero per layout: the first primary field wins.
                                for (DataField other : recordingLayoutFieldsVisible.getFields()) {
                                    if (other.isPrimary() && !other.getKey().equals(field.getKey())) {
                                        other.togglePrimary();
                                    }
                                }
                            }
                            refreshLists();
                        } else {
                            hideField(field);
                        }
                    })
                    .create()
                    .show();
        } else {
            showField(field);
        }
    }

    @Override
    public void onSettingsCustomLayoutItemRemoved(@NonNull DataField field) {
        hideField(field);
    }

    private void hideField(DataField field) {
        recordingLayoutFieldsVisible.removeField(field);
        field.toggleVisibility();
        recordingLayoutFieldsHidden.addField(field);
        refreshLists();
    }

    private void showField(DataField field) {
        recordingLayoutFieldsHidden.removeField(field);
        field.toggleVisibility();
        recordingLayoutFieldsVisible.addField(field);
        refreshLists();
        viewBinding.scrollView.fullScroll(ScrollView.FOCUS_UP);
    }

    private void refreshLists() {
        adapterFieldsVisible.swapValues(recordingLayoutFieldsVisible);
        adapterFieldsHidden.swapValues(recordingLayoutFieldsHidden);
        renderPreview();
    }

    private void showColumnsSelection() {
        int index = Math.min(Math.max(numColumns, 1), rowsOptionAdapter.getCount()) - 1;
        viewBinding.rowsOptions.setText(rowsOptionAdapter.getItem(index).toString(), false);
    }

    /**
     * Mirrors the shown rows as the recording screen would render them: one cell per
     * field, in the saved column count, with sample values instead of live data.
     */
    private void renderPreview() {
        LinearLayout cells = viewBinding.previewCells;
        cells.removeAllViews();

        List<DataField> visibleFields = recordingLayoutFieldsVisible.getFields();
        viewBinding.previewEmpty.setVisibility(visibleFields.isEmpty() ? View.VISIBLE : View.GONE);

        int columns = Math.max(1, numColumns);
        LinearLayout row = null;
        for (int i = 0; i < visibleFields.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                cells.addView(row, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            row.addView(createPreviewCell(visibleFields.get(i)), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }

        // Keep the last row's cells the same width as a full row.
        if (row != null) {
            for (int i = visibleFields.size() % columns; i != 0 && i < columns; i++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
    }

    private View createPreviewCell(DataField field) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(0, dp(4), dp(8), dp(4));

        TextView label = new TextView(this);
        label.setTextAppearance(R.style.TextAppearance_Waykeep_CustomLayoutPreviewLabel);
        label.setText(DataFieldLabels.labelFor(field.getKey()));

        TextView value = new TextView(this);
        value.setTextAppearance(R.style.TextAppearance_Waykeep_CustomLayoutPreviewValue);
        value.setText(sampleValue(field.getKey()));

        cell.addView(label);
        cell.addView(value);
        return cell;
    }

    private static String sampleValue(String key) {
        if (key.contains("pace")) {
            return "5:18";
        }
        if (key.contains("speed")) {
            return "12.4";
        }
        if (key.equals("distance")) {
            return "4.21";
        }
        if (key.contains("time") || key.equals("time")) {
            return "22:14";
        }
        if (key.contains("gain")) {
            return "312";
        }
        if (key.contains("loss")) {
            return "288";
        }
        if (key.contains("altitude")) {
            return "412";
        }
        if (key.contains("heart_rate")) {
            return "146";
        }
        if (key.contains("cadence")) {
            return "82";
        }
        if (key.contains("power")) {
            return "214";
        }
        if (key.contains("temperature")) {
            return "18°";
        }
        if (key.contains("coordinates")) {
            return "52.52";
        }
        return "4.21";
    }

    private void confirmResetToDefault() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.custom_layout_reset_title)
                .setMessage(R.string.custom_layout_reset_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.custom_layout_reset_action, (dialog, which) -> resetToDefault())
                .show();
    }

    private void resetToDefault() {
        RecordingLayout defaultLayout = PreferencesUtils.getDefaultLayout();
        numColumns = defaultLayout.getColumnsPerRow();
        showColumnsSelection();
        recordingLayoutFieldsVisible = defaultLayout.toRecordingLayout(true);
        recordingLayoutFieldsHidden = defaultLayout.toRecordingLayout(false);
        refreshLists();
        viewBinding.scrollView.fullScroll(ScrollView.FOCUS_UP);
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}
