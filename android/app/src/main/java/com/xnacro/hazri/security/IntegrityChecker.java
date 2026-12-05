package com.xnacro.hazri.security;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Debug;
import android.provider.Settings;

import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;

import java.io.File;
import java.util.List;

/**
 * Collects advisory client-side device integrity flags included inside the signed payload (§10.4).
 * Never enforces local blocks (since local blocks can be patched); the server evaluates them as signals.
 */
public final class IntegrityChecker {

    private static final String[] SU_PATHS = {
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su"
    };

    private final Context context;

    public IntegrityChecker(Context context) {
        this.context = context.getApplicationContext();
    }

    public AttendanceSessionDtos.IntegrityFlagsDto collectFlags() {
        AttendanceSessionDtos.IntegrityFlagsDto flags = new AttendanceSessionDtos.IntegrityFlagsDto();
        flags.debuggable = isDebuggable();
        flags.emulator = isEmulator();
        flags.rootSuspected = hasRootIndicators();
        flags.developerOptions = isDeveloperOptionsEnabled();
        flags.usbDebugging = isAdbEnabled();
        flags.mockProviderApps = hasMockLocationAppInstalled();
        return flags;
    }

    private boolean isDebuggable() {
        boolean flag = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        return flag || Debug.isDebuggerConnected();
    }

    private boolean isEmulator() {
        String fp = Build.FINGERPRINT;
        String model = Build.MODEL;
        String brand = Build.BRAND;
        String device = Build.DEVICE;
        String product = Build.PRODUCT;
        return (fp != null && (fp.startsWith("generic") || fp.startsWith("unknown")))
                || (model != null && (model.contains("google_sdk") || model.contains("Emulator") || model.contains("Android SDK built for")))
                || (brand != null && brand.startsWith("generic") && device != null && device.startsWith("generic"))
                || "google_sdk".equals(product);
    }

    private boolean hasRootIndicators() {
        String tags = Build.TAGS;
        if (tags != null && tags.contains("test-keys")) {
            return true;
        }
        for (String path : SU_PATHS) {
            if (new File(path).exists()) {
                return true;
            }
        }
        return false;
    }

    private boolean isDeveloperOptionsEnabled() {
        try {
            return Settings.Global.getInt(context.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isAdbEnabled() {
        try {
            return Settings.Global.getInt(context.getContentResolver(), Settings.Global.ADB_ENABLED, 0) != 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean hasMockLocationAppInstalled() {
        try {
            PackageManager pm = context.getPackageManager();
            List<PackageInfo> packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            for (PackageInfo pkg : packages) {
                if (pkg.requestedPermissions == null || context.getPackageName().equals(pkg.packageName)) {
                    continue;
                }
                for (String perm : pkg.requestedPermissions) {
                    if ("android.permission.ACCESS_MOCK_LOCATION".equals(perm)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
            // Querying package list can be restricted on Android 11+; degrade silently.
        }
        return false;
    }
}
