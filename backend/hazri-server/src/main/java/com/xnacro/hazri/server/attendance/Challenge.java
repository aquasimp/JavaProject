package com.xnacro.hazri.server.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Single-use attendance challenge (60 s TTL) bound to one student and session (§5.6, §6).
 */
@Entity
@Table(name = "challenges")
public class Challenge {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "nonce", nullable = false, length = 128)
    private String nonce;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    protected Challenge() {
    }

    public Challenge(UUID id, UUID sessionId, UUID studentId, String nonce, Instant issuedAt, Instant expiresAt) {
        this.id = Objects.requireNonNull(id);
        this.sessionId = Objects.requireNonNull(sessionId);
        this.studentId = Objects.requireNonNull(studentId);
        this.nonce = Objects.requireNonNull(nonce);
        this.issuedAt = Objects.requireNonNull(issuedAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public UUID getStudentId() { return studentId; }
    public String getNonce() { return nonce; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }

    public boolean isConsumed() {
        return consumedAt != null;
    }

    public void markConsumed(Instant now) {
        this.consumedAt = Objects.requireNonNull(now);
    }
}
