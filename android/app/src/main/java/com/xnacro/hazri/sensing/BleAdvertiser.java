package com.xnacro.hazri.sensing;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

/**
 * Advertises Hazri's rotating 8-byte room token inside a legacy 31-byte BLE packet (§5.3, §10.4).
 */
public final class BleAdvertiser {

    public interface StatusListener {
        void onStatusChanged(boolean advertising, String detail);
    }

    private final Context context;
    private BluetoothLeAdvertiser currentAdvertiser;
    private AdvertiseCallback currentCallback;

    public BleAdvertiser(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean isSupportedAndPermitted() {
        if (!hasAdvertisePermission()) {
            return false;
        }
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
        return adapter != null && adapter.isEnabled() && adapter.getBluetoothLeAdvertiser() != null;
    }

    public boolean hasAdvertisePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    public void startAdvertising(String tokenHex, StatusListener listener) {
        stopAdvertising();
        byte[] tokenBytes = BleConstants.hexToBytes(tokenHex);
        if (tokenBytes == null) {
            if (listener != null) {
                listener.onStatusChanged(false, "Invalid BLE token");
            }
            return;
        }
        if (!hasAdvertisePermission()) {
            if (listener != null) {
                listener.onStatusChanged(false, "Bluetooth advertise permission not granted");
            }
            return;
        }

        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
        BluetoothLeAdvertiser advertiser = adapter != null && adapter.isEnabled()
                ? adapter.getBluetoothLeAdvertiser() : null;
        if (advertiser == null) {
            if (listener != null) {
                listener.onStatusChanged(false, "BLE peripheral advertising unavailable on this device");
            }
            return;
        }

        // Legacy 31-byte constraint: flags (3B) + 128-bit service data header/UUID (18B) + 8B token = 29B <= 31B
        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW)
                .setConnectable(false)
                .build();
        AdvertiseData data = new AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceData(BleConstants.serviceParcelUuid(), tokenBytes)
                .build();

        currentAdvertiser = advertiser;
        currentCallback = new AdvertiseCallback() {
            @Override
            public void onStartSuccess(AdvertiseSettings settingsInEffect) {
                if (listener != null) {
                    listener.onStatusChanged(true, "BLE beacon active");
                }
            }

            @Override
            public void onStartFailure(int errorCode) {
                if (listener != null) {
                    listener.onStatusChanged(false, "BLE advertise failed (code " + errorCode + ")");
                }
            }
        };

        try {
            advertiser.startAdvertising(settings, data, currentCallback);
        } catch (Exception ex) {
            currentAdvertiser = null;
            currentCallback = null;
            if (listener != null) {
                listener.onStatusChanged(false, "BLE error: " + ex.getMessage());
            }
        }
    }

    @SuppressLint("MissingPermission")
    public void stopAdvertising() {
        if (currentAdvertiser != null && currentCallback != null) {
            try {
                if (hasAdvertisePermission()) {
                    currentAdvertiser.stopAdvertising(currentCallback);
                }
            } catch (Exception ignored) {
                // Safe cleanup.
            }
        }
        currentAdvertiser = null;
        currentCallback = null;
    }
}
