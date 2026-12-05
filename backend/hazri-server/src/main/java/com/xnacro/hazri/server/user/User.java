package com.xnacro.hazri.server.user;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Abstract base entity for all Hazri users using JPA single-table inheritance (§6, §8).
 */
@Entity
@Table(name = "users")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "role", discriminatorType = DiscriminatorType.STRING)
public abstract class User {

    private static final int MAX_FAILED_LOGINS = 5;

    @Id
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "email", nullable = false, unique = true, length = 180)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    @Column(name = "failed_logins", nullable = false)
    private int failedLogins;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected User() {
    }

    protected User(UUID id, String fullName, String email, String passwordHash, UserStatus status, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.fullName = Objects.requireNonNull(fullName, "fullName is required");
        this.email = Objects.requireNonNull(email, "email is required");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash is required");
        this.status = Objects.requireNonNull(status, "status is required");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
    }

    /**
     * Polymorphic role accessor implemented by concrete subclasses.
     */
    public abstract UserRole role();

    public UUID getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public UserStatus getStatus() { return status; }
    public int getFailedLogins() { return failedLogins; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Instant getCreatedAt() { return createdAt; }

    public void activateWithPassword(String encodedPassword) {
        this.passwordHash = Objects.requireNonNull(encodedPassword, "encodedPassword is required");
        this.status = UserStatus.ACTIVE;
        this.failedLogins = 0;
        this.lockedUntil = null;
    }

    public void disable() {
        this.status = UserStatus.DISABLED;
    }

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /**
     * Records a failed login attempt and applies exponential backoff lockout after 5 failures (§9).
     */
    public void recordFailedLogin(Instant now) {
        this.failedLogins++;
        if (this.failedLogins >= MAX_FAILED_LOGINS) {
            int exponent = Math.min(6, this.failedLogins - MAX_FAILED_LOGINS);
            long lockSeconds = 60L << exponent; // 60s, 120s, 240s... up to ~64m
            this.lockedUntil = now.plusSeconds(lockSeconds);
        }
    }

    public void resetFailedLogins() {
        this.failedLogins = 0;
        this.lockedUntil = null;
    }
}
