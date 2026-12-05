package com.xnacro.hazri.server.device;

/**
 * Adapter result normalizing hardware or demo attestation inspection into a clean domain summary (§8).
 */
public record AttestationResult(
        boolean valid,
        DeviceTrustLevel trustLevel,
        boolean strongBiometricRequired,
        boolean credentialFallbackUsed,
        boolean osPatchExpired,
        String summaryJson,
        String failureReason
) {
    public static AttestationResult failed(String reason) {
        return new AttestationResult(false, DeviceTrustLevel.HARDWARE, false, false, false, "{}", reason);
    }
}
