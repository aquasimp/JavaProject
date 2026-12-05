package com.xnacro.hazri.server.device;

import com.xnacro.hazri.server.auth.AuthDtos;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTO records for device challenges, key attestation binding, and approvals.
 */
public final class DeviceDtos {

    private DeviceDtos() {
    }

    public record DeviceChallengeResponse(
            UUID challengeId,
            String nonce,
            Instant expiresAt
    ) {
    }

    public record BindDeviceRequest(
            @NotNull UUID challengeId,
            @NotBlank @Size(max = 1024) String publicKeyDer,
            @Size(max = 16) List<@NotBlank @Size(max = 8192) String> attestationChain,
            @NotBlank @Size(max = 120) String deviceModel,
            @NotBlank @Size(max = 40) String osVersion,
            boolean credentialFallback
    ) {
    }

    public record DeviceBindingResponse(
            UUID id,
            UUID studentId,
            String studentName,
            String rollNo,
            String keyId,
            DeviceTrustLevel trustLevel,
            String status,
            String deviceModel,
            String osVersion,
            boolean strongBiometric,
            boolean credentialFallback,
            Instant boundAt,
            AuthDtos.AuthResponse auth
    ) {
    }
}
