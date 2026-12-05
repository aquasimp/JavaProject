package com.xnacro.hazri.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Live Session Security Meter calculator matching server {@code SessionSecurityEvaluator} (§5.1, §10.3).
 */
public final class SessionSecurityMeter {

    public enum Level {
        HIGH,
        MEDIUM,
        LOW
    }

    public static final class Assessment {
        public final Level level;
        public final List<String> reasons;

        public Assessment(Level level, List<String> reasons) {
            this.level = level;
            this.reasons = Collections.unmodifiableList(reasons);
        }
    }

    private SessionSecurityMeter() {
    }

    public static Assessment evaluate(
            boolean bleReady,
            int wifiApCount,
            boolean calibratedRoom,
            double anchorAccuracyM,
            String otpMode
    ) {
        List<String> reasons = new ArrayList<>();
        boolean hasRoomProof = bleReady || wifiApCount >= 3;
        if (bleReady) {
            reasons.add("BLE room beacon active");
        }
        if (wifiApCount >= 3) {
            reasons.add("Wi-Fi room fingerprint (" + wifiApCount + " APs)");
        }
        if (calibratedRoom) {
            reasons.add("Calibrated classroom anchor");
        } else if (anchorAccuracyM <= 30.0) {
            reasons.add("Strong GPS anchor (<= 30 m)");
        } else {
            reasons.add("Weak GPS anchor (> 30 m)");
        }

        boolean isStatic = "STATIC".equalsIgnoreCase(otpMode);
        if (isStatic) {
            reasons.add("Static OTP selected (weaker)");
        } else {
            reasons.add("Rotating HMAC OTP enabled");
        }

        Level level;
        if (hasRoomProof) {
            level = Level.HIGH;
        } else if (!isStatic && (calibratedRoom || anchorAccuracyM <= 30.0)) {
            level = Level.MEDIUM;
        } else {
            level = Level.LOW;
        }
        return new Assessment(level, reasons);
    }
}
