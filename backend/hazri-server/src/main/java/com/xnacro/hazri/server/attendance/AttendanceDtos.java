package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.BleScanStatus;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.server.session.SessionDtos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTO records for challenges, signed attendance envelopes, live secrets,
 * live teacher monitoring, reviews, and overrides (§5.6–§5.9, §7, §9).
 */
public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    public record ChallengeRequirements(
            boolean ble,
            boolean wifi,
            boolean biometric
    ) {
    }

    public record AttendanceChallengeResponse(
            UUID challengeId,
            String nonce,
            Instant expiresAt,
            ChallengeRequirements requires
    ) {
    }

    public record SignedEnvelopeRequest(
            @NotBlank @Size(max = 200_000) String payload,
            @NotBlank @Size(max = 1024) String signature
    ) {
    }

    public record SignedAttendancePayload(
            @Min(1) @Max(1) int v,
            @NotNull UUID sessionId,
            @NotNull UUID studentId,
            @NotNull UUID challengeId,
            @NotBlank @Size(max = 128) String nonce,
            @NotBlank @Size(max = 16) String otp,
            @NotNull @Valid LocationPayload location,
            @Valid WifiPayload wifi,
            @Valid BlePayload ble,
            @Valid DevicePayload device
    ) {
    }

    public record LocationPayload(
            @NotNull @Size(max = 10) List<@Valid LocationSampleDto> samples
    ) {
    }

    public record LocationSampleDto(
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            @Min(0) double accuracyM,
            @Min(0) long ageMs,
            boolean isMock,
            @Size(max = 32) String provider,
            long elapsedRealtimeNanos
    ) {
    }

    public record WifiPayload(
            @Size(max = 60) List<@Valid WifiScanDto> scans
    ) {
    }

    public record WifiScanDto(
            @NotBlank @Size(max = 64) String bssid,
            @Min(-127) @Max(0) int rssiDbm,
            @Min(0) long ageMs
    ) {
    }

    public record BlePayload(
            BleScanStatus scanStatus,
            @Size(max = 20) List<@Valid BleHitDto> hits
    ) {
    }

    public record BleHitDto(
            @NotBlank @Size(max = 32) String token,
            @Min(-127) @Max(0) int rssi,
            @Min(0) long ageMs
    ) {
    }

    public record DevicePayload(
            @Size(max = 32) String appVersion,
            int sdkInt,
            @Valid IntegrityFlagsDto flags
    ) {
    }

    public record IntegrityFlagsDto(
            boolean debuggable,
            boolean emulator,
            boolean rootSuspected,
            boolean developerOptions,
            boolean usbDebugging,
            boolean mockProviderApps
    ) {
    }

    /**
     * Strictly anti-oracle student response: never includes risk score, distances, coordinates, or thresholds (§5.9).
     */
    public record MarkAttendanceResponse(
            AttendanceStatus outcome,
            List<ReasonCode> reasonCodes,
            String hint,
            boolean retryable
    ) {
    }

    public record LiveSecretsResponse(
            Instant serverTime,
            OtpMode otpMode,
            String currentOtp,
            Instant otpValidUntil,
            int otpStepSeconds,
            boolean bleEnabled,
            String currentBleToken,
            String nextBleToken,
            Instant bleValidUntil
    ) {
    }

    public record LiveMonitorCounts(
            int present,
            int late,
            int pendingReview,
            int notMarkedYet,
            int absentOrRejected,
            int excused,
            int otpLocked
    ) {
    }

    public record LiveStudentRow(
            UUID studentId,
            String rollNo,
            String fullName,
            String status,
            AttendanceSource source,
            Integer riskScore,
            String evidenceSummary,
            List<String> reasonCodes,
            Instant markedAt,
            String decisionNote,
            boolean otpLocked
    ) {
    }

    public record LiveMonitorResponse(
            SessionDtos.TeacherSessionResponse session,
            LiveMonitorCounts counts,
            List<LiveStudentRow> roster,
            List<LiveStudentRow> flaggedQueue
    ) {
    }

    public record ReviewRequest(
            boolean approve,
            AttendanceStatus finalStatus,
            @Size(max = 500) String note
    ) {
    }

    public record OverrideRequest(
            @NotNull AttendanceStatus status,
            @NotBlank @Size(min = 3, max = 500) String reason
    ) {
    }

    public record LiveMonitorSnapshot(
            String etag,
            LiveMonitorResponse response
    ) {
    }

    public record QrPayloadResponse(
            String qrContent,
            String currentOtp,
            Instant validUntil
    ) {
    }

    public record ProjectorTokenResponse(
            String url,
            String token,
            Instant expiresAt
    ) {
    }
}
