package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Decorator wrapping {@link StandardAttendanceService} to record tamper-evident audit entries
 * for every attendance submission, lockout, review, and manual override (§8, §9).
 */
@Service
@Primary
public class AuditedAttendanceService implements AttendanceOperations {

    private final StandardAttendanceService delegate;
    private final AuditService auditService;

    public AuditedAttendanceService(StandardAttendanceService delegate, AuditService auditService) {
        this.delegate = delegate;
        this.auditService = auditService;
    }

    @Override
    public AttendanceDtos.AttendanceChallengeResponse issueChallenge(
            UUID sessionId,
            AuthenticatedUser principal,
            String clientIp
    ) {
        AttendanceDtos.AttendanceChallengeResponse response = delegate.issueChallenge(sessionId, principal, clientIp);
        auditService.record(principal.userId(), "ATTENDANCE_CHALLENGE_ISSUED", "Challenge",
                response.challengeId().toString(), Map.of("sessionId", sessionId.toString()), clientIp);
        return response;
    }

    @Override
    public AttendanceDtos.MarkAttendanceResponse submitAttendance(
            UUID sessionId,
            AttendanceDtos.SignedEnvelopeRequest envelope,
            AuthenticatedUser principal,
            String clientIp
    ) {
        AttendanceDtos.MarkAttendanceResponse response = delegate.submitAttendance(sessionId, envelope, principal, clientIp);
        String action = switch (response.outcome()) {
            case PRESENT, LATE -> "ATTENDANCE_MARKED";
            case PENDING_REVIEW -> "ATTENDANCE_FLAGGED_REVIEW";
            case REJECTED -> response.reasonCodes().contains(ReasonCode.OTP_LOCKED)
                    ? "OTP_LOCKED"
                    : "ATTENDANCE_REJECTED";
            default -> "ATTENDANCE_SUBMITTED";
        };
        auditService.record(principal.userId(), action, "ClassSession", sessionId.toString(),
                Map.of("outcome", response.outcome().name(),
                        "reasonCodes", response.reasonCodes().stream().map(ReasonCode::name).toList()),
                clientIp);
        return response;
    }

    @Override
    public AttendanceDtos.LiveSecretsResponse getLiveSecrets(UUID sessionId, AuthenticatedUser principal) {
        return delegate.getLiveSecrets(sessionId, principal);
    }

    @Override
    public AttendanceDtos.LiveMonitorSnapshot getLiveMonitor(UUID sessionId, AuthenticatedUser principal) {
        return delegate.getLiveMonitor(sessionId, principal);
    }

    @Override
    public AttendanceDtos.LiveStudentRow reviewPending(
            UUID sessionId,
            UUID studentId,
            AttendanceDtos.ReviewRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        AttendanceDtos.LiveStudentRow row = delegate.reviewPending(sessionId, studentId, request, principal, clientIp);
        auditService.record(principal.userId(), "ATTENDANCE_REVIEWED", "AttendanceRecord", sessionId + ":" + studentId,
                Map.of("studentId", studentId.toString(),
                        "finalStatus", row.status(),
                        "note", request.note() == null ? "" : request.note()),
                clientIp);
        return row;
    }

    @Override
    public AttendanceDtos.LiveStudentRow overrideAttendance(
            UUID sessionId,
            UUID studentId,
            AttendanceDtos.OverrideRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        AttendanceDtos.LiveStudentRow row = delegate.overrideAttendance(sessionId, studentId, request, principal, clientIp);
        auditService.record(principal.userId(), "ATTENDANCE_OVERRIDDEN", "AttendanceRecord", sessionId + ":" + studentId,
                Map.of("studentId", studentId.toString(),
                        "status", row.status(),
                        "reason", request.reason()),
                clientIp);
        return row;
    }
}
