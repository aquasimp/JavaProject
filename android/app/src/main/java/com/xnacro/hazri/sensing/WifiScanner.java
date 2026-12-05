package com.xnacro.hazri.sensing;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;

import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads surrounding Wi-Fi BSSID scan results without requiring active Wi-Fi association (§5.2, §10.4).
 */
public final class WifiScanner {

    private static final long MAX_SCAN_AGE_MS = 120_000L;

    private final Context context;

    public WifiScanner(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean canScan() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    public List<AttendanceSessionDtos.WifiScanDto> scanVisibleNetworks() {
        if (!canScan()) {
            return Collections.emptyList();
        }
        WifiManager wm = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        if (wm == null) {
            return Collections.emptyList();
        }
        try {
            wm.startScan();
        } catch (Exception ignored) {
            // Android throttles startScan; cached OS results below remain valid within age window.
        }
        List<ScanResult> raw = wm.getScanResults();
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        long nowElapsedUs = SystemClock.elapsedRealtime() * 1000L;
        List<AttendanceSessionDtos.WifiScanDto> out = new ArrayList<>();
        for (ScanResult sr : raw) {
            if (sr == null || sr.BSSID == null || sr.BSSID.isEmpty()) {
                continue;
            }
            long ageMs = Math.max(0L, (nowElapsedUs - sr.timestamp) / 1000L);
            if (ageMs <= MAX_SCAN_AGE_MS) {
                AttendanceSessionDtos.WifiScanDto dto = new AttendanceSessionDtos.WifiScanDto();
                dto.bssid = sr.BSSID;
                dto.rssiDbm = sr.level;
                dto.ageMs = ageMs;
                out.add(dto);
            }
        }
        return out;
    }

    public List<CourseRoomDtos.RawWifiScan> scanForCalibration() {
        List<AttendanceSessionDtos.WifiScanDto> scans = scanVisibleNetworks();
        List<CourseRoomDtos.RawWifiScan> list = new ArrayList<>(scans.size());
        for (AttendanceSessionDtos.WifiScanDto s : scans) {
            list.add(new CourseRoomDtos.RawWifiScan(s.bssid, s.rssiDbm));
        }
        return list;
    }
}
