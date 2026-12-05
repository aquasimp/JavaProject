package com.xnacro.hazri.sensing;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scans classroom BLE advertisements for Hazri's rotating 8-byte room token (§5.3, §10.4).
 * Gracefully degrades to {@code UNAVAILABLE} when BLE or Bluetooth permission is absent.
 */
public final class BleScanner {

    public interface Callback {
        void onComplete(AttendanceSessionDtos.BlePayload payload);
    }

    private static final long SCAN_WINDOW_MS = 2_800L;
    private final Context context;

    public BleScanner(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean hasScanPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    public void scanForRoomBeacon(Callback callback) {
        if (!hasScanPermission()) {
            callback.onComplete(unavailablePayload());
            return;
        }
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
        if (adapter == null || !adapter.isEnabled()) {
            callback.onComplete(unavailablePayload());
            return;
        }
        BluetoothLeScanner scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            callback.onComplete(unavailablePayload());
            return;
        }

        Handler handler = new Handler(Looper.getMainLooper());
        Map<String, AttendanceSessionDtos.BleHitDto> hitsByToken = new LinkedHashMap<>();
        long startMs = System.currentTimeMillis();
        final boolean[] stopped = {false};

        ScanCallback scanCallback = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                recordHit(result, startMs, hitsByToken);
            }

            @Override
            public void onBatchScanResults(List<ScanResult> results) {
                for (ScanResult r : results) {
                    recordHit(r, startMs, hitsByToken);
                }
            }

            @Override
            public void onScanFailed(int errorCode) {
                if (stopped[0]) {
                    return;
                }
                stopped[0] = true;
                callback.onComplete(unavailablePayload());
            }
        };

        ScanFilter filter = new ScanFilter.Builder()
                .setServiceData(BleConstants.serviceParcelUuid(), null)
                .build();
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();

        Runnable finishRunnable = () -> {
            if (stopped[0]) {
                return;
            }
            stopped[0] = true;
            try {
                scanner.stopScan(scanCallback);
            } catch (Exception ignored) {
                // Ignore if adapter toggled mid-scan.
            }
            AttendanceSessionDtos.BlePayload payload = new AttendanceSessionDtos.BlePayload();
            payload.scanStatus = "COMPLETED";
            payload.hits = new ArrayList<>(hitsByToken.values());
            callback.onComplete(payload);
        };

        handler.postDelayed(finishRunnable, SCAN_WINDOW_MS);
        try {
            scanner.startScan(Collections.singletonList(filter), settings, scanCallback);
        } catch (Exception ex) {
            handler.removeCallbacks(finishRunnable);
            stopped[0] = true;
            callback.onComplete(unavailablePayload());
        }
    }

    private static void recordHit(
            ScanResult result,
            long scanStartMs,
            Map<String, AttendanceSessionDtos.BleHitDto> hitsByToken
    ) {
        if (result == null) {
            return;
        }
        ScanRecord rec = result.getScanRecord();
        if (rec == null) {
            return;
        }
        byte[] data = rec.getServiceData(BleConstants.serviceParcelUuid());
        if (data == null || data.length != 8) {
            return;
        }
        String token = BleConstants.bytesToHex(data);
        AttendanceSessionDtos.BleHitDto hit = new AttendanceSessionDtos.BleHitDto();
        hit.token = token;
        hit.rssi = result.getRssi();
        hit.ageMs = Math.max(0L, System.currentTimeMillis() - scanStartMs);
        hitsByToken.put(token, hit);
    }

    private static AttendanceSessionDtos.BlePayload unavailablePayload() {
        AttendanceSessionDtos.BlePayload payload = new AttendanceSessionDtos.BlePayload();
        payload.scanStatus = "UNAVAILABLE";
        payload.hits = Collections.emptyList();
        return payload;
    }
}
