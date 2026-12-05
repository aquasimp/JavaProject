package com.xnacro.hazri.core.otp;

import com.xnacro.hazri.core.crypto.ConstantTime;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Locale;

/**
 * Derives and verifies rotating 8-byte (16-hex-char) Bluetooth LE beacon tokens from the session secret.
 */
public final class BleTokenGenerator {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private BleTokenGenerator() {
    }

    /**
     * Generates the 8-byte BLE token as lowercase hex for the time step containing {@code at}.
     */
    public static String tokenHex(byte[] sessionSecret, Instant at, int stepSeconds) {
        long step = Math.floorDiv(at.getEpochSecond(), stepSeconds);
        return tokenHexForStep(sessionSecret, step);
    }

    public static String tokenHexForStep(byte[] sessionSecret, long step) {
        if (sessionSecret == null || sessionSecret.length < 16) {
            throw new IllegalArgumentException("Session secret must be at least 16 bytes");
        }
        byte[] input = ("BLE|" + step).getBytes(StandardCharsets.UTF_8);
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(sessionSecret, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(input);
            StringBuilder hex = new StringBuilder(16);
            for (int i = 0; i < 8; i++) {
                hex.append(String.format(Locale.ROOT, "%02x", digest[i] & 0xFF));
            }
            return hex.toString();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 unavailable", ex);
        }
    }

    /**
     * Verifies a scanned BLE token against the current step and {@code acceptPreviousSteps} prior steps.
     */
    public static boolean matches(
            byte[] sessionSecret,
            String candidateHex,
            Instant at,
            int stepSeconds,
            int acceptPreviousSteps
    ) {
        if (candidateHex == null || candidateHex.isBlank()) {
            return false;
        }
        String normalized = candidateHex.trim().toLowerCase(Locale.ROOT);
        long currentStep = Math.floorDiv(at.getEpochSecond(), stepSeconds);
        boolean matched = false;
        for (int i = 0; i <= acceptPreviousSteps; i++) {
            String expected = tokenHexForStep(sessionSecret, currentStep - i);
            if (ConstantTime.equals(expected, normalized)) {
                matched = true;
            }
        }
        return matched;
    }
}
