package com.xnacro.hazri.core.model;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Complete immutable snapshot passed into {@code VerificationPipeline}.
 * Built by the server (from DB + request) or by simulation fixtures using the Builder pattern.
 */
public final class VerificationContext {

    private final Instant evaluatedAt;
    private final SecurityMode securityMode;
    private final SessionConfig session;

    private final String studentId;
    private final boolean studentEnrolled;
    private final AttendanceStatus existingAttendanceStatus;

    private final boolean challengeFound;
    private final boolean challengeMatchesBinding;
    private final boolean challengeConsumed;
    private final Instant challengeIssuedAt;
    private final Instant challengeExpiresAt;
    private final String expectedNonce;
    private final String submittedNonce;

    private final DeviceBindingState deviceBindingState;
    private final boolean deviceKeyMatchesToken;
    private final byte[] boundPublicKeyDer;
    private final byte[] signedPayloadBytes;
    private final byte[] signatureDerBytes;

    private final boolean strongBiometricUsed;
    private final boolean credentialFallbackUsed;
    private final boolean osPatchExpired;
    private final DeviceIntegrityFlags integrityFlags;

    private final String submittedOtp;
    private final int priorWrongOtpAttempts;

    private final List<LocationSample> locationSamples;
    private final BleScanStatus bleScanStatus;
    private final List<BleHit> bleHits;
    private final List<WifiScan> wifiScans;

    private final int sharedIpDistinctStudentsLast60s;
    private final int recentRejectionsInSession;

    private VerificationContext(Builder builder) {
        this.evaluatedAt = Objects.requireNonNull(builder.evaluatedAt, "evaluatedAt is required");
        this.securityMode = Objects.requireNonNull(builder.securityMode, "securityMode is required");
        this.session = Objects.requireNonNull(builder.session, "session is required");
        this.studentId = Objects.requireNonNull(builder.studentId, "studentId is required");
        this.studentEnrolled = builder.studentEnrolled;
        this.existingAttendanceStatus = builder.existingAttendanceStatus;

        this.challengeFound = builder.challengeFound;
        this.challengeMatchesBinding = builder.challengeMatchesBinding;
        this.challengeConsumed = builder.challengeConsumed;
        this.challengeIssuedAt = builder.challengeIssuedAt;
        this.challengeExpiresAt = builder.challengeExpiresAt;
        this.expectedNonce = builder.expectedNonce;
        this.submittedNonce = builder.submittedNonce;

        this.deviceBindingState = Objects.requireNonNull(builder.deviceBindingState, "deviceBindingState is required");
        this.deviceKeyMatchesToken = builder.deviceKeyMatchesToken;
        this.boundPublicKeyDer = cloneOrEmpty(builder.boundPublicKeyDer);
        this.signedPayloadBytes = cloneOrEmpty(builder.signedPayloadBytes);
        this.signatureDerBytes = cloneOrEmpty(builder.signatureDerBytes);

        this.strongBiometricUsed = builder.strongBiometricUsed;
        this.credentialFallbackUsed = builder.credentialFallbackUsed;
        this.osPatchExpired = builder.osPatchExpired;
        this.integrityFlags = builder.integrityFlags == null ? DeviceIntegrityFlags.clean() : builder.integrityFlags;

        this.submittedOtp = builder.submittedOtp;
        this.priorWrongOtpAttempts = builder.priorWrongOtpAttempts;
        this.locationSamples = List.copyOf(builder.locationSamples);
        this.bleScanStatus = builder.bleScanStatus;
        this.bleHits = List.copyOf(builder.bleHits);
        this.wifiScans = List.copyOf(builder.wifiScans);
        this.sharedIpDistinctStudentsLast60s = builder.sharedIpDistinctStudentsLast60s;
        this.recentRejectionsInSession = builder.recentRejectionsInSession;
    }

    private static byte[] cloneOrEmpty(byte[] input) {
        return input == null ? new byte[0] : Arrays.copyOf(input, input.length);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Instant evaluatedAt() { return evaluatedAt; }
    public SecurityMode securityMode() { return securityMode; }
    public SessionConfig session() { return session; }
    public String studentId() { return studentId; }
    public boolean isStudentEnrolled() { return studentEnrolled; }
    public AttendanceStatus existingAttendanceStatus() { return existingAttendanceStatus; }
    public boolean isChallengeFound() { return challengeFound; }
    public boolean isChallengeMatchesBinding() { return challengeMatchesBinding; }
    public boolean isChallengeConsumed() { return challengeConsumed; }
    public Instant challengeIssuedAt() { return challengeIssuedAt; }
    public Instant challengeExpiresAt() { return challengeExpiresAt; }
    public String expectedNonce() { return expectedNonce; }
    public String submittedNonce() { return submittedNonce; }
    public DeviceBindingState deviceBindingState() { return deviceBindingState; }
    public boolean isDeviceKeyMatchesToken() { return deviceKeyMatchesToken; }
    public byte[] boundPublicKeyDer() { return boundPublicKeyDer.clone(); }
    public byte[] signedPayloadBytes() { return signedPayloadBytes.clone(); }
    public byte[] signatureDerBytes() { return signatureDerBytes.clone(); }
    public boolean isStrongBiometricUsed() { return strongBiometricUsed; }
    public boolean isCredentialFallbackUsed() { return credentialFallbackUsed; }
    public boolean isOsPatchExpired() { return osPatchExpired; }
    public DeviceIntegrityFlags integrityFlags() { return integrityFlags; }
    public String submittedOtp() { return submittedOtp; }
    public int priorWrongOtpAttempts() { return priorWrongOtpAttempts; }
    public List<LocationSample> locationSamples() { return locationSamples; }
    public BleScanStatus bleScanStatus() { return bleScanStatus; }
    public List<BleHit> bleHits() { return bleHits; }
    public List<WifiScan> wifiScans() { return wifiScans; }
    public int sharedIpDistinctStudentsLast60s() { return sharedIpDistinctStudentsLast60s; }
    public int recentRejectionsInSession() { return recentRejectionsInSession; }

    public static final class Builder {
        private Instant evaluatedAt;
        private SecurityMode securityMode = SecurityMode.STRICT;
        private SessionConfig session;
        private String studentId;
        private boolean studentEnrolled = true;
        private AttendanceStatus existingAttendanceStatus;

        private boolean challengeFound = true;
        private boolean challengeMatchesBinding = true;
        private boolean challengeConsumed = false;
        private Instant challengeIssuedAt;
        private Instant challengeExpiresAt;
        private String expectedNonce;
        private String submittedNonce;

        private DeviceBindingState deviceBindingState = DeviceBindingState.ACTIVE;
        private boolean deviceKeyMatchesToken = true;
        private byte[] boundPublicKeyDer;
        private byte[] signedPayloadBytes;
        private byte[] signatureDerBytes;

        private boolean strongBiometricUsed = true;
        private boolean credentialFallbackUsed = false;
        private boolean osPatchExpired = false;
        private DeviceIntegrityFlags integrityFlags = DeviceIntegrityFlags.clean();

        private String submittedOtp;
        private int priorWrongOtpAttempts = 0;

        private List<LocationSample> locationSamples = List.of();
        private BleScanStatus bleScanStatus = BleScanStatus.COMPLETED;
        private List<BleHit> bleHits = List.of();
        private List<WifiScan> wifiScans = List.of();

        private int sharedIpDistinctStudentsLast60s = 1;
        private int recentRejectionsInSession = 0;

        public Builder evaluatedAt(Instant evaluatedAt) { this.evaluatedAt = evaluatedAt; return this; }
        public Builder securityMode(SecurityMode securityMode) { this.securityMode = securityMode; return this; }
        public Builder session(SessionConfig session) { this.session = session; return this; }
        public Builder studentId(String studentId) { this.studentId = studentId; return this; }
        public Builder studentEnrolled(boolean studentEnrolled) { this.studentEnrolled = studentEnrolled; return this; }
        public Builder existingAttendanceStatus(AttendanceStatus existingAttendanceStatus) {
            this.existingAttendanceStatus = existingAttendanceStatus;
            return this;
        }
        public Builder challengeFound(boolean challengeFound) { this.challengeFound = challengeFound; return this; }
        public Builder challengeMatchesBinding(boolean challengeMatchesBinding) {
            this.challengeMatchesBinding = challengeMatchesBinding;
            return this;
        }
        public Builder challengeConsumed(boolean challengeConsumed) { this.challengeConsumed = challengeConsumed; return this; }
        public Builder challengeIssuedAt(Instant challengeIssuedAt) { this.challengeIssuedAt = challengeIssuedAt; return this; }
        public Builder challengeExpiresAt(Instant challengeExpiresAt) { this.challengeExpiresAt = challengeExpiresAt; return this; }
        public Builder expectedNonce(String expectedNonce) { this.expectedNonce = expectedNonce; return this; }
        public Builder submittedNonce(String submittedNonce) { this.submittedNonce = submittedNonce; return this; }
        public Builder deviceBindingState(DeviceBindingState deviceBindingState) {
            this.deviceBindingState = deviceBindingState;
            return this;
        }
        public Builder deviceKeyMatchesToken(boolean deviceKeyMatchesToken) {
            this.deviceKeyMatchesToken = deviceKeyMatchesToken;
            return this;
        }
        public Builder boundPublicKeyDer(byte[] boundPublicKeyDer) { this.boundPublicKeyDer = boundPublicKeyDer; return this; }
        public Builder signedPayloadBytes(byte[] signedPayloadBytes) { this.signedPayloadBytes = signedPayloadBytes; return this; }
        public Builder signatureDerBytes(byte[] signatureDerBytes) { this.signatureDerBytes = signatureDerBytes; return this; }
        public Builder strongBiometricUsed(boolean strongBiometricUsed) { this.strongBiometricUsed = strongBiometricUsed; return this; }
        public Builder credentialFallbackUsed(boolean credentialFallbackUsed) {
            this.credentialFallbackUsed = credentialFallbackUsed;
            return this;
        }
        public Builder osPatchExpired(boolean osPatchExpired) { this.osPatchExpired = osPatchExpired; return this; }
        public Builder integrityFlags(DeviceIntegrityFlags integrityFlags) { this.integrityFlags = integrityFlags; return this; }
        public Builder submittedOtp(String submittedOtp) { this.submittedOtp = submittedOtp; return this; }
        public Builder priorWrongOtpAttempts(int priorWrongOtpAttempts) { this.priorWrongOtpAttempts = priorWrongOtpAttempts; return this; }
        public Builder locationSamples(List<LocationSample> locationSamples) {
            this.locationSamples = locationSamples == null ? List.of() : locationSamples;
            return this;
        }
        public Builder bleScanStatus(BleScanStatus bleScanStatus) {
            this.bleScanStatus = bleScanStatus == null ? BleScanStatus.UNAVAILABLE : bleScanStatus;
            return this;
        }
        public Builder bleHits(List<BleHit> bleHits) {
            this.bleHits = bleHits == null ? List.of() : bleHits;
            return this;
        }
        public Builder wifiScans(List<WifiScan> wifiScans) {
            this.wifiScans = wifiScans == null ? List.of() : wifiScans;
            return this;
        }
        public Builder sharedIpDistinctStudentsLast60s(int count) {
            this.sharedIpDistinctStudentsLast60s = count;
            return this;
        }
        public Builder recentRejectionsInSession(int count) {
            this.recentRejectionsInSession = count;
            return this;
        }

        public VerificationContext build() {
            return new VerificationContext(this);
        }
    }
}
