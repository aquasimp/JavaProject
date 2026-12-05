package com.xnacro.hazri.server.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Academic course offered in a term and owned by a primary teacher.
 */
@Entity
@Table(name = "courses")
public class Course {

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "term", nullable = false, length = 40)
    private String term;

    @Column(name = "batch_label", nullable = false, length = 40)
    private String batchLabel;

    @Column(name = "owner_teacher_id", nullable = false)
    private UUID ownerTeacherId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Course() {
    }

    public Course(
            UUID id,
            String code,
            String name,
            String term,
            String batchLabel,
            UUID ownerTeacherId,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.code = Objects.requireNonNull(code, "code is required");
        this.name = Objects.requireNonNull(name, "name is required");
        this.term = Objects.requireNonNull(term, "term is required");
        this.batchLabel = Objects.requireNonNull(batchLabel, "batchLabel is required");
        this.ownerTeacherId = Objects.requireNonNull(ownerTeacherId, "ownerTeacherId is required");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getTerm() { return term; }
    public String getBatchLabel() { return batchLabel; }
    public UUID getOwnerTeacherId() { return ownerTeacherId; }
    public Instant getCreatedAt() { return createdAt; }
}
