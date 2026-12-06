package com.xnacro.hazri.server.auth;

import com.xnacro.hazri.server.user.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Request and response DTO records for authentication and account activation.
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record ActivateRequest(
            @NotBlank @Size(max = 40) String rollNo,
            @NotBlank @Size(max = 64) String activationCode,
            @NotBlank @Size(min = 10, max = 128) String newPassword
    ) {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 180) String identifier,
            @NotBlank @Size(max = 128) String password,
            @Size(max = 128) String deviceKeyId,
            @Size(max = 16) String totpCode
    ) {
        public LoginRequest(String identifier, String password, String deviceKeyId) {
            this(identifier, password, deviceKeyId, null);
        }
    }

    public record TotpSetupResponse(
            String base32Secret,
            String otpauthUri
    ) {
    }

    public record TotpVerifyRequest(
            @NotBlank @Pattern(regexp = "\\d{6}", message = "TOTP code must be 6 digits") String code
    ) {
    }

    public record TotpStatusResponse(
            boolean enabled
    ) {
    }

    public record RefreshRequest(
            @NotBlank @Size(max = 512) String refreshToken,
            @Size(max = 128) String deviceKeyId
    ) {
    }

    public record LogoutRequest(
            @NotBlank @Size(max = 512) String refreshToken
    ) {
    }

    public record AuthResponse(
            String accessToken,
            Instant accessExpiresAt,
            String refreshToken,
            UserProfileResponse user
    ) {
    }

    public record UserProfileResponse(
            UUID id,
            UserRole role,
            String fullName,
            String email,
            String rollNo,
            String employeeId,
            String deviceKeyId
    ) {
    }
}
