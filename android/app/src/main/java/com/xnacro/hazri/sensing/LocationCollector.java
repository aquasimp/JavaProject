package com.xnacro.hazri.sensing;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects 3–8 fresh foreground GPS/fused location samples over 3–5 seconds for geofence
 * and velocity-spoofing verification (§5.8, §10.4). Never requests background location.
 */
public final class LocationCollector {

    public interface Callback {
        void onComplete(List<AttendanceSessionDtos.LocationSampleDto> samples, String errorMessage);
    }

    private static final long MAX_COLLECTION_MS = 4_200L;
    private static final int TARGET_SAMPLES = 5;

    private final Context context;
    private final FusedLocationProviderClient fusedClient;

    public LocationCollector(Context context) {
        this.context = context.getApplicationContext();
        this.fusedClient = LocationServices.getFusedLocationProviderClient(this.context);
    }

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean isLocationEnabled() {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        return lm != null && LocationManagerCompat.isLocationEnabled(lm);
    }

    @SuppressLint("MissingPermission")
    public void collectSamples(Callback callback) {
        if (!hasLocationPermission()) {
            callback.onComplete(new ArrayList<>(), "Location permission missing");
            return;
        }
        if (!isLocationEnabled()) {
            callback.onComplete(new ArrayList<>(), "Turn on high-accuracy Location");
            return;
        }

        Handler handler = new Handler(Looper.getMainLooper());
        List<AttendanceSessionDtos.LocationSampleDto> collected = new ArrayList<>();
        final boolean[] finished = {false};
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
                .setMinUpdateIntervalMillis(250L)
                .setMinUpdateDistanceMeters(0.0f)
                .setMaxUpdateDelayMillis(0L)
                .setMaxUpdates(8)
                .build();

        final LocationCallback[] fusedCbHolder = new LocationCallback[1];
        final LocationListener[] gpsListenerHolder = new LocationListener[1];

        Runnable cleanup = () -> {
            if (fusedCbHolder[0] != null) {
                try {
                    fusedClient.removeLocationUpdates(fusedCbHolder[0]);
                } catch (Exception ignored) {
                }
            }
            if (lm != null && gpsListenerHolder[0] != null) {
                try {
                    lm.removeUpdates(gpsListenerHolder[0]);
                } catch (Exception ignored) {
                }
            }
        };

        LocationCallback locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult result) {
                if (finished[0] || result == null) {
                    return;
                }
                for (Location loc : result.getLocations()) {
                    if (loc != null) {
                        collected.add(toDto(loc));
                    }
                }
                if (collected.size() >= TARGET_SAMPLES && !finished[0]) {
                    finished[0] = true;
                    handler.removeCallbacksAndMessages(null);
                    cleanup.run();
                    callback.onComplete(collected, null);
                }
            }
        };
        fusedCbHolder[0] = locationCallback;

        LocationListener gpsListener = new LocationListener() {
            @Override
            public void onLocationChanged(Location loc) {
                if (finished[0] || loc == null) {
                    return;
                }
                collected.add(toDto(loc));
                if (collected.size() >= TARGET_SAMPLES && !finished[0]) {
                    finished[0] = true;
                    handler.removeCallbacksAndMessages(null);
                    cleanup.run();
                    callback.onComplete(collected, null);
                }
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
            }
        };
        gpsListenerHolder[0] = gpsListener;

        Runnable timeoutRunnable = () -> {
            if (finished[0]) {
                return;
            }
            finished[0] = true;
            cleanup.run();
            if (!collected.isEmpty()) {
                callback.onComplete(collected, null);
            } else {
                // Fallback single last-known check so server can inspect ageMs & accuracy honestly.
                fusedClient.getLastLocation().addOnSuccessListener(last -> {
                    if (last != null) {
                        collected.add(toDto(last));
                    }
                    callback.onComplete(collected, collected.isEmpty() ? "No fresh GPS fix received" : null);
                }).addOnFailureListener(err ->
                        callback.onComplete(collected, "Location sensor failed"));
            }
        };

        handler.postDelayed(timeoutRunnable, MAX_COLLECTION_MS);
        try {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
            if (lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 300L, 0.0f, gpsListener, Looper.getMainLooper());
            }
        } catch (Exception ex) {
            handler.removeCallbacks(timeoutRunnable);
            cleanup.run();
            finished[0] = true;
            callback.onComplete(collected, ex.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    private static AttendanceSessionDtos.LocationSampleDto toDto(Location loc) {
        AttendanceSessionDtos.LocationSampleDto dto = new AttendanceSessionDtos.LocationSampleDto();
        dto.lat = loc.getLatitude();
        dto.lng = loc.getLongitude();
        dto.accuracyM = loc.hasAccuracy() ? loc.getAccuracy() : 999.0;
        long elapsedNanos = loc.getElapsedRealtimeNanos();
        long ageMs = Math.max(0L, (SystemClock.elapsedRealtimeNanos() - elapsedNanos) / 1_000_000L);
        dto.ageMs = ageMs;
        dto.isMock = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? loc.isMock()
                : loc.isFromMockProvider();
        dto.provider = loc.getProvider() != null ? loc.getProvider() : "fused";
        dto.elapsedRealtimeNanos = elapsedNanos;
        return dto;
    }
}
