package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.server.auth.AuthenticatedUser;

import java.util.UUID;

/**
 * Core attendance service contract wrapped by {@link AuditedAttendanceService} (Decorator pattern §8).
 */
public interface AttendanceOperations {

    AttendanceDtos.AttendanceChallengeResponse issueChallenge(
            UUID sessionId,
            AuthenticatedUser principal,
            String clientIp
    );

    AttendanceDtos.MarkAttendanceResponse submitAttendance(
            UUID sessionId,
            AttendanceDtos.SignedEnvelopeRequest envelope,
            AuthenticatedUser principal,
            String clientIp
    );

    AttendanceDtos.LiveSecretsResponse getLiveSecrets(
            UUID sessionId,
            AuthenticatedUser principal
    );

    AttendanceDtos.LiveMonitorSnapshot getLiveMonitor(
            UUID sessionId,
            AuthenticatedUser principal
    );

    AttendanceDtos.LiveStudentRow reviewPending(
            UUID sessionId,
            UUID studentId,
            AttendanceDtos.ReviewRequest request,
            AuthenticatedUser principal,
            String clientIp
    );

    AttendanceDtos.LiveStudentRow overrideAttendance(
            UUID sessionId,
            UUID studentId,
            AttendanceDtos.OverrideRequest request,
            AuthenticatedUser principal,
            String clientIp
    );
}
