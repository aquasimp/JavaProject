package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.BleHit;
import com.xnacro.hazri.core.model.BleScanStatus;
import com.xnacro.hazri.core.model.DeviceBindingState;
import com.xnacro.hazri.core.model.DeviceIntegrityFlags;
import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.LocationSample;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.Result;
import com.xnacro.hazri.core.model.RiskScore;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.SessionWindow;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.model.VerificationDecision;
import com.xnacro.hazri.core.otp.BleTokenGenerator;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.otp.RotatingOtpStrategy;
import com.xnacro.hazri.core.sim.AppendixDScenarios;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class VerificationPipelineAppendixDTest {

    static Stream<AppendixDScenarios.ScenarioCase> appendixDScenarios() {
        return AppendixDScenarios.all(VerificationPolicy.defaults()).stream();
    }

    @ParameterizedTest(name = "Scenario {0}")
    @MethodSource("appendixDScenarios")
    void allAppendixDScenariosMatchExpectedVerdict(AppendixDScenarios.ScenarioCase scenario) {
        VerificationDecision decision = scenario.runner().get();
        assertThat(decision.status()).isEqualTo(scenario.expectedStatus());
        if (scenario.expectedRiskScore() != null) {
            assertThat(decision.riskScore().value()).isEqualTo(scenario.expectedRiskScore());
        }
        if (scenario.expectedReasonCode() != null) {
            assertThat(decision.reasonCodes()).contains(scenario.expectedReasonCode());
        }
    }

    @Test
    void coversRemainingSoftSignalsAndGateBranches() throws Exception {
        VerificationPolicy policy = VerificationPolicy.builder()
                .allowCredentialFallback(true)
                .build();
        VerificationPipeline pipeline = VerificationPipeline.defaultPipeline(policy);

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        byte[] payload = "{\"v\":1}".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(kp.getPrivate());
        signer.update(payload);
        byte[] sig = signer.sign();

        byte[] secret = "0123456789ABCDEF0123456789ABCDEF".getBytes(StandardCharsets.UTF_8);
        Instant open = Instant.parse("2026-10-01T09:00:00Z");
        Instant now = open.plusSeconds(40);
        GeoPoint room = new GeoPoint(24.9200, 86.2200);
        SessionConfig session = SessionConfig.builder()
                .sessionId("s-edge")
                .open(true)
                .window(new SessionWindow(open, open.plusSeconds(300), open.plusSeconds(600)))
                .otpMode(OtpMode.ROTATING)
                .otpStepSeconds(30)
                .sessionSecret(secret)
                .anchor(room)
                .bleEnabled(true)
                .build();

        String otp = new RotatingOtpStrategy(secret, 30).currentCode(now);
        String ble = BleTokenGenerator.tokenHex(secret, now, 30);

        // Soft signals combined: credential fallback (+25) + dev options (+10) + old OS patch (+10)
        // + shared IP (+15) + 1 recent rejection (+10) + 3 wrong OTPs (+10) = 80 -> PENDING_REVIEW
        VerificationContext ctx = VerificationContext.builder()
                .evaluatedAt(now)
                .securityMode(SecurityMode.STRICT)
                .session(session)
                .studentId("stu-1")
                .studentEnrolled(true)
                .challengeFound(true)
                .challengeMatchesBinding(true)
                .challengeIssuedAt(now.minusSeconds(5))
                .challengeExpiresAt(now.plusSeconds(55))
                .expectedNonce("n1")
                .submittedNonce("n1")
                .deviceBindingState(DeviceBindingState.ACTIVE)
                .deviceKeyMatchesToken(true)
                .boundPublicKeyDer(kp.getPublic().getEncoded())
                .signedPayloadBytes(payload)
                .signatureDerBytes(sig)
                .strongBiometricUsed(false)
                .credentialFallbackUsed(true)
                .osPatchExpired(true)
                .integrityFlags(new DeviceIntegrityFlags(false, false, false, true, true, false))
                .submittedOtp(otp)
                .priorWrongOtpAttempts(3)
                .locationSamples(List.of(
                        new LocationSample(24.920010, 86.220005, 8.0, 1000, false, "fused", 1_000_000_000L),
                        new LocationSample(24.920002, 86.219995, 9.0, 700, false, "fused", 2_000_000_000L),
                        new LocationSample(24.919995, 86.220008, 7.5, 400, false, "fused", 3_000_000_000L)
                ))
                .bleScanStatus(BleScanStatus.COMPLETED)
                .bleHits(List.of(new BleHit(ble, -60, 200)))
                .sharedIpDistinctStudentsLast60s(5)
                .recentRejectionsInSession(1)
                .build();

        VerificationDecision decision = pipeline.evaluate(ctx);
        assertThat(decision.status()).isEqualTo(AttendanceStatus.PENDING_REVIEW);
        assertThat(decision.riskScore()).isEqualTo(new RiskScore(80));
        assertThat(decision.reasonCodes()).contains(
                ReasonCode.DEVICE_CREDENTIAL_USED,
                ReasonCode.OTP_MULTIPLE_FAILURES,
                ReasonCode.DEV_OPTIONS_ON,
                ReasonCode.OLD_OS_PATCH,
                ReasonCode.SHARED_IP_CLUSTER,
                ReasonCode.RECENT_REJECTIONS
        );

        // Check Result<T> helper behaviour
        assertThat(Result.ok("x").map(String::length).orElseThrow()).isEqualTo(1);
    }

    @Test
    void coversDeviceStatesChallengesSpoofsAndWifiRoomProof() throws Exception {
        VerificationPolicy customPolicy = VerificationPolicy.builder()
                .otpDigits(6)
                .maxWrongOtpAttempts(5)
                .challengeTtlSeconds(60)
                .minDwellMillis(2000)
                .defaultRadiusM(50.0)
                .hardRejectRadiusM(120.0)
                .anchorMaxAccuracyM(50.0)
                .anchorStrongAccuracyM(30.0)
                .maxAcceptableAccuracyM(50.0)
                .accuracyCapM(25.0)
                .maxSampleAgeMs(15_000L)
                .minLocationSamples(3)
                .maxSpeedMps(8.0)
                .bleStepSeconds(30)
                .bleAcceptPreviousSteps(1)
                .bleMinRssi(-95)
                .wifiMinBaselineAps(3)
                .wifiPassSimilarity(0.35)
                .wifiFailSimilarity(0.15)
                .wifiMaxScanAgeMs(20_000L)
                .flagThreshold(40)
                .rejectThreshold(100)
                .allowCredentialFallback(false)
                .sharedIpClusterThreshold(5)
                .build();
        VerificationPipeline pipeline = VerificationPipeline.defaultPipeline(customPolicy);

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        byte[] payload = "{\"v\":1}".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(kp.getPrivate());
        signer.update(payload);
        byte[] sig = signer.sign();

        byte[] secret = "0123456789ABCDEF0123456789ABCDEF".getBytes(StandardCharsets.UTF_8);
        Instant open = Instant.parse("2026-10-01T09:00:00Z");
        Instant now = open.plusSeconds(40);
        GeoPoint room = new GeoPoint(24.9200, 86.2200);
        java.util.Map<String, Integer> wifiBaseline = java.util.Map.of("b1", -55, "b2", -65, "b3", -75);

        SessionConfig wifiSession = SessionConfig.builder()
                .sessionId("s-wifi")
                .open(true)
                .window(new SessionWindow(open, open.plusSeconds(300), open.plusSeconds(600)))
                .otpMode(OtpMode.ROTATING)
                .otpStepSeconds(30)
                .sessionSecret(secret)
                .anchor(room)
                .bleEnabled(false)
                .wifiBaseline(wifiBaseline)
                .build();

        String otp = new RotatingOtpStrategy(secret, 30).currentCode(now);

        VerificationContext.Builder base = VerificationContext.builder()
                .evaluatedAt(now)
                .securityMode(SecurityMode.STRICT)
                .session(wifiSession)
                .studentId("stu-1")
                .studentEnrolled(true)
                .challengeFound(true)
                .challengeMatchesBinding(true)
                .challengeIssuedAt(now.minusSeconds(5))
                .challengeExpiresAt(now.plusSeconds(55))
                .expectedNonce("n1")
                .submittedNonce("n1")
                .deviceBindingState(DeviceBindingState.ACTIVE)
                .deviceKeyMatchesToken(true)
                .boundPublicKeyDer(kp.getPublic().getEncoded())
                .signedPayloadBytes(payload)
                .signatureDerBytes(sig)
                .strongBiometricUsed(true)
                .submittedOtp(otp)
                .locationSamples(List.of(
                        new LocationSample(24.920010, 86.220005, 8.0, 1000, false, "fused", 1_000_000_000L),
                        new LocationSample(24.920002, 86.219995, 9.0, 700, false, "fused", 2_000_000_000L),
                        new LocationSample(24.919995, 86.220008, 7.5, 400, false, "fused", 3_000_000_000L)
                ))
                .wifiScans(List.of(
                        new com.xnacro.hazri.core.model.WifiScan("b1", -56, 500),
                        new com.xnacro.hazri.core.model.WifiScan("b2", -66, 500),
                        new com.xnacro.hazri.core.model.WifiScan("b3", -74, 500)
                ));

        // Wi-Fi room proof PASS
        assertThat(pipeline.evaluate(base.build()).status()).isEqualTo(AttendanceStatus.PRESENT);

        // Device states: PENDING, REVOKED, NONE
        assertThat(pipeline.evaluate(base.deviceBindingState(DeviceBindingState.PENDING).build()).reasonCodes())
                .contains(ReasonCode.DEVICE_PENDING_APPROVAL);
        assertThat(pipeline.evaluate(base.deviceBindingState(DeviceBindingState.REVOKED).build()).reasonCodes())
                .contains(ReasonCode.DEVICE_REVOKED);
        assertThat(pipeline.evaluate(base.deviceBindingState(DeviceBindingState.NONE).build()).reasonCodes())
                .contains(ReasonCode.DEVICE_NOT_BOUND);
        base.deviceBindingState(DeviceBindingState.ACTIVE);

        // Challenge expired & mismatch
        assertThat(pipeline.evaluate(base.challengeExpiresAt(now.minusSeconds(1)).build()).reasonCodes())
                .contains(ReasonCode.CHALLENGE_EXPIRED);
        base.challengeExpiresAt(now.plusSeconds(55));
        assertThat(pipeline.evaluate(base.submittedNonce("wrong").build()).reasonCodes())
                .contains(ReasonCode.CHALLENGE_INVALID);
        base.submittedNonce("n1");

        // Biometric missing without fallback
        assertThat(pipeline.evaluate(base.strongBiometricUsed(false).build()).reasonCodes())
                .contains(ReasonCode.BIOMETRIC_REQUIRED);
        base.strongBiometricUsed(true);

        // Not-open session
        SessionConfig scheduled = SessionConfig.builder()
                .sessionId("s-sched").open(false).closed(false)
                .window(new SessionWindow(open, open.plusSeconds(300), open.plusSeconds(600)))
                .anchor(room).build();
        assertThat(pipeline.evaluate(base.session(scheduled).build()).reasonCodes())
                .contains(ReasonCode.SESSION_NOT_OPEN);
        base.session(wifiSession);

        // Insufficient location samples
        assertThat(pipeline.evaluate(base.locationSamples(List.of()).build()).reasonCodes())
                .contains(ReasonCode.LOCATION_INSUFFICIENT);

        // Frozen identical coordinates -> LOCATION_IMPLAUSIBLE (+30)
        VerificationDecision frozen = pipeline.evaluate(base.locationSamples(List.of(
                new LocationSample(24.9200000, 86.2200000, 10.0, 500, false, "fused", 1_000_000_000L),
                new LocationSample(24.9200000, 86.2200000, 10.0, 300, false, "fused", 2_000_000_000L),
                new LocationSample(24.9200000, 86.2200000, 10.0, 100, false, "fused", 3_000_000_000L)
        )).build());
        assertThat(frozen.reasonCodes()).contains(ReasonCode.LOCATION_IMPLAUSIBLE);

        // Zero accuracy -> LOCATION_IMPLAUSIBLE (+30)
        VerificationDecision zeroAcc = pipeline.evaluate(base.locationSamples(List.of(
                new LocationSample(24.920010, 86.220005, 0.0, 500, false, "fused", 1_000_000_000L),
                new LocationSample(24.920002, 86.219995, 8.0, 300, false, "fused", 2_000_000_000L),
                new LocationSample(24.919995, 86.220008, 8.0, 100, false, "fused", 3_000_000_000L)
        )).build());
        assertThat(zeroAcc.reasonCodes()).contains(ReasonCode.LOCATION_IMPLAUSIBLE);

        // Impossible speed jump -> LOCATION_IMPLAUSIBLE (+30)
        VerificationDecision jump = pipeline.evaluate(base.locationSamples(List.of(
                new LocationSample(24.920000, 86.220000, 8.0, 1000, false, "fused", 1_000_000_000L),
                new LocationSample(24.920450, 86.220000, 8.0, 500, false, "fused", 1_500_000_000L),
                new LocationSample(24.920010, 86.220005, 8.0, 100, false, "fused", 2_000_000_000L)
        )).build());
        assertThat(jump.reasonCodes()).contains(ReasonCode.LOCATION_IMPLAUSIBLE);

        // Wi-Fi fail + GPS only no room proof
        VerificationDecision wifiFail = pipeline.evaluate(base
                .locationSamples(List.of(
                        new LocationSample(24.920010, 86.220005, 8.0, 1000, false, "fused", 1_000_000_000L),
                        new LocationSample(24.920002, 86.219995, 9.0, 700, false, "fused", 2_000_000_000L),
                        new LocationSample(24.919995, 86.220008, 7.5, 400, false, "fused", 3_000_000_000L)
                ))
                .wifiScans(List.of(new com.xnacro.hazri.core.model.WifiScan("other", -60, 200)))
                .build());
        assertThat(wifiFail.status()).isEqualTo(AttendanceStatus.PENDING_REVIEW);
        assertThat(wifiFail.reasonCodes()).contains(ReasonCode.ROOM_PROOF_FAILED);
    }
}
