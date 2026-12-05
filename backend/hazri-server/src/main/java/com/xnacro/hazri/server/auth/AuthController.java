package com.xnacro.hazri.server.auth;

import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication and account activation endpoints under {@code /api/v1}.
 */
@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/activate")
    public AuthDtos.AuthResponse activate(
            @Valid @RequestBody AuthDtos.ActivateRequest request,
            HttpServletRequest httpRequest
    ) {
        return authService.activate(request, IpResolver.resolveClientIp(httpRequest));
    }

    @PostMapping("/auth/login")
    public AuthDtos.AuthResponse login(
            @Valid @RequestBody AuthDtos.LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        return authService.login(request, IpResolver.resolveClientIp(httpRequest));
    }

    @PostMapping("/auth/refresh")
    public AuthDtos.AuthResponse refresh(
            @Valid @RequestBody AuthDtos.RefreshRequest request,
            HttpServletRequest httpRequest
    ) {
        return authService.refresh(request, IpResolver.resolveClientIp(httpRequest));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(
            @Valid @RequestBody AuthDtos.LogoutRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        authService.logout(request, AuthenticatedUser.from(authentication), IpResolver.resolveClientIp(httpRequest));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public AuthDtos.UserProfileResponse me(Authentication authentication) {
        return authService.currentProfile(AuthenticatedUser.from(authentication));
    }
}
