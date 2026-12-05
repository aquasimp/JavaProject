package com.xnacro.hazri.server.device;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Single-use server challenge (5-minute TTL) bound to Android Keystore key attestation (§5.5).
 */
@Entity
@Table(name = "device_challenges")
public class DeviceChallenge {

    @Id
    private UUID id;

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

    protected DeviceChallenge() {
    }

    public DeviceChallenge(UUID id, UUID studentId, String nonce, Instant issuedAt, Instant expiresAt) {
        this.id = Objects.requireNonNull(id);
        this.studentId = Objects.requireNonNull(studentId);
        this.nonce = Objects.requireNonNull(nonce);
        this.issuedAt = Objects.requireNonNull(issuedAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    public UUID getId() { return id; }
    public UUID getStudentId() { return studentId; }
    public String getNonce() { return nonce; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }

    public boolean isConsumed() {
        return consumedAt != null;
    }

    public boolean isExpired(Instant now) {
        return now.isAfter(expiresAt);
    }

    public void markConsumed(Instant now) {
        this.consumedAt = Objects.requireNonNull(now);
    }
}
