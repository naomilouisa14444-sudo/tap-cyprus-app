package com.tapcyprus.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int OVERLAY_PERMISSION_CODE = 1234;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (isServiceRunning()) {
            // Already running, just close the activity
            Toast.makeText(this, "Cyprus is already on your screen!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Cyprus needs permission to appear on your screen", Toast.LENGTH_LONG).show();
            Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(intent, OVERLAY_PERMISSION_CODE);
        } else {
            launchFloating();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == OVERLAY_PERMISSION_CODE) {
            if (Settings.canDrawOverlays(this)) {
                launchFloating();
            } else {
                Toast.makeText(this, "Permission denied. Cyprus can't appear on your screen without it.", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    private void launchFloating() {
        Intent intent = new Intent(this, FloatingService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        finish();
    }

    private boolean isServiceRunning() {
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        for (android.app.ActivityManager.RunningServiceInfo service : am.getRunningServices(Integer.MAX_VALUE)) {
            if (FloatingService.class.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }
}
