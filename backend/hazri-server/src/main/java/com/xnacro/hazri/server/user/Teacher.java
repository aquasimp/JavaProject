package com.xnacro.hazri.server.user;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Teacher domain user carrying an employee identifier.
 */
@Entity
@DiscriminatorValue("TEACHER")
public class Teacher extends User {

    @Column(name = "employee_id", length = 40)
    private String employeeId;

    protected Teacher() {
    }

    public Teacher(
            UUID id,
            String fullName,
            String email,
            String employeeId,
            String passwordHash,
            UserStatus status,
            Instant createdAt
    ) {
        super(id, fullName, email, passwordHash, status, createdAt);
        this.employeeId = Objects.requireNonNull(employeeId, "employeeId is required");
    }

    @Override
    public UserRole role() {
        return UserRole.TEACHER;
    }

    public String getEmployeeId() {
        return employeeId;
    }
}
