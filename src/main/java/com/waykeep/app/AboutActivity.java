package com.waykeep.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.text.HtmlCompat;

import com.waykeep.app.databinding.AboutBinding;
import com.waykeep.app.databinding.AboutLinkRowBinding;
import com.waykeep.app.util.SystemUtils;

/**
 * About as identity plus rows: links open outside the app, disclosures expand in place.
 */
public class AboutActivity extends AbstractActivity {

    private AboutBinding viewBinding;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setTitle(getString(R.string.about_preference_title));

        viewBinding.aboutTextVersionName.setText(getString(R.string.about_version_compact,
                SystemUtils.getAppVersionName(this), SystemUtils.getAppVersionCode(this)));
        viewBinding.aboutTextDescription.setText(HtmlCompat.fromHtml(
                getString(R.string.about_description), HtmlCompat.FROM_HTML_MODE_LEGACY));

        bindLink(viewBinding.aboutRowWebsite, R.string.about_website, getString(R.string.app_web_url));
        bindLink(viewBinding.aboutRowMaintainer, R.string.about_maintainer_title, getString(R.string.maintainer_url));
        bindLink(viewBinding.aboutRowSupport, R.string.settings_support_title, getString(R.string.support_url));
        bindLink(viewBinding.aboutRowSource, R.string.about_source_code_title, getString(R.string.source_code_url));

        bindDisclosure(viewBinding.aboutRowHistory, R.string.about_history_title, 0, R.string.about_history);
        bindDisclosure(viewBinding.aboutRowLibraries, R.string.about_libraries, 0, R.string.third_party_libraries);
        bindDisclosure(viewBinding.aboutRowData, R.string.about_third_party_data, 0, R.string.third_party_data);
        bindDisclosure(viewBinding.aboutRowLicense, R.string.about_license_title,
                R.string.about_license_summary, R.string.waykeep_license);
    }

    @NonNull
    protected View createRootView() {
        viewBinding = AboutBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    /** A row that leaves the app: external-link icon and the destination host as summary. */
    private void bindLink(@NonNull AboutLinkRowBinding row, int titleRes, @NonNull String url) {
        row.rowTitle.setText(titleRes);
        row.rowSummary.setText(Uri.parse(url).getHost());
        row.rowEndIcon.setImageResource(R.drawable.ic_open_in_new_24dp);
        row.rowHeader.setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
    }

    /** A row that opens in place: chevron icon, content set from the (HTML) resource. */
    private void bindDisclosure(@NonNull AboutLinkRowBinding row, int titleRes, int summaryRes,
                                int contentRes) {
        row.rowTitle.setText(titleRes);
        if (summaryRes != 0) {
            row.rowSummary.setText(summaryRes);
        } else {
            row.rowSummary.setVisibility(View.GONE);
        }
        row.rowEndIcon.setImageResource(R.drawable.ic_expand_more_24dp);
        row.rowContent.setText(HtmlCompat.fromHtml(
                getString(contentRes), HtmlCompat.FROM_HTML_MODE_LEGACY));
        row.rowContent.setMovementMethod(LinkMovementMethod.getInstance());
        row.rowHeader.setOnClickListener(v -> {
            boolean expand = row.rowContent.getVisibility() != View.VISIBLE;
            row.rowContent.setVisibility(expand ? View.VISIBLE : View.GONE);
            row.rowEndIcon.setRotation(expand ? 180f : 0f);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        viewBinding = null;
    }
}
