package com.xnacro.hazri.core.model;

/**
 * Computed assurance level displayed to the teacher before opening an attendance session.
 */
public enum SecurityLevel {
    /** Room-level proof (BLE beacon and/or Wi-Fi fingerprint) is enabled. */
    HIGH,
    /** GPS-only with a strong anchor (accuracy <= 30 m or calibrated room) and rotating OTP. */
    MEDIUM,
    /** GPS-only with a weaker anchor or static OTP; teacher is warned before starting. */
    LOW
}
