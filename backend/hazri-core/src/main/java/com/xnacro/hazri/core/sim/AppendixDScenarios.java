package com.xnacro.hazri.core.sim;

import com.xnacro.hazri.core.geo.RoomAnchorValidator;
import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.BleHit;
import com.xnacro.hazri.core.model.BleScanStatus;
import com.xnacro.hazri.core.model.DeviceBindingState;
import com.xnacro.hazri.core.model.DeviceIntegrityFlags;
import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.LocationSample;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.Result;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.SessionWindow;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.model.VerificationDecision;
import com.xnacro.hazri.core.otp.BleTokenGenerator;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.otp.RotatingOtpStrategy;
import com.xnacro.hazri.core.rules.VerificationPipeline;
import com.xnacro.hazri.core.rules.VerificationPolicy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic test-vector fixtures for all 19 adversarial and edge-case scenarios in Appendix D.
 * Shared by JUnit 5 verification tests and {@link SimulationMain}.
 */
public final class AppendixDScenarios {

    /**
     * Executable scenario returning an evaluation result that tests and CLI can inspect uniformly.
     */
    public record ScenarioCase(
            int number,
            String description,
            AttendanceStatus expectedStatus,
            Integer expectedRiskScore,
            ReasonCode expectedReasonCode,
            java.util.function.Supplier<VerificationDecision> runner
    ) {
        public boolean matches(VerificationDecision actual) {
            if (actual.status() != expectedStatus) {
                return false;
            }
            if (expectedRiskScore != null && actual.riskScore().value() != expectedRiskScore) {
                return false;
            }
            if (expectedReasonCode != null && !actual.reasonCodes().contains(expectedReasonCode)) {
                return false;
            }
            return true;
        }
    }

    private static final GeoPoint CLASSROOM = new GeoPoint(24.9200000, 86.2200000);
    private static final GeoPoint HOSTEL = new GeoPoint(24.9230000, 86.2200000); // ~334 m away
    private static final GeoPoint EDGE_DRIFT = new GeoPoint(24.9206300, 86.2200000); // ~70 m away

    private static final byte[] SESSION_SECRET = "0123456789ABCDEF0123456789ABCDEF".getBytes(StandardCharsets.UTF_8);
    private static final Instant OPENED_AT = Instant.parse("2026-10-01T09:00:00Z");
    private static final Instant LATE_AFTER = Instant.parse("2026-10-01T09:05:00Z");
    private static final Instant CLOSES_AT = Instant.parse("2026-10-01T09:10:00Z");
    private static final Instant CHALLENGE_AT = Instant.parse("2026-10-01T09:01:00Z");
    private static final Instant ON_TIME = Instant.parse("2026-10-01T09:01:10Z");
    private static final Instant LATE_TIME = Instant.parse("2026-10-01T09:06:10Z");
    private static final Instant AFTER_CLOSE = Instant.parse("2026-10-01T09:11:00Z");

    private AppendixDScenarios() {
    }

    public static List<ScenarioCase> all(VerificationPolicy policy) {
        Objects.requireNonNull(policy, "policy is required");
        VerificationPipeline pipeline = VerificationPipeline.defaultPipeline(policy);
        KeyPair studentKey = generateP256KeyPair();
        KeyPair attackerKey = generateP256KeyPair();

        SessionConfig baseSession = SessionConfig.builder()
                .sessionId("sess-oops-101")
                .open(true)
                .closed(false)
                .window(new SessionWindow(OPENED_AT, LATE_AFTER, CLOSES_AT))
                .otpMode(OtpMode.ROTATING)
                .otpStepSeconds(30)
                .sessionSecret(SESSION_SECRET)
                .anchor(CLASSROOM)
                .anchorAccuracyM(10.0)
                .calibratedRoom(true)
                .radiusM(50.0)
                .hardRejectRadiusM(120.0)
                .bleEnabled(true)
                .build();

        RotatingOtpStrategy otpStrategy = new RotatingOtpStrategy(SESSION_SECRET, 30);
        String onTimeOtp = otpStrategy.currentCode(ON_TIME);
        String lateOtp = otpStrategy.currentCode(LATE_TIME);
        String bleOnTime = BleTokenGenerator.tokenHex(SESSION_SECRET, ON_TIME, 30);
        String bleLate = BleTokenGenerator.tokenHex(SESSION_SECRET, LATE_TIME, 30);

        byte[] payload = "{\"v\":1,\"sessionId\":\"sess-oops-101\",\"nonce\":\"n-1\"}".getBytes(StandardCharsets.UTF_8);
        byte[] validSig = sign(studentKey, payload);
        byte[] attackerSig = sign(attackerKey, payload);
        byte[] tamperedPayload = "{\"v\":1,\"sessionId\":\"sess-oops-101\",\"nonce\":\"tampered\"}".getBytes(StandardCharsets.UTF_8);

        List<ScenarioCase> scenarios = new ArrayList<>();

        // 1. Honest student inside room
        scenarios.add(new ScenarioCase(1, "Honest student inside the room, all proofs pass",
                AttendanceStatus.PRESENT, 0, null,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -62, 400))).build())));

        // 2. Late but inside window (challenge issued shortly before late submission)
        scenarios.add(new ScenarioCase(2, "Same, after lateAfter and inside window",
                AttendanceStatus.LATE, 0, null,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, LATE_TIME, lateOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleLate, -64, 500)))
                        .challengeIssuedAt(LATE_TIME.minusSeconds(10))
                        .challengeExpiresAt(LATE_TIME.plusSeconds(50))
                        .build())));

        // 3. Hostel student (~334 m away) with forwarded valid OTP
        scenarios.add(new ScenarioCase(3, "Hostel student (~300m away) with forwarded OTP",
                AttendanceStatus.REJECTED, null, ReasonCode.LOCATION_OUTSIDE,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(HOSTEL, 10.0, false), BleScanStatus.COMPLETED, List.of()).build())));

        // 4. Hostel student with mock-location pointing at classroom
        scenarios.add(new ScenarioCase(4, "Hostel student with mock-location app pointing at classroom",
                AttendanceStatus.REJECTED, null, ReasonCode.MOCK_LOCATION,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, true), BleScanStatus.COMPLETED, List.of()).build())));

        // 5. Hostel student, mock flag hidden, jittered fake GPS at classroom, BLE not heard
        scenarios.add(new ScenarioCase(5, "Mock flag hidden, fake GPS at classroom, BLE not heard",
                AttendanceStatus.PENDING_REVIEW, 60, ReasonCode.ROOM_PROOF_FAILED,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED, List.of()).build())));

        // 6. Friend logs into student's account on friend's own phone
        scenarios.add(new ScenarioCase(6, "Friend logs into student's account on own phone",
                AttendanceStatus.REJECTED, null, ReasonCode.DEVICE_NOT_BOUND,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300)))
                        .deviceKeyMatchesToken(false)
                        .build())));

        // 7. Request signed with different key or payload edited after signing
        scenarios.add(new ScenarioCase(7, "Signed with different key or payload edited after signing",
                AttendanceStatus.REJECTED, null, ReasonCode.SIGNATURE_INVALID,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, tamperedPayload, attackerSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300))).build())));

        // 8. Captured valid request replayed (challenge already consumed)
        scenarios.add(new ScenarioCase(8, "Captured valid request replayed",
                AttendanceStatus.REJECTED, null, ReasonCode.CHALLENGE_REUSED,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300)))
                        .challengeConsumed(true)
                        .build())));

        // 9. Five wrong OTPs in a row, then the correct one
        scenarios.add(new ScenarioCase(9, "Five wrong OTPs in a row, then the correct one",
                AttendanceStatus.REJECTED, null, ReasonCode.OTP_LOCKED,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300)))
                        .priorWrongOtpAttempts(5)
                        .build())));

        // 10. OTP from two steps ago
        String twoStepsAgoOtp = otpStrategy.currentCode(ON_TIME.minusSeconds(60));
        scenarios.add(new ScenarioCase(10, "OTP from two steps ago",
                AttendanceStatus.REJECTED, null, ReasonCode.OTP_INVALID,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, twoStepsAgoOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300))).build())));

        // 11. Student not enrolled
        scenarios.add(new ScenarioCase(11, "Student not enrolled in the course",
                AttendanceStatus.REJECTED, null, ReasonCode.NOT_ENROLLED,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300)))
                        .studentEnrolled(false)
                        .build())));

        // 12. Marking after session closed
        SessionConfig closedSession = SessionConfig.builder()
                .sessionId("sess-oops-101")
                .open(false)
                .closed(true)
                .window(new SessionWindow(OPENED_AT, LATE_AFTER, CLOSES_AT))
                .otpMode(OtpMode.ROTATING)
                .otpStepSeconds(30)
                .sessionSecret(SESSION_SECRET)
                .anchor(CLASSROOM)
                .radiusM(50.0)
                .hardRejectRadiusM(120.0)
                .bleEnabled(true)
                .build();
        scenarios.add(new ScenarioCase(12, "Marking after the session closed",
                AttendanceStatus.REJECTED, null, ReasonCode.SESSION_CLOSED,
                () -> pipeline.evaluate(baseContext(closedSession, studentKey, payload, validSig, AFTER_CLOSE, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300))).build())));

        // 13. Indoor GPS drift ~70 m, BLE token heard -> PRESENT risk 10
        scenarios.add(new ScenarioCase(13, "Indoor GPS drift (~70 m), BLE token heard",
                AttendanceStatus.PRESENT, 10, ReasonCode.LOCATION_UNCERTAIN,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(EDGE_DRIFT, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -68, 300))).build())));

        // 14. Indoor GPS drift ~70 m, BLE token not heard -> REJECTED RISK_TOO_HIGH (40 + 60 = 100)
        scenarios.add(new ScenarioCase(14, "Same drift (~70 m), BLE token not heard",
                AttendanceStatus.REJECTED, 100, ReasonCode.RISK_TOO_HIGH,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(EDGE_DRIFT, 8.0, false), BleScanStatus.COMPLETED, List.of()).build())));

        // 15. Genuine student with Bluetooth switched off -> PENDING_REVIEW risk 60 (ROOM_PROOF_UNAVAILABLE)
        scenarios.add(new ScenarioCase(15, "Genuine student with Bluetooth switched off",
                AttendanceStatus.PENDING_REVIEW, 60, ReasonCode.ROOM_PROOF_UNAVAILABLE,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.UNAVAILABLE, List.of()).build())));

        // 16. Student submits twice -> same outcome + ALREADY_MARKED
        scenarios.add(new ScenarioCase(16, "Student submits twice (idempotent)",
                AttendanceStatus.PRESENT, 0, ReasonCode.ALREADY_MARKED,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -62, 400)))
                        .existingAttendanceStatus(AttendanceStatus.PRESENT)
                        .build())));

        // 17. Teacher starts a session from outside the room's geofence -> TEACHER_NOT_AT_ROOM
        scenarios.add(new ScenarioCase(17, "Teacher starts session from outside room geofence",
                AttendanceStatus.REJECTED, 0, ReasonCode.TEACHER_NOT_AT_ROOM,
                () -> {
                    Result<GeoPoint> check = RoomAnchorValidator.validateTeacherInRoom(
                            HOSTEL, 10.0, CLASSROOM, 50.0, policy);
                    ReasonCode code = check.errorCode().orElseThrow();
                    return new VerificationDecision(
                            AttendanceStatus.REJECTED,
                            com.xnacro.hazri.core.model.RiskScore.ZERO,
                            List.of(code),
                            code.getStudentHint(),
                            "Teacher anchor outside room",
                            code.isRetryable()
                    );
                }));

        // 18. Otherwise-perfect submission 800 ms after challenge issued -> PRESENT risk 20 (TIMING_SUSPICIOUS)
        Instant tooFast = CHALLENGE_AT.plusMillis(800);
        String fastOtp = otpStrategy.currentCode(tooFast);
        String fastBle = BleTokenGenerator.tokenHex(SESSION_SECRET, tooFast, 30);
        scenarios.add(new ScenarioCase(18, "Submission 800 ms after challenge issued",
                AttendanceStatus.PRESENT, 20, ReasonCode.TIMING_SUSPICIOUS,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, tooFast, fastOtp,
                        jitteredSamples(CLASSROOM, 8.0, false), BleScanStatus.COMPLETED,
                        List.of(new BleHit(fastBle, -60, 200))).build())));

        // 19. DEMO mode: mock flag on emulator, everything else perfect -> PRESENT risk 30
        scenarios.add(new ScenarioCase(19, "DEMO mode: mock flag on emulator, rest valid",
                AttendanceStatus.PRESENT, 30, ReasonCode.MOCK_LOCATION,
                () -> pipeline.evaluate(baseContext(baseSession, studentKey, payload, validSig, ON_TIME, onTimeOtp,
                        jitteredSamples(CLASSROOM, 8.0, true), BleScanStatus.COMPLETED,
                        List.of(new BleHit(bleOnTime, -60, 300)))
                        .securityMode(SecurityMode.DEMO)
                        .build())));

        return List.copyOf(scenarios);
    }

    private static VerificationContext.Builder baseContext(
            SessionConfig session,
            KeyPair studentKey,
            byte[] payload,
            byte[] sig,
            Instant evaluatedAt,
            String otp,
            List<LocationSample> samples,
            BleScanStatus bleStatus,
            List<BleHit> bleHits
    ) {
        return VerificationContext.builder()
                .evaluatedAt(evaluatedAt)
                .securityMode(SecurityMode.STRICT)
                .session(session)
                .studentId("stu-001")
                .studentEnrolled(true)
                .challengeFound(true)
                .challengeMatchesBinding(true)
                .challengeConsumed(false)
                .challengeIssuedAt(CHALLENGE_AT)
                .challengeExpiresAt(CHALLENGE_AT.plusSeconds(60))
                .expectedNonce("nonce-abc")
                .submittedNonce("nonce-abc")
                .deviceBindingState(DeviceBindingState.ACTIVE)
                .deviceKeyMatchesToken(true)
                .boundPublicKeyDer(studentKey.getPublic().getEncoded())
                .signedPayloadBytes(payload)
                .signatureDerBytes(sig)
                .strongBiometricUsed(true)
                .integrityFlags(DeviceIntegrityFlags.clean())
                .submittedOtp(otp)
                .priorWrongOtpAttempts(0)
                .locationSamples(samples)
                .bleScanStatus(bleStatus)
                .bleHits(bleHits);
    }

    private static List<LocationSample> jitteredSamples(GeoPoint center, double accuracyM, boolean mock) {
        return List.of(
                new LocationSample(center.latitude() + 0.000010, center.longitude() - 0.000008,
                        accuracyM, 2000L, mock, "fused", 1_000_000_000L),
                new LocationSample(center.latitude() - 0.000006, center.longitude() + 0.000010,
                        accuracyM + 1.5, 1000L, mock, "fused", 2_500_000_000L),
                new LocationSample(center.latitude() + 0.000004, center.longitude() + 0.000005,
                        accuracyM + 0.8, 300L, mock, "fused", 4_000_000_000L)
        );
    }

    private static KeyPair generateP256KeyPair() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(new ECGenParameterSpec("secp256r1"));
            return kpg.generateKeyPair();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("EC P-256 unavailable", ex);
        }
    }

    private static byte[] sign(KeyPair keyPair, byte[] data) {
        try {
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initSign(keyPair.getPrivate());
            sig.update(data);
            return sig.sign();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Signing failed", ex);
        }
    }
}
