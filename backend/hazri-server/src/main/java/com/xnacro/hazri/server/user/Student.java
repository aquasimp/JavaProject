package com.xnacro.hazri.server.user;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Student domain user carrying a unique institutional roll number.
 */
@Entity
@DiscriminatorValue("STUDENT")
public class Student extends User {

    @Column(name = "roll_no", unique = true, length = 40)
    private String rollNo;

    protected Student() {
    }

    public Student(
            UUID id,
            String fullName,
            String email,
            String rollNo,
            String passwordHash,
            UserStatus status,
            Instant createdAt
    ) {
        super(id, fullName, email, passwordHash, status, createdAt);
        this.rollNo = Objects.requireNonNull(rollNo, "rollNo is required");
    }

    @Override
    public UserRole role() {
        return UserRole.STUDENT;
    }

    public String getRollNo() {
        return rollNo;
    }
}
