package com.xnacro.hazri.core.model;

/**
 * Attendance outcomes persisted in records or returned for rejected attempts.
 * Carries domain behaviour for percentage calculations and finality checks.
 */
public enum AttendanceStatus {
    PRESENT(true, true),
    LATE(true, true),
    ABSENT(false, true),
    EXCUSED(true, true),
    PENDING_REVIEW(false, false),
    REJECTED(false, false);

    private final boolean countsAsAttended;
    private final boolean recordedInRoster;

    AttendanceStatus(boolean countsAsAttended, boolean recordedInRoster) {
        this.countsAsAttended = countsAsAttended;
        this.recordedInRoster = recordedInRoster;
    }

    /**
     * Returns true if this status counts toward the student's attended total (PRESENT, LATE, EXCUSED).
     */
    public boolean countsAsAttended() {
        return countsAsAttended;
    }

    /**
     * Returns true if this status represents a roster attendance record rather than a transient rejection.
     */
    public boolean isRecordedInRoster() {
        return recordedInRoster;
    }
}
