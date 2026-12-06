package com.xnacro.hazri.server.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Redacted audit-safe logging implementation enabled when {@code hazri.features.notifications-enabled=true}.
 */
@Service
@ConditionalOnProperty(prefix = "hazri.features", name = "notifications-enabled", havingValue = "true")
public class LoggingNotificationGateway implements NotificationGateway {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationGateway.class);

    @Override
    public void notifyActivationIssued(String recipientEmail, String courseCode, Instant expiresAt) {
        log.info("Notification[ACTIVATION_ISSUED] domain={} course={} expiresAt={}",
                maskDomain(recipientEmail), courseCode, expiresAt);
    }

    @Override
    public void notifyTeacherActionRequired(String teacherEmail, String subjectType, String rollNo) {
        log.info("Notification[TEACHER_ACTION] domain={} type={} rollNo={}",
                maskDomain(teacherEmail), subjectType, rollNo);
    }

    private static String maskDomain(String email) {
        if (email == null) {
            return "unknown";
        }
        int at = email.indexOf('@');
        return at >= 0 ? "***" + email.substring(at) : "***";
    }
}
