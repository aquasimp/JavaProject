package com.xnacro.hazri.core.geo;

import com.xnacro.hazri.core.model.SecurityLevel;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.rules.VerificationPolicy;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes the Session Security Meter level (HIGH, MEDIUM, LOW) and human-readable reasons
 * shown to a teacher before opening a session (§5.1).
 */
public final class SessionSecurityEvaluator {

    public record Assessment(SecurityLevel level, List<String> reasons) {
    }

    private SessionSecurityEvaluator() {
    }

    public static Assessment evaluate(
            boolean bleEnabled,
            int wifiBaselineApCount,
            boolean calibratedRoom,
            double anchorAccuracyM,
            OtpMode otpMode,
            VerificationPolicy policy
    ) {
        List<String> reasons = new ArrayList<>();
        boolean hasRoomProof = bleEnabled || wifiBaselineApCount >= policy.wifiMinBaselineAps();

        if (bleEnabled) {
            reasons.add("BLE room beacon enabled");
        }
        if (wifiBaselineApCount >= policy.wifiMinBaselineAps()) {
            reasons.add("Wi-Fi room fingerprint baseline active (" + wifiBaselineApCount + " APs)");
        }
        if (calibratedRoom) {
            reasons.add("Calibrated classroom coordinates");
        } else if (anchorAccuracyM <= policy.anchorStrongAccuracyM()) {
            reasons.add("Strong GPS anchor");
        } else {
            reasons.add("Weak GPS anchor accuracy");
        }
        if (otpMode == OtpMode.STATIC) {
            reasons.add("Static OTP selected (weaker than rotating code)");
        } else {
            reasons.add("Rotating HMAC OTP enabled");
        }

        SecurityLevel level;
        if (hasRoomProof) {
            level = SecurityLevel.HIGH;
        } else if (otpMode == OtpMode.ROTATING
                && (calibratedRoom || anchorAccuracyM <= policy.anchorStrongAccuracyM())) {
            level = SecurityLevel.MEDIUM;
        } else {
            level = SecurityLevel.LOW;
        }
        return new Assessment(level, List.copyOf(reasons));
    }
}
