package com.xnacro.hazri.server.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable log of every attendance submission attempt including rejections (§6).
 */
@Entity
@Table(name = "attendance_attempts")
public class AttendanceAttempt {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "outcome", nullable = false, length = 24)
    private String outcome;

    @Column(name = "reason_codes", nullable = false, columnDefinition = "TEXT")
    private String reasonCodes;

    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @Column(name = "ip_hash", nullable = false, length = 128)
    private String ipHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AttendanceAttempt() {
    }

    public AttendanceAttempt(
            UUID id,
            UUID sessionId,
            UUID studentId,
            String outcome,
            String reasonCodes,
            int riskScore,
            String ipHash,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.sessionId = Objects.requireNonNull(sessionId);
        this.studentId = Objects.requireNonNull(studentId);
        this.outcome = Objects.requireNonNull(outcome);
        this.reasonCodes = reasonCodes == null ? "" : reasonCodes;
        this.riskScore = riskScore;
        this.ipHash = Objects.requireNonNull(ipHash);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public UUID getStudentId() { return studentId; }
    public String getOutcome() { return outcome; }
    public String getReasonCodes() { return reasonCodes; }
    public int getRiskScore() { return riskScore; }
    public String getIpHash() { return ipHash; }
    public Instant getCreatedAt() { return createdAt; }
}
