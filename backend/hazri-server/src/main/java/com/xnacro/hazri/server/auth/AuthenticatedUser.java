package com.xnacro.hazri.server.auth;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.server.user.UserRole;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/**
 * Helper extracting typed identity and device-binding claims from the Spring Security JWT principal.
 */
public record AuthenticatedUser(UUID userId, UserRole role, String deviceKeyId) {

    public static AuthenticatedUser from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new AuthorizationException("Missing authenticated JWT principal");
        }
        Jwt jwt = jwtAuth.getToken();
        UUID userId = UUID.fromString(jwt.getSubject());
        UserRole role = UserRole.valueOf(jwt.getClaimAsString("role"));
        String deviceKeyId = jwt.getClaimAsString("deviceKeyId");
        return new AuthenticatedUser(userId, role, deviceKeyId);
    }
}
