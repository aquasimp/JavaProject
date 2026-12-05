package com.xnacro.hazri.core.model;

/**
 * Reason codes emitted by verification rules, rate limiters, and session lifecycle guards.
 * Each code carries its failure class, retryability, and a generic anti-oracle student hint.
 */
public enum ReasonCode {
    SESSION_NOT_OPEN(FailureClass.HARD, false, "This class isn't taking attendance right now."),
    SESSION_CLOSED(FailureClass.HARD, false, "This class isn't taking attendance right now."),
    NOT_ENROLLED(FailureClass.HARD, false, "You're not enrolled in this course. Please contact your teacher."),
    OTP_INVALID(FailureClass.HARD, true, "That code didn't work. Check the current code and try again."),
    OTP_LOCKED(FailureClass.HARD, false, "Too many tries. Please ask your teacher."),
    CHALLENGE_INVALID(FailureClass.HARD, false, "Something went wrong. Please start again."),
    CHALLENGE_REUSED(FailureClass.HARD, false, "Something went wrong. Please start again."),
    CHALLENGE_EXPIRED(FailureClass.HARD, true, "That took too long. Please try again."),
    SIGNATURE_INVALID(FailureClass.HARD, false, "We couldn't verify this request from your phone."),
    DEVICE_NOT_BOUND(FailureClass.HARD, false, "This phone isn't registered for your account."),
    DEVICE_PENDING_APPROVAL(FailureClass.HARD, false, "This phone isn't registered for your account."),
    DEVICE_REVOKED(FailureClass.HARD, false, "This phone isn't registered for your account."),
    ATTESTATION_FAILED(FailureClass.HARD, false, "This phone can't be verified as secure."),
    BIOMETRIC_REQUIRED(FailureClass.HARD, true, "Please confirm with your fingerprint or face."),
    MOCK_LOCATION(FailureClass.HARD, false, "Turn off any fake-location apps and try again."),
    LOCATION_INSUFFICIENT(FailureClass.HARD, true, "We couldn't get a good location. Turn on high-accuracy location and try again."),
    LOCATION_OUTSIDE(FailureClass.HARD, false, "You don't seem to be in the classroom."),
    LOCATION_UNCERTAIN(FailureClass.SOFT, false, "Move closer to the classroom and try again."),
    LOCATION_IMPLAUSIBLE(FailureClass.SOFT, false, "Move closer to the classroom and try again."),
    ROOM_PROOF_FAILED(FailureClass.SOFT, false, "Turn on Bluetooth and Wi-Fi, sit inside the room and try again."),
    ROOM_PROOF_UNAVAILABLE(FailureClass.SOFT, false, "Turn on Bluetooth and Wi-Fi, sit inside the room and try again."),
    ROOM_PROOF_WEAK(FailureClass.SOFT, false, "Turn on Bluetooth and Wi-Fi, sit inside the room and try again."),
    DEVICE_CREDENTIAL_USED(FailureClass.SOFT, false, "Please confirm with your fingerprint or face."),
    OTP_MULTIPLE_FAILURES(FailureClass.SOFT, false, "Check the current code carefully before submitting."),
    TIMING_SUSPICIOUS(FailureClass.SOFT, false, "Please wait a moment while sensors finish scanning."),
    SHARED_IP_CLUSTER(FailureClass.SOFT, false, "Sent to your teacher for confirmation."),
    DEV_OPTIONS_ON(FailureClass.SOFT, false, "Sent to your teacher for confirmation."),
    OLD_OS_PATCH(FailureClass.SOFT, false, "Sent to your teacher for confirmation."),
    RECENT_REJECTIONS(FailureClass.SOFT, false, "Sent to your teacher for confirmation."),
    RISK_TOO_HIGH(FailureClass.HARD, false, "We couldn't confirm you're in class. Please see your teacher."),
    NEEDS_REVIEW(FailureClass.INFO, false, "Sent to your teacher for confirmation."),
    RATE_LIMITED(FailureClass.HARD, true, "Too many attempts. Please wait a minute."),
    ALREADY_MARKED(FailureClass.INFO, false, "You're already marked for this class."),
    TEACHER_NOT_AT_ROOM(FailureClass.HARD, true, "You don't seem to be at this room. Move closer and try again.");

    public enum FailureClass {
        HARD,
        SOFT,
        INFO
    }

    private final FailureClass failureClass;
    private final boolean retryable;
    private final String studentHint;

    ReasonCode(FailureClass failureClass, boolean retryable, String studentHint) {
        this.failureClass = failureClass;
        this.retryable = retryable;
        this.studentHint = studentHint;
    }

    public FailureClass getFailureClass() {
        return failureClass;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public String getStudentHint() {
        return studentHint;
    }
}
