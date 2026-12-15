package com.waykeep.app.introduction;

import android.Manifest;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.waykeep.app.databinding.LocationPermissionBinding;

/**
 * First-run page two: primes the one permission recording needs, then hands over to the
 * system dialog. Whatever the user answers, onboarding moves on - it never blocks.
 */
public class LocationPermissionFragment extends Fragment {

    public static LocationPermissionFragment newInstance() {
        return new LocationPermissionFragment();
    }

    private LocationPermissionBinding viewBinding;

    private final ActivityResultLauncher<String[]> locationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> advance());

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        viewBinding = LocationPermissionBinding.inflate(inflater, container, false);
        return viewBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewBinding.locationAllow.setOnClickListener(v -> locationPermission.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}));
        viewBinding.locationNotNow.setOnClickListener(v -> advance());
    }

    private void advance() {
        if (getActivity() instanceof IntroductionActivity activity) {
            activity.advance();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        viewBinding = null;
    }
}
