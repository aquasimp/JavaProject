package com.xnacro.hazri.sensing;

import android.os.ParcelUuid;

import java.util.Locale;

/**
 * Shared BLE beacon service UUID and 8-byte token hex helpers matching backend {@code BleTokenGenerator}.
 */
public final class BleConstants {

    public static final String SERVICE_UUID_STRING = "8a730001-4861-7a72-6942-4c4500000001";

    private BleConstants() {
    }

    public static ParcelUuid serviceParcelUuid() {
        return ParcelUuid.fromString(SERVICE_UUID_STRING);
    }

    public static byte[] hexToBytes(String hex) {
        if (hex == null || hex.trim().length() != 16) {
            return null;
        }
        String clean = hex.trim();
        byte[] out = new byte[8];
        try {
            for (int i = 0; i < 8; i++) {
                int idx = i * 2;
                out[i] = (byte) Integer.parseInt(clean.substring(idx, idx + 2), 16);
            }
            return out;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static String bytesToHex(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
        }
        return sb.toString();
    }
}
