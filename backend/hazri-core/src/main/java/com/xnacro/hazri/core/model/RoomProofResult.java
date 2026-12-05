package com.xnacro.hazri.core.model;

import java.util.Objects;

/**
 * Outcome returned by a {@code RoomProofProvider} (BLE beacon or Wi-Fi fingerprint).
 */
public record RoomProofResult(
        String providerName,
        Status status,
        int riskPoints,
        ReasonCode reasonCode,
        String evidenceNote
) {
    public enum Status {
        PASS,
        WEAK,
        FAIL,
        UNAVAILABLE,
        NOT_APPLICABLE
    }

    public RoomProofResult {
        Objects.requireNonNull(providerName, "providerName is required");
        Objects.requireNonNull(status, "status is required");
        if (riskPoints < 0) {
            throw new IllegalArgumentException("riskPoints cannot be negative");
        }
        evidenceNote = evidenceNote == null ? "" : evidenceNote;
    }

    public static RoomProofResult pass(String providerName, String note) {
        return new RoomProofResult(providerName, Status.PASS, 0, null, note);
    }

    public static RoomProofResult notApplicable(String providerName) {
        return new RoomProofResult(providerName, Status.NOT_APPLICABLE, 0, null, "n/a");
    }
}
