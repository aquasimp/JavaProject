package com.xnacro.hazri.domain;

/**
 * Explicit UI state machine for the student Mark Attendance workflow (§10.2).
 */
public enum MarkState {
    IDLE,
    CHECKING_PERMISSIONS,
    READY,
    COLLECTING,
    AWAITING_BIOMETRIC,
    SUBMITTING,
    DONE,
    ERROR
}
