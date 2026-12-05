package com.xnacro.hazri.core.model;

import java.util.Objects;

/**
 * Bluetooth Low Energy beacon observation reported by the student app.
 */
public record BleHit(String tokenHex, int rssiDbm, long ageMs) {

    public BleHit {
        Objects.requireNonNull(tokenHex, "tokenHex is required");
        if (tokenHex.isBlank()) {
            throw new IllegalArgumentException("tokenHex must not be blank");
        }
        if (rssiDbm < -127 || rssiDbm > 20) {
            throw new IllegalArgumentException("rssiDbm out of realistic range [-127, 20]");
        }
        if (ageMs < 0L) {
            throw new IllegalArgumentException("ageMs must be non-negative");
        }
    }
}
