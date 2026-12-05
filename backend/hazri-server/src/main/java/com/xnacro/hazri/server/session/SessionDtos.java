package com.xnacro.hazri.server.session;

import com.xnacro.hazri.core.model.SecurityLevel;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.server.room.RoomDtos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTO records for opening, inspecting, extending, and closing sessions.
 */
public final class SessionDtos {

    private SessionDtos() {
    }

    public record OpenSessionRequest(
            @NotNull UUID courseId,
            UUID roomId,
            OtpMode otpMode,
            @Min(15) @Max(60) Integer otpStepSeconds,
            @Min(1) @Max(180) Integer markingWindowMinutes,
            @Min(0) @Max(180) Integer lateAfterMinutes,
            @Min(10) @Max(300) Double radiusM,
            boolean bleAdvertiseSupported,
            @NotEmpty @Size(max = 20) List<@Valid AnchorFix> anchorFixes,
            @Size(max = 60) List<RoomDtos.@Valid RawWifiScanEntry> wifiScans
    ) {
    }

    public record AnchorFix(
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            @Min(0) double accuracyM
    ) {
    }

    public record ExtendSessionRequest(
            @Min(1) @Max(60) int extraMinutes
    ) {
    }

    public record TeacherSessionResponse(
            UUID id,
            UUID courseId,
            UUID roomId,
            boolean adHoc,
            SessionStatus status,
            OtpMode otpMode,
            int otpStepSeconds,
            boolean bleEnabled,
            SecurityLevel securityLevel,
            SecurityMode securityMode,
            List<String> securityReasons,
            double radiusM,
            Instant openedAt,
            Instant lateAfter,
            Instant closesAt,
            Instant closedAt
    ) {
    }

    /**
     * Anti-oracle student view: exposes no coordinates, radii, or session secrets (§5.6, §5.9).
     */
    public record ActiveStudentSessionResponse(
            UUID id,
            UUID courseId,
            String courseCode,
            String courseName,
            OtpMode otpMode,
            boolean bleRequired,
            SecurityLevel securityLevel,
            Instant openedAt,
            Instant lateAfter,
            Instant closesAt
    ) {
    }
}
