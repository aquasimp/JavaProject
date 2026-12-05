package com.xnacro.hazri.server.device;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Bound student device public key and attestation metadata (§5.5, §6).
 */
@Entity
@Table(name = "device_bindings")
public class DeviceBinding {

    @Id
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "public_key_der", nullable = false, length = 1024)
    private String publicKeyDer;

    @Column(name = "key_id", nullable = false, length = 128)
    private String keyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "trust_level", nullable = false, length = 20)
    private DeviceTrustLevel trustLevel;

    @Column(name = "attestation_summary", nullable = false, columnDefinition = "TEXT")
    private String attestationSummary;

    @Column(name = "device_model", nullable = false, length = 120)
    private String deviceModel;

    @Column(name = "os_version", nullable = false, length = 40)
    private String osVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DeviceBindingStatus status;

    @Column(name = "bound_at", nullable = false)
    private Instant boundAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "strong_biometric", nullable = false)
    private boolean strongBiometric;

    @Column(name = "credential_fallback", nullable = false)
    private boolean credentialFallback;

    @Column(name = "os_patch_expired", nullable = false)
    private boolean osPatchExpired;

    protected DeviceBinding() {
    }

    public DeviceBinding(
            UUID id,
            UUID studentId,
            String publicKeyDer,
            String keyId,
            DeviceTrustLevel trustLevel,
            String attestationSummary,
            String deviceModel,
            String osVersion,
            DeviceBindingStatus status,
            Instant boundAt,
            boolean strongBiometric,
            boolean credentialFallback,
            boolean osPatchExpired
    ) {
        this.id = Objects.requireNonNull(id);
        this.studentId = Objects.requireNonNull(studentId);
        this.publicKeyDer = Objects.requireNonNull(publicKeyDer);
        this.keyId = Objects.requireNonNull(keyId);
        this.trustLevel = Objects.requireNonNull(trustLevel);
        this.attestationSummary = Objects.requireNonNull(attestationSummary);
        this.deviceModel = Objects.requireNonNull(deviceModel);
        this.osVersion = Objects.requireNonNull(osVersion);
        this.status = Objects.requireNonNull(status);
        this.boundAt = Objects.requireNonNull(boundAt);
        this.strongBiometric = strongBiometric;
        this.credentialFallback = credentialFallback;
        this.osPatchExpired = osPatchExpired;
    }

    public UUID getId() { return id; }
    public UUID getStudentId() { return studentId; }
    public String getPublicKeyDer() { return publicKeyDer; }
    public String getKeyId() { return keyId; }
    public DeviceTrustLevel getTrustLevel() { return trustLevel; }
    public String getAttestationSummary() { return attestationSummary; }
    public String getDeviceModel() { return deviceModel; }
    public String getOsVersion() { return osVersion; }
    public DeviceBindingStatus getStatus() { return status; }
    public Instant getBoundAt() { return boundAt; }
    public UUID getDecidedBy() { return decidedBy; }
    public boolean isStrongBiometric() { return strongBiometric; }
    public boolean isCredentialFallback() { return credentialFallback; }
    public boolean isOsPatchExpired() { return osPatchExpired; }

    public void approve(UUID actorId) {
        this.status = DeviceBindingStatus.ACTIVE;
        this.decidedBy = actorId;
    }

    public void reject(UUID actorId) {
        this.status = DeviceBindingStatus.REJECTED;
        this.decidedBy = actorId;
    }

    public void revoke(UUID actorId) {
        this.status = DeviceBindingStatus.REVOKED;
        this.decidedBy = actorId;
    }
}
