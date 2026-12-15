package com.waykeep.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.text.HtmlCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.waykeep.app.databinding.HelpBinding;
import com.waykeep.app.databinding.HelpGroupItemBinding;
import com.waykeep.app.databinding.HelpQaItemBinding;
import com.waykeep.app.databinding.HelpSupportItemBinding;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Help as a searchable, grouped list of questions: answers fold out in place and the
 * support link is an action at the end.
 */
public class HelpActivity extends AbstractActivity {

    private HelpBinding viewBinding;
    private HelpAdapter adapter;
    private final Set<Integer> expanded = new HashSet<>();
    private String query = "";

    /** One question of the help document, with the group it belongs to. */
    private record HelpEntry(int groupRes, int titleRes, int contentRes) {
    }

    private static final List<HelpEntry> ENTRIES = List.of(
            new HelpEntry(R.string.help_group_basics,
                    R.string.help_feature_title, R.string.help_feature_content),
            new HelpEntry(R.string.help_group_basics,
                    R.string.help_insights_title, R.string.help_insights_content),

            new HelpEntry(R.string.help_group_recording,
                    R.string.help_recording_title, R.string.help_recording_content),
            new HelpEntry(R.string.help_group_recording,
                    R.string.help_manual_lap_title, R.string.help_manual_lap_content),
            new HelpEntry(R.string.help_group_recording,
                    R.string.help_heart_rate_alerts_title, R.string.help_heart_rate_alerts_content),
            new HelpEntry(R.string.help_group_recording,
                    R.string.help_elevation_fallback_title, R.string.help_elevation_fallback_content),
            new HelpEntry(R.string.help_group_recording,
                    R.string.help_gps_warnings_title, R.string.help_gps_warnings_content),

            new HelpEntry(R.string.help_group_viewing,
                    R.string.help_track_map_title, R.string.help_track_map_content),
            new HelpEntry(R.string.help_group_viewing,
                    R.string.help_follow_gpx_title, R.string.help_follow_gpx_content),
            new HelpEntry(R.string.help_group_viewing,
                    R.string.help_route_color_title, R.string.help_route_color_content),
            new HelpEntry(R.string.help_group_viewing,
                    R.string.help_storage_pictures_title, R.string.help_storage_pictures_content),

            new HelpEntry(R.string.help_group_data,
                    R.string.help_track_export_title, R.string.help_track_export_content),
            new HelpEntry(R.string.help_group_data,
                    R.string.help_data_google_play_services_title, R.string.help_data_google_play_services_content),
            new HelpEntry(R.string.help_group_data,
                    R.string.help_data_storage_title, R.string.help_data_storage_content),

            new HelpEntry(R.string.help_group_troubleshooting,
                    R.string.help_gps_troubleshooting_title, R.string.help_gps_troubleshooting_content)
    );

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        adapter = new HelpAdapter(this::onRowClicked);
        viewBinding.helpList.setLayoutManager(new LinearLayoutManager(this));
        viewBinding.helpList.setAdapter(adapter);

        viewBinding.helpSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString();
                rebuild();
            }
        });

        rebuild();
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = HelpBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    private void onRowClicked(@NonNull HelpRow row) {
        if (row.type == HelpRow.TYPE_QA) {
            if (!expanded.remove(row.entryIndex)) {
                expanded.add(row.entryIndex);
            }
            rebuild();
        } else if (row.type == HelpRow.TYPE_SUPPORT) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.support_url))));
        }
    }

    /** Rebuilds the visible rows from the query and the expanded set; the list is small. */
    private void rebuild() {
        String needle = query.trim().toLowerCase(Locale.getDefault());
        List<HelpRow> rows = new ArrayList<>();
        int lastGroup = -1;
        for (int i = 0; i < ENTRIES.size(); i++) {
            HelpEntry entry = ENTRIES.get(i);
            if (!needle.isEmpty() && !matches(entry, needle)) {
                continue;
            }
            if (entry.groupRes() != lastGroup) {
                rows.add(HelpRow.group(entry.groupRes()));
                lastGroup = entry.groupRes();
            }
            rows.add(HelpRow.qa(i, entry.titleRes(), entry.contentRes(), expanded.contains(i)));
        }
        rows.add(HelpRow.support());

        adapter.submit(rows);
        boolean empty = rows.size() == 1; // only the support row is left
        viewBinding.helpEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private boolean matches(@NonNull HelpEntry entry, @NonNull String needle) {
        return getString(entry.titleRes()).toLowerCase(Locale.getDefault()).contains(needle)
                || getString(entry.contentRes()).toLowerCase(Locale.getDefault()).contains(needle);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        viewBinding = null;
    }

    /** One rendered row: a group label, a question, or the support action. */
    static final class HelpRow {
        static final int TYPE_GROUP = 0;
        static final int TYPE_QA = 1;
        static final int TYPE_SUPPORT = 2;

        final int type;
        final int titleRes;
        final int contentRes;
        final boolean expanded;
        final int entryIndex;

        private HelpRow(int type, int titleRes, int contentRes, boolean expanded, int entryIndex) {
            this.type = type;
            this.titleRes = titleRes;
            this.contentRes = contentRes;
            this.expanded = expanded;
            this.entryIndex = entryIndex;
        }

        static HelpRow group(int titleRes) {
            return new HelpRow(TYPE_GROUP, titleRes, 0, false, -1);
        }

        static HelpRow qa(int entryIndex, int titleRes, int contentRes, boolean expanded) {
            return new HelpRow(TYPE_QA, titleRes, contentRes, expanded, entryIndex);
        }

        static HelpRow support() {
            return new HelpRow(TYPE_SUPPORT, 0, 0, false, -1);
        }
    }

    private static final class HelpAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        interface OnRowClicked {
            void onRowClicked(@NonNull HelpRow row);
        }

        private final List<HelpRow> rows = new ArrayList<>();
        private final OnRowClicked onRowClicked;

        HelpAdapter(OnRowClicked onRowClicked) {
            this.onRowClicked = onRowClicked;
        }

        void submit(@NonNull List<HelpRow> newRows) {
            rows.clear();
            rows.addAll(newRows);
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            return switch (viewType) {
                case HelpRow.TYPE_QA -> new QaHolder(HelpQaItemBinding.inflate(inflater, parent, false));
                case HelpRow.TYPE_SUPPORT -> new SupportHolder(HelpSupportItemBinding.inflate(inflater, parent, false));
                default -> new GroupHolder(HelpGroupItemBinding.inflate(inflater, parent, false));
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            HelpRow row = rows.get(position);
            if (holder instanceof GroupHolder groupHolder) {
                groupHolder.binding.helpGroupTitle.setText(row.titleRes);
            } else if (holder instanceof QaHolder qaHolder) {
                qaHolder.binding.helpQaTitle.setText(row.titleRes);
                qaHolder.binding.helpQaAnswer.setText(HtmlCompat.fromHtml(
                        qaHolder.binding.getRoot().getContext().getString(row.contentRes),
                        HtmlCompat.FROM_HTML_MODE_LEGACY));
                qaHolder.binding.helpQaAnswer.setMovementMethod(LinkMovementMethod.getInstance());
                qaHolder.binding.helpQaAnswer.setVisibility(row.expanded ? View.VISIBLE : View.GONE);
                qaHolder.binding.helpQaChevron.setRotation(row.expanded ? 180f : 0f);
                qaHolder.binding.helpQaHeader.setOnClickListener(v -> onRowClicked.onRowClicked(row));
            } else if (holder instanceof SupportHolder supportHolder) {
                supportHolder.binding.helpSupportUrl.setText(Uri.parse(
                        supportHolder.binding.getRoot().getContext().getString(R.string.support_url)).getHost());
                supportHolder.binding.getRoot().setOnClickListener(v -> onRowClicked.onRowClicked(row));
            }
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        private static final class GroupHolder extends RecyclerView.ViewHolder {
            final HelpGroupItemBinding binding;

            GroupHolder(HelpGroupItemBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }

        private static final class QaHolder extends RecyclerView.ViewHolder {
            final HelpQaItemBinding binding;

            QaHolder(HelpQaItemBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }

        private static final class SupportHolder extends RecyclerView.ViewHolder {
            final HelpSupportItemBinding binding;

            SupportHolder(HelpSupportItemBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
