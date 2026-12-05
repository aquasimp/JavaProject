package com.xnacro.hazri.server.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Raw GPS samples attached to an attempt, purged by the retention job after 30 days (§6, §11).
 */
@Entity
@Table(name = "attempt_location_samples")
public class AttemptLocationSample {

    @Id
    @Column(name = "attempt_id")
    private UUID attemptId;

    @Column(name = "raw_samples_json", nullable = false, columnDefinition = "TEXT")
    private String rawSamplesJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AttemptLocationSample() {
    }

    public AttemptLocationSample(UUID attemptId, String rawSamplesJson, Instant createdAt) {
        this.attemptId = Objects.requireNonNull(attemptId);
        this.rawSamplesJson = Objects.requireNonNull(rawSamplesJson);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public UUID getAttemptId() { return attemptId; }
    public String getRawSamplesJson() { return rawSamplesJson; }
    public Instant getCreatedAt() { return createdAt; }
}
