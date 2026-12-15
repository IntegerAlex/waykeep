package com.waykeep.app.settings;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import com.waykeep.app.AbstractActivity;
import com.waykeep.app.R;
import com.waykeep.app.data.models.ActivityType;
import com.waykeep.app.databinding.SettingsBinding;
import com.waykeep.app.fragments.ChooseActivityTypeDialogFragment;

import java.util.Locale;

public class SettingsActivity extends AbstractActivity implements ChooseActivityTypeDialogFragment.ChooseActivityTypeCaller {

    public static final String EXTRAS_EXPORT_ERROR_MESSAGE = "Export error message";

    public static final String FRAGMENT_KEY = "fragmentKey";

    private String exportErrorMessage = null;

    private Fragment fragment = null;

    private SettingsBinding viewBinding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        if (intent != null) {
            exportErrorMessage = intent.getStringExtra(EXTRAS_EXPORT_ERROR_MESSAGE);
        }

        if (savedInstanceState != null) {
            fragment = getSupportFragmentManager().getFragment(savedInstanceState, FRAGMENT_KEY);
        }
        if (fragment == null) {
            fragment = new MainSettingsFragment();
        }

        setSupportActionBar(viewBinding.topAppBar);
        // The bottom bar keeps its own back arrow; it must not replace the top bar as the
        // action bar, or every screen title would land on it invisibly.
        viewBinding.bottomAppBarLayout.bottomAppBar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        viewBinding.bottomAppBarLayout.bottomAppBar.setNavigationOnClickListener(
                v -> getOnBackPressedDispatcher().onBackPressed());

        getSupportFragmentManager().beginTransaction().replace(R.id.settings_fragment, fragment).commit();
    }

    @Override
    protected void onResume() {
        if (exportErrorMessage != null) {
            new AlertDialog.Builder(this)
                    .setIcon(R.drawable.ic_logo_24dp)
                    .setTitle(R.string.app_name)
                    .setMessage(getString(R.string.export_error_post_workout) + "\n" + exportErrorMessage)
                    .setNeutralButton(android.R.string.ok, null)
                    .create()
                    .show();
            exportErrorMessage = null;
        }

        super.onResume();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (fragment != null && fragment.isAdded()) {
            getSupportFragmentManager().putFragment(outState, FRAGMENT_KEY, fragment);
        }
    }

    @NonNull
    @Override
    protected View createRootView() {
        viewBinding = SettingsBinding.inflate(getLayoutInflater());
        return viewBinding.getRoot();
    }

    private Fragment getPreferenceScreen(String key) {
        Fragment fragment = null;

        if (key.equals(getString(R.string.settings_defaults_key))) {
            fragment = new DefaultsSettingsFragment();
        } else if (key.equals(getString(R.string.settings_units_key))) {
            fragment = new UnitsFormatSettingsFragment();
        } else if (key.equals(getString(R.string.settings_ui_key))) {
            fragment = new UserInterfaceSettingsFragment();
        } else if (key.equals(getString(R.string.settings_weekly_goal_key))) {
            fragment = new WeeklyGoalSettingsFragment();
        } else if (key.equals(getString(R.string.settings_gps_key))) {
            fragment = new RecordingSettingsFragment();
        } else if (key.equals(getString(R.string.settings_sensors_key))) {
            fragment = new SensorsSettingsFragment();
        } else if (key.equals(getString(R.string.settings_map_key))) {
            fragment = new MapSettingsFragment();
        } else if (key.equals(getString(R.string.settings_announcements_key))) {
            fragment = new AnnouncementsSettingsFragment();
        } else if (key.equals(getString(R.string.settings_import_export_key))) {
            fragment = new ImportExportSettingsFragment();
        } else if (key.equals(getString(R.string.settings_api_key))) {
            fragment = new PublicAPISettingsFragment();
        }

        return fragment;
    }

    public Fragment openScreen(String key) {
        clearSearch();
        fragment = getPreferenceScreen(key);
        getSupportFragmentManager().beginTransaction().replace(R.id.settings_fragment, fragment).addToBackStack(key).commit();
        return fragment;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.settings, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.settings_search) {
            toggleSearch();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** Shows or hides the search field; hiding it restores the full screen. */
    private void toggleSearch() {
        boolean show = viewBinding.settingsSearchContainer.getVisibility() != View.VISIBLE;
        viewBinding.settingsSearchContainer.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            viewBinding.settingsSearchInput.addTextChangedListener(searchWatcher);
            viewBinding.settingsSearchInput.requestFocus();
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) {
                keyboard.showSoftInput(viewBinding.settingsSearchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        } else {
            viewBinding.settingsSearchInput.removeTextChangedListener(searchWatcher);
            viewBinding.settingsSearchInput.setText("");
            viewBinding.settingsSearchInput.clearFocus();
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) {
                keyboard.hideSoftInputFromWindow(viewBinding.settingsSearchInput.getWindowToken(), 0);
            }
            filterCurrentScreen("");
        }
    }

    private final TextWatcher searchWatcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            filterCurrentScreen(s.toString());
        }
    };

    private void clearSearch() {
        if (viewBinding.settingsSearchContainer.getVisibility() == View.VISIBLE) {
            toggleSearch();
        }
    }

    /**
     * Hides preferences whose title or summary does not contain the query, and categories
     * that end up empty. Filtering the current screen keeps the preference hierarchy intact.
     */
    private void filterCurrentScreen(String query) {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.settings_fragment);
        if (!(current instanceof PreferenceFragmentCompat preferenceFragment)) {
            return;
        }
        PreferenceScreen screen = preferenceFragment.getPreferenceScreen();
        if (screen == null) {
            return;
        }

        String needle = query.trim().toLowerCase(Locale.getDefault());
        boolean empty = needle.isEmpty();
        boolean anyVisible = false;
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference preference = screen.getPreference(i);
            if (preference instanceof PreferenceCategory category) {
                // A matching category title keeps its whole section, like a matching row.
                boolean categoryMatches = !empty && contains(category.getTitle(), needle);
                boolean anyInCategory = false;
                for (int j = 0; j < category.getPreferenceCount(); j++) {
                    Preference child = category.getPreference(j);
                    boolean match = empty || categoryMatches || matches(child, needle);
                    child.setVisible(match);
                    anyInCategory |= match;
                }
                category.setVisible(anyInCategory);
                anyVisible |= anyInCategory;
            } else {
                boolean match = empty || matches(preference, needle);
                preference.setVisible(match);
                anyVisible |= match;
            }
        }
        viewBinding.settingsSearchEmpty.setVisibility(anyVisible ? View.GONE : View.VISIBLE);
    }

    private static boolean matches(@NonNull Preference preference, @NonNull String needle) {
        return contains(preference.getTitle(), needle) || contains(preference.getSummary(), needle);
    }

    private static boolean contains(CharSequence text, String needle) {
        return text != null && text.toString().toLowerCase(Locale.getDefault()).contains(needle);
    }

    @Override
    public void onChooseActivityTypeDone(ActivityType activityType) {
        try {
            ((ChooseActivityTypeDialogFragment.ChooseActivityTypeCaller) this.fragment).onChooseActivityTypeDone(activityType);
        } catch (ClassCastException e) {
            throw new ClassCastException(this.fragment.getClass().getSimpleName() + " must implement " + ChooseActivityTypeDialogFragment.ChooseActivityTypeCaller.class.getSimpleName());
        }
    }
}
