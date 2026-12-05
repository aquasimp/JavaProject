package com.xnacro.hazri.server.user;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrator user managing rooms, teachers, security settings, and audit verification.
 */
@Entity
@DiscriminatorValue("ADMIN")
public class Admin extends User {

    protected Admin() {
    }

    public Admin(UUID id, String fullName, String email, String passwordHash, UserStatus status, Instant createdAt) {
        super(id, fullName, email, passwordHash, status, createdAt);
    }

    @Override
    public UserRole role() {
        return UserRole.ADMIN;
    }
}
