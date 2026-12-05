package com.xnacro.hazri.data.remote.dto;

/**
 * Authentication and account activation DTOs matching backend {@code /api/v1/auth/*}.
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public static class ActivateRequest {
        public final String rollNo;
        public final String activationCode;
        public final String newPassword;

        public ActivateRequest(String rollNo, String activationCode, String newPassword) {
            this.rollNo = rollNo;
            this.activationCode = activationCode;
            this.newPassword = newPassword;
        }
    }

    public static class LoginRequest {
        public final String identifier;
        public final String password;
        public final String deviceKeyId;

        public LoginRequest(String identifier, String password, String deviceKeyId) {
            this.identifier = identifier;
            this.password = password;
            this.deviceKeyId = deviceKeyId;
        }
    }

    public static class RefreshRequest {
        public final String refreshToken;
        public final String deviceKeyId;

        public RefreshRequest(String refreshToken, String deviceKeyId) {
            this.refreshToken = refreshToken;
            this.deviceKeyId = deviceKeyId;
        }
    }

    public static class LogoutRequest {
        public final String refreshToken;

        public LogoutRequest(String refreshToken) {
            this.refreshToken = refreshToken;
        }
    }

    public static class AuthResponse {
        public String accessToken;
        public String accessExpiresAt;
        public String refreshToken;
        public UserProfile user;
    }

    public static class UserProfile {
        public String id;
        public String role;
        public String fullName;
        public String email;
        public String rollNo;
        public String employeeId;
        public String deviceKeyId;
    }
}
