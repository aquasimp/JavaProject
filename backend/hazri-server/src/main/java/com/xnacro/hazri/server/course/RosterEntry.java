package com.xnacro.hazri.server.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Course roster invitation entry carrying a hashed one-time activation code for a student.
 */
@Entity
@Table(name = "roster_entries")
public class RosterEntry {

    @Id
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "roll_no", nullable = false, length = 40)
    private String rollNo;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @Column(name = "activation_code_hash", nullable = false, length = 128)
    private String activationCodeHash;

    @Column(name = "activation_expires_at", nullable = false)
    private Instant activationExpiresAt;

    @Column(name = "activated_at")
    private Instant activatedAt;

    protected RosterEntry() {
    }

    public RosterEntry(
            UUID id,
            UUID courseId,
            String rollNo,
            String fullName,
            String email,
            String activationCodeHash,
            Instant activationExpiresAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.courseId = Objects.requireNonNull(courseId);
        this.rollNo = Objects.requireNonNull(rollNo);
        this.fullName = Objects.requireNonNull(fullName);
        this.email = Objects.requireNonNull(email);
        this.activationCodeHash = Objects.requireNonNull(activationCodeHash);
        this.activationExpiresAt = Objects.requireNonNull(activationExpiresAt);
    }

    public UUID getId() { return id; }
    public UUID getCourseId() { return courseId; }
    public String getRollNo() { return rollNo; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getActivationCodeHash() { return activationCodeHash; }
    public Instant getActivationExpiresAt() { return activationExpiresAt; }
    public Instant getActivatedAt() { return activatedAt; }

    public void refreshCode(String newHash, Instant newExpiresAt) {
        this.activationCodeHash = Objects.requireNonNull(newHash);
        this.activationExpiresAt = Objects.requireNonNull(newExpiresAt);
    }

    public void markActivated(Instant now) {
        this.activatedAt = Objects.requireNonNull(now);
    }
}
