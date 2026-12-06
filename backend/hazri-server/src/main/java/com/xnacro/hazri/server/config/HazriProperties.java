package com.xnacro.hazri.server.config;

import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.rules.VerificationPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * Typed configuration properties mapping all settings in Appendix A plus deployment secrets.
 */
@Validated
@ConfigurationProperties(prefix = "hazri")
public record HazriProperties(
        @Valid @NotNull Security security,
        @Valid @NotNull Attendance attendance,
        @Valid @NotNull Privacy privacy,
        @Valid @NotNull Features features,
        @NotBlank String zone
) {

    public VerificationPolicy toVerificationPolicy() {
        return VerificationPolicy.builder()
                .otpDigits(security.otp().digits())
                .maxWrongOtpAttempts(security.otp().maxWrongAttempts())
                .challengeTtlSeconds(security.challenge().ttlSeconds())
                .minDwellMillis(security.challenge().minDwellMillis())
                .defaultRadiusM(security.geofence().defaultRadiusM())
                .hardRejectRadiusM(security.geofence().hardRejectRadiusM())
                .anchorMaxAccuracyM(security.geofence().anchorMaxAccuracyM())
                .anchorStrongAccuracyM(security.geofence().anchorStrongAccuracyM())
                .maxAcceptableAccuracyM(security.geofence().maxAcceptableAccuracyM())
                .accuracyCapM(security.geofence().accuracyCapM())
                .maxSampleAgeMs(security.geofence().maxSampleAgeMs())
                .minLocationSamples(security.geofence().minSamples())
                .maxSpeedMps(security.geofence().maxSpeedMps())
                .bleStepSeconds(security.roomProof().ble().stepSeconds())
                .bleAcceptPreviousSteps(security.roomProof().ble().acceptPreviousSteps())
                .bleMinRssi(security.roomProof().ble().minRssi())
                .wifiMinBaselineAps(security.roomProof().wifi().minBaselineAps())
                .wifiPassSimilarity(security.roomProof().wifi().passSimilarity())
                .wifiFailSimilarity(security.roomProof().wifi().failSimilarity())
                .wifiMaxScanAgeMs(security.roomProof().wifi().maxScanAgeMs())
                .flagThreshold(security.risk().flagThreshold())
                .rejectThreshold(security.risk().rejectThreshold())
                .allowCredentialFallback(security.allowCredentialFallback())
                .build();
    }

    public record Security(
            @NotNull SecurityMode mode,
            boolean allowCredentialFallback,
            @Valid @NotNull Jwt jwt,
            @Valid @NotNull Otp otp,
            @Valid @NotNull Challenge challenge,
            @Valid @NotNull Geofence geofence,
            @Valid @NotNull RoomProof roomProof,
            @Valid @NotNull Risk risk,
            @Valid @NotNull Attestation attestation,
            @Valid @NotNull RateLimit rateLimit,
            @Valid @NotNull Secrets secrets,
            @Valid @NotNull Cors cors
    ) {
        public record Jwt(@NotNull Duration accessTtl, @NotNull Duration refreshTtl) {
        }

        public record Otp(@Min(15) @Max(60) int defaultStepSeconds, @Min(4) @Max(8) int digits, @Min(1) int maxWrongAttempts) {
        }

        public record Challenge(@Min(10) long ttlSeconds, @Min(0) long minDwellMillis) {
        }

        public record Geofence(
                @Min(5) double defaultRadiusM,
                @Min(10) double hardRejectRadiusM,
                @Min(5) double anchorMaxAccuracyM,
                @Min(5) double anchorStrongAccuracyM,
                @Min(5) double maxAcceptableAccuracyM,
                @Min(0) double accuracyCapM,
                @Min(1000) long maxSampleAgeMs,
                @Min(1) int minSamples,
                @Min(1) double maxSpeedMps
        ) {
        }

        public record RoomProof(@Valid @NotNull Ble ble, @Valid @NotNull Wifi wifi) {
            public record Ble(@Min(10) int stepSeconds, @Min(0) int acceptPreviousSteps, int minRssi, @Min(1000) long scanWindowMs) {
            }

            public record Wifi(@Min(1) int minBaselineAps, double passSimilarity, double failSimilarity, @Min(1000) long maxScanAgeMs) {
            }
        }

        public record Risk(@Min(1) int flagThreshold, @Min(1) int rejectThreshold) {
        }

        public record Attestation(
                @NotBlank String allowedPackageName,
                List<String> allowedSigningCertSha256,
                @Min(1) int maxOsPatchAgeMonths,
                @NotBlank String trustAnchorsPath
        ) {
        }

        public record RateLimit(
                @Min(1) int loginPerMinutePerIp,
                @Min(1) int challengePerMinutePerUser,
                @Min(1) int attendancePerMinutePerUser
        ) {
        }

        public record Secrets(String jwtSecret, String cryptoMasterKey, String hashPepper) {
        }

        public record Cors(List<String> allowedOrigins) {
        }
    }

    public record Attendance(
            @Min(1) int defaultMarkingWindowMinutes,
            @Min(0) int defaultLateAfterMinutes,
            @Min(1) @Max(100) int defaulterThresholdPercent
    ) {
    }

    public record Privacy(@Min(1) int rawLocationRetentionDays) {
    }

    public record Features(
            boolean qrOtpEnabled,
            boolean projectorModeEnabled,
            boolean teacherTotpEnabled,
            boolean notificationsEnabled,
            boolean coTeacherManagementEnabled
    ) {
        @ConstructorBinding
        public Features {
        }

        public Features(
                boolean qrOtpEnabled,
                boolean projectorModeEnabled,
                boolean teacherTotpEnabled,
                boolean notificationsEnabled
        ) {
            this(qrOtpEnabled, projectorModeEnabled, teacherTotpEnabled, notificationsEnabled, false);
        }
    }
}
