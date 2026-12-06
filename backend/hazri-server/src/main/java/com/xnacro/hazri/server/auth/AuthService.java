package com.xnacro.hazri.server.auth;

import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.Teacher;
import com.xnacro.hazri.server.user.User;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserRole;
import com.xnacro.hazri.server.user.UserStatus;
import com.xnacro.hazri.core.crypto.ConstantTime;
import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.course.RosterEntry;
import com.xnacro.hazri.server.course.RosterEntryRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Handles student account activation, password verification with exponential lockout,
 * HS256 JWT issuance, and rotating refresh tokens with reuse detection.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RosterEntryRepository rosterEntryRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final CryptoService cryptoService;
    private final AuditService auditService;
    private final HazriProperties properties;
    private final Clock clock;

    public AuthService(
            UserRepository userRepository,
            RosterEntryRepository rosterEntryRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            CryptoService cryptoService,
            AuditService auditService,
            HazriProperties properties,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.rosterEntryRepository = rosterEntryRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public AuthDtos.AuthResponse activate(AuthDtos.ActivateRequest request, String clientIp) {
        Instant now = clock.instant();
        String normalizedRoll = request.rollNo().trim();
        String codeHash = cryptoService.hashWithPepper(request.activationCode().trim());

        List<RosterEntry> matchingEntries = rosterEntryRepository
                .findByRollNoIgnoreCaseAndActivatedAtIsNull(normalizedRoll);

        RosterEntry validEntry = matchingEntries.stream()
                .filter(e -> ConstantTime.equals(e.getActivationCodeHash(), codeHash))
                .filter(e -> !now.isAfter(e.getActivationExpiresAt()))
                .findFirst()
                .orElseThrow(() -> new ValidationException("Invalid or expired activation code"));

        Student student = userRepository.findStudentByRollNo(normalizedRoll)
                .orElseThrow(() -> new NotFoundException("Student record not found for roll number"));
        if (student.getStatus() == UserStatus.ACTIVE) {
            throw new ConflictException("Account is already activated");
        }
        if (student.getStatus() == UserStatus.DISABLED) {
            throw new AuthorizationException("Account is disabled");
        }

        student.activateWithPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(student);
        for (RosterEntry entry : matchingEntries) {
            entry.markActivated(now);
            rosterEntryRepository.save(entry);
        }

        auditService.record(student.getId(), "ACCOUNT_ACTIVATED", "User", student.getId().toString(),
                Map.of("rollNo", student.getRollNo()), clientIp);

        return issueTokenPair(student, null);
    }

    @Transactional(noRollbackFor = AuthorizationException.class)
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request, String clientIp) {
        Instant now = clock.instant();
        String id = request.identifier().trim();

        User user = userRepository.findByEmailIgnoreCase(id)
                .or(() -> userRepository.findStudentByRollNo(id).map(User.class::cast))
                .orElseThrow(() -> {
                    auditService.record(null, "LOGIN_FAILED", "User", id,
                            Map.of("reason", "unknown_user"), clientIp);
                    return new AuthorizationException("Invalid credentials");
                });

        if (user.getStatus() == UserStatus.DISABLED) {
            auditService.record(user.getId(), "LOGIN_FAILED", "User", user.getId().toString(),
                    Map.of("reason", "disabled"), clientIp);
            throw new AuthorizationException("Account is disabled");
        }
        if (user.getStatus() == UserStatus.INVITED) {
            throw new AuthorizationException("Account is not activated yet");
        }
        if (user.isLockedAt(now)) {
            auditService.record(user.getId(), "LOGIN_BLOCKED_LOCKED", "User", user.getId().toString(),
                    Map.of("lockedUntil", user.getLockedUntil().toString()), clientIp);
            throw new AuthorizationException("Account temporarily locked due to failed attempts");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now);
            userRepository.save(user);
            String action = user.isLockedAt(now) ? "ACCOUNT_LOCKED" : "LOGIN_FAILED";
            auditService.record(user.getId(), action, "User", user.getId().toString(),
                    Map.of("failedLogins", user.getFailedLogins()), clientIp);
            throw new AuthorizationException("Invalid credentials");
        }

        if (properties.features().teacherTotpEnabled()
                && user instanceof Teacher teacher
                && teacher.isTotpEnabled()) {
            byte[] secret = cryptoService.decryptAesGcm(teacher.getTotpSecretEnc());
            if (!TotpHelper.verify(secret, request.totpCode(), now)) {
                auditService.record(user.getId(), "LOGIN_FAILED_TOTP", "User", user.getId().toString(),
                        Map.of(), clientIp);
                throw new AuthorizationException("Two-factor TOTP code required or invalid");
            }
        }

        user.resetFailedLogins();
        userRepository.save(user);
        auditService.record(user.getId(), "LOGIN_SUCCESS", "User", user.getId().toString(),
                Map.of("role", user.role().name()), clientIp);

        return issueTokenPair(user, normalizeKeyId(request.deviceKeyId()));
    }

    @Transactional(noRollbackFor = AuthorizationException.class)
    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshRequest request, String clientIp) {
        Instant now = clock.instant();
        String tokenHash = cryptoService.hashWithPepper(request.refreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new AuthorizationException("Invalid refresh token"));

        if (existing.isRevoked()) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            auditService.record(existing.getUserId(), "REFRESH_TOKEN_REUSE_DETECTED", "RefreshToken",
                    existing.getFamilyId().toString(), Map.of(), clientIp);
            throw new AuthorizationException("Refresh token reuse detected; session family revoked");
        }

        if (existing.isExpired(now)) {
            existing.revoke(now, null);
            refreshTokenRepository.save(existing);
            throw new AuthorizationException("Refresh token expired");
        }

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new AuthorizationException("User not found"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AuthorizationException("Account is not active");
        }

        String effectiveKeyId = normalizeKeyId(request.deviceKeyId());
        if (effectiveKeyId == null) {
            effectiveKeyId = existing.getDeviceKeyId();
        }

        String rawNewRefresh = cryptoService.randomUrlToken(32);
        UUID newId = UUID.randomUUID();
        RefreshToken replacement = new RefreshToken(
                newId,
                user.getId(),
                existing.getFamilyId(),
                cryptoService.hashWithPepper(rawNewRefresh),
                effectiveKeyId,
                now.plus(properties.security().jwt().refreshTtl())
        );
        existing.revoke(now, newId);
        refreshTokenRepository.save(existing);
        refreshTokenRepository.save(replacement);

        return buildAuthResponse(user, effectiveKeyId, rawNewRefresh, now);
    }

    @Transactional
    public void logout(AuthDtos.LogoutRequest request, AuthenticatedUser principal, String clientIp) {
        String tokenHash = cryptoService.hashWithPepper(request.refreshToken());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (token.getUserId().equals(principal.userId())) {
                refreshTokenRepository.revokeFamily(token.getFamilyId(), clock.instant());
                auditService.record(principal.userId(), "LOGOUT", "RefreshToken",
                        token.getFamilyId().toString(), Map.of(), clientIp);
            }
        });
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse currentProfile(AuthenticatedUser principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new NotFoundException("User not found"));
        return toProfile(user, principal.deviceKeyId());
    }

    @Transactional
    public AuthDtos.TotpSetupResponse setupTeacherTotp(AuthenticatedUser principal, String clientIp) {
        requireTotpFeatureEnabled();
        Teacher teacher = requireTeacher(principal);
        byte[] secretBytes = cryptoService.randomBytes(20);
        String base32 = TotpHelper.encodeBase32(secretBytes);
        teacher.configureTotpPending(cryptoService.encryptAesGcm(secretBytes));
        userRepository.save(teacher);
        auditService.record(teacher.getId(), "TOTP_SETUP_INITIATED", "User", teacher.getId().toString(),
                Map.of(), clientIp);
        return new AuthDtos.TotpSetupResponse(base32, TotpHelper.buildOtpAuthUri(teacher.getEmail(), base32));
    }

    @Transactional
    public AuthDtos.TotpStatusResponse enableTeacherTotp(
            AuthDtos.TotpVerifyRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        requireTotpFeatureEnabled();
        Teacher teacher = requireTeacher(principal);
        if (teacher.getTotpSecretEnc() == null) {
            throw new ValidationException("Run TOTP setup before enabling 2FA");
        }
        byte[] secretBytes = cryptoService.decryptAesGcm(teacher.getTotpSecretEnc());
        if (!TotpHelper.verify(secretBytes, request.code(), clock.instant())) {
            throw new ValidationException("Invalid TOTP verification code");
        }
        teacher.enableTotp();
        userRepository.save(teacher);
        auditService.record(teacher.getId(), "TOTP_ENABLED", "User", teacher.getId().toString(),
                Map.of(), clientIp);
        return new AuthDtos.TotpStatusResponse(true);
    }

    @Transactional
    public AuthDtos.TotpStatusResponse disableTeacherTotp(
            AuthenticatedUser principal,
            String clientIp
    ) {
        requireTotpFeatureEnabled();
        Teacher teacher = requireTeacher(principal);
        teacher.disableTotp();
        userRepository.save(teacher);
        auditService.record(teacher.getId(), "TOTP_DISABLED", "User", teacher.getId().toString(),
                Map.of(), clientIp);
        return new AuthDtos.TotpStatusResponse(false);
    }

    private void requireTotpFeatureEnabled() {
        if (!properties.features().teacherTotpEnabled()) {
            throw new NotFoundException("Teacher TOTP 2FA feature is disabled");
        }
    }

    private Teacher requireTeacher(AuthenticatedUser principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new NotFoundException("User not found"));
        if (!(user instanceof Teacher teacher)) {
            throw new AuthorizationException("TOTP 2FA setup is restricted to teacher accounts");
        }
        return teacher;
    }

    /**
     * Issues a fresh access + refresh token pair for a user (also used after device binding).
     */
    @Transactional
    public AuthDtos.AuthResponse issueTokenPair(User user, String deviceKeyId) {
        Instant now = clock.instant();
        String rawRefresh = cryptoService.randomUrlToken(32);
        RefreshToken entity = new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                UUID.randomUUID(),
                cryptoService.hashWithPepper(rawRefresh),
                deviceKeyId,
                now.plus(properties.security().jwt().refreshTtl())
        );
        refreshTokenRepository.save(entity);
        return buildAuthResponse(user, deviceKeyId, rawRefresh, now);
    }

    private AuthDtos.AuthResponse buildAuthResponse(
            User user,
            String deviceKeyId,
            String rawRefreshToken,
            Instant now
    ) {
        Instant accessExp = now.plus(properties.security().jwt().accessTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("hazri")
                .issuedAt(now)
                .expiresAt(accessExp)
                .subject(user.getId().toString())
                .claim("role", user.role().name());
        if (deviceKeyId != null && !deviceKeyId.isBlank()) {
            claims.claim("deviceKeyId", deviceKeyId);
        }
        String accessToken = jwtEncoder
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();

        return new AuthDtos.AuthResponse(
                accessToken,
                accessExp,
                rawRefreshToken,
                toProfile(user, deviceKeyId)
        );
    }

    public static AuthDtos.UserProfileResponse toProfile(User user, String deviceKeyId) {
        String rollNo = user instanceof Student s ? s.getRollNo() : null;
        String employeeId = user instanceof Teacher t ? t.getEmployeeId() : null;
        return new AuthDtos.UserProfileResponse(
                user.getId(),
                user.role(),
                user.getFullName(),
                user.getEmail(),
                rollNo,
                employeeId,
                deviceKeyId
        );
    }

    private static String normalizeKeyId(String keyId) {
        return (keyId == null || keyId.isBlank()) ? null : keyId.trim();
    }
}
