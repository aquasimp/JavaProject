package com.xnacro.hazri.server.notification;

import java.time.Instant;

/**
 * Abstraction for out-of-band campus notifications (email/push/SMS adapters).
 * Feature-flagged via {@code hazri.features.notifications-enabled} (default false).
 */
public interface NotificationGateway {

    /**
     * Dispatches notice that an activation invite has been prepared for a course roster entry
     * (never emits raw one-time codes to application logs).
     */
    void notifyActivationIssued(String recipientEmail, String courseCode, Instant expiresAt);

    /**
     * Dispatches notice when a pending review / device-change approval awaits teacher action.
     */
    void notifyTeacherActionRequired(String teacherEmail, String subjectType, String rollNo);
}
