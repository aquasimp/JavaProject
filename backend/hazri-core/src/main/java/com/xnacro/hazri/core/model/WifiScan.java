package com.xnacro.hazri.core.model;

import java.util.Objects;

/**
 * Single hashed Wi-Fi access point observation used for room fingerprint matching.
 */
public record WifiScan(String hashedBssid, int rssiDbm, long ageMs) {

    public WifiScan {
        Objects.requireNonNull(hashedBssid, "hashedBssid is required");
        if (hashedBssid.isBlank()) {
            throw new IllegalArgumentException("hashedBssid must not be blank");
        }
        if (rssiDbm < -127 || rssiDbm > 0) {
            throw new IllegalArgumentException("rssiDbm out of realistic range [-127, 0]");
        }
        if (ageMs < 0L) {
            throw new IllegalArgumentException("ageMs must be non-negative");
        }
    }
}
