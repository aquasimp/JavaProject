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

    @Column(name = "totp_secret_enc", length = 255)
    private String totpSecretEnc;

    @Column(name = "totp_enabled", nullable = false)
    private boolean totpEnabled;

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
        this.totpEnabled = false;
    }

    @Override
    public UserRole role() {
        return UserRole.TEACHER;
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public String getTotpSecretEnc() {
        return totpSecretEnc;
    }

    public boolean isTotpEnabled() {
        return totpEnabled;
    }

    public void configureTotpPending(String encryptedSecret) {
        this.totpSecretEnc = Objects.requireNonNull(encryptedSecret, "encryptedSecret is required");
        this.totpEnabled = false;
    }

    public void enableTotp() {
        if (this.totpSecretEnc == null || this.totpSecretEnc.isBlank()) {
            throw new IllegalStateException("Cannot enable TOTP before setup");
        }
        this.totpEnabled = true;
    }

    public void disableTotp() {
        this.totpEnabled = false;
        this.totpSecretEnc = null;
    }
}
