package com.xnacro.hazri.server.auth;

import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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

    @PostMapping("/auth/totp/setup")
    @PreAuthorize("hasRole('TEACHER')")
    public AuthDtos.TotpSetupResponse setupTotp(
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return authService.setupTeacherTotp(
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/auth/totp/enable")
    @PreAuthorize("hasRole('TEACHER')")
    public AuthDtos.TotpStatusResponse enableTotp(
            @Valid @RequestBody AuthDtos.TotpVerifyRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return authService.enableTeacherTotp(
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/auth/totp/disable")
    @PreAuthorize("hasRole('TEACHER')")
    public AuthDtos.TotpStatusResponse disableTotp(
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return authService.disableTeacherTotp(
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }
}
