package com.xnacro.hazri.server.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Default silent implementation active when {@code hazri.features.notifications-enabled} is false or unset.
 */
@Service
@ConditionalOnProperty(prefix = "hazri.features", name = "notifications-enabled", havingValue = "false", matchIfMissing = true)
public class NoOpNotificationGateway implements NotificationGateway {

    @Override
    public void notifyActivationIssued(String recipientEmail, String courseCode, Instant expiresAt) {
        // Feature disabled by default; zero external side effects.
    }

    @Override
    public void notifyTeacherActionRequired(String teacherEmail, String subjectType, String rollNo) {
        // Feature disabled by default; zero external side effects.
    }
}
