package com.waykeep.app;

import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.health.connect.client.PermissionController;

import com.waykeep.app.databinding.ActivityHealthConnectPermissionsRationaleBinding;
import com.waykeep.app.io.healthconnect.exporter.HealthConnectUtils;

import java.util.Set;

public class HealthConnectPermissionsRationaleActivity extends AppCompatActivity {

    // Same contract and permission set as HealthConnect.ConfigurePermissions.
    private final ActivityResultLauncher<Set<String>> permissionRequest =
            registerForActivityResult(PermissionController.createRequestPermissionResultContract(),
                    grantedPermissions -> finish());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ActivityHealthConnectPermissionsRationaleBinding viewBinding = ActivityHealthConnectPermissionsRationaleBinding.inflate(getLayoutInflater());
        setSupportActionBar(viewBinding.healthConnectActivityToolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        viewBinding.healthConnectConnect.setOnClickListener(view -> {
            if (!HealthConnectUtils.isAvailable(this)) {
                finish();
                return;
            }
            permissionRequest.launch(HealthConnectUtils.PERMISSIONS);
        });
        viewBinding.healthConnectNotNow.setOnClickListener(view -> finish());

        setContentView(viewBinding.getRoot());
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}
