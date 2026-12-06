package com.xnacro.hazri.server.session;

import com.xnacro.hazri.core.crypto.ConstantTime;
import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.SessionWindow;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.otp.OtpStrategy;
import com.xnacro.hazri.core.otp.OtpStrategyFactory;
import com.xnacro.hazri.server.admin.AdminService;
import com.xnacro.hazri.server.attendance.AttendanceDtos;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.course.Course;
import com.xnacro.hazri.server.course.CourseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Feature-flagged QR OTP payload &amp; projector display token service
 * ({@code hazri.features.qr-otp-enabled} &amp; {@code hazri.features.projector-mode-enabled}, default false).
 */
@Service
public class ProjectorService {

    private static final Duration MAX_PROJECTOR_TOKEN_TTL = Duration.ofMinutes(15);

    private final ClassSessionRepository sessionRepository;
    private final CourseRepository courseRepository;
    private final SessionService sessionService;
    private final AdminService adminService;
    private final CryptoService cryptoService;
    private final AuditService auditService;
    private final HazriProperties properties;
    private final Clock clock;

    public ProjectorService(
            ClassSessionRepository sessionRepository,
            CourseRepository courseRepository,
            SessionService sessionService,
            AdminService adminService,
            CryptoService cryptoService,
            AuditService auditService,
            HazriProperties properties,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.courseRepository = courseRepository;
        this.sessionService = sessionService;
        this.adminService = adminService;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AttendanceDtos.QrPayloadResponse getQrPayload(UUID sessionId, AuthenticatedUser principal) {
        if (!properties.features().qrOtpEnabled()) {
            throw new NotFoundException("QR OTP feature is disabled");
        }
        ClassSession session = sessionService.requireSessionTeacher(sessionId, principal);
        OtpSnapshot snap = computeCurrentOtp(session);
        String qrContent = "hazri://attend?s=" + session.getId() + "&c=" + snap.currentOtp();
        return new AttendanceDtos.QrPayloadResponse(qrContent, snap.currentOtp(), snap.validUntil());
    }

    @Transactional
    public AttendanceDtos.ProjectorTokenResponse issueProjectorToken(
            UUID sessionId,
            AuthenticatedUser principal,
            String clientIp
    ) {
        if (!properties.features().projectorModeEnabled()) {
            throw new NotFoundException("Projector display feature is disabled");
        }
        ClassSession session = sessionService.requireSessionTeacher(sessionId, principal);
        if (session.getStatus() != SessionStatus.OPEN) {
            throw new ConflictException("Projector token can only be issued for OPEN sessions");
        }
        Instant now = clock.instant();
        Instant candidateExp = now.plus(MAX_PROJECTOR_TOKEN_TTL);
        Instant expiresAt = candidateExp.isBefore(session.getClosesAt()) ? candidateExp : session.getClosesAt();
        long expiresEpoch = expiresAt.getEpochSecond();
        String sig = signProjectorToken(sessionId, expiresEpoch);
        String token = expiresEpoch + "." + sig;

        auditService.record(principal.userId(), "PROJECTOR_TOKEN_ISSUED", "ClassSession", sessionId.toString(),
                Map.of("expiresAt", expiresAt.toString()), clientIp);
        return new AttendanceDtos.ProjectorTokenResponse("/present/" + sessionId + "?token=" + token, token, expiresAt);
    }

    @Transactional(readOnly = true)
    public ProjectorViewData readProjectorView(UUID sessionId, String token) {
        if (!properties.features().projectorModeEnabled()) {
            throw new NotFoundException("Projector display feature is disabled");
        }
        verifyProjectorToken(sessionId, token);
        ClassSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        OtpSnapshot snap = computeCurrentOtp(session);
        Course course = courseRepository.findById(session.getCourseId())
                .orElseThrow(() -> new NotFoundException("Course not found"));
        String qrContent = properties.features().qrOtpEnabled()
                ? "hazri://attend?s=" + session.getId() + "&c=" + snap.currentOtp()
                : null;
        return new ProjectorViewData(
                course.getCode(),
                course.getName(),
                session.getOtpMode(),
                snap.currentOtp(),
                snap.validUntil(),
                qrContent
        );
    }

    private void verifyProjectorToken(UUID sessionId, String token) {
        if (token == null || !token.contains(".")) {
            throw new AuthorizationException("Invalid projector display token");
        }
        String[] parts = token.split("\\.", 2);
        long expiresEpoch;
        try {
            expiresEpoch = Long.parseLong(parts[0]);
        } catch (NumberFormatException ex) {
            throw new AuthorizationException("Invalid projector display token");
        }
        if (clock.instant().getEpochSecond() > expiresEpoch) {
            throw new AuthorizationException("Projector display token expired");
        }
        String expectedSig = signProjectorToken(sessionId, expiresEpoch);
        if (!ConstantTime.equals(expectedSig, parts[1])) {
            throw new AuthorizationException("Invalid projector display token");
        }
    }

    private String signProjectorToken(UUID sessionId, long expiresEpoch) {
        return cryptoService.hashWithPepper("PROJECTOR|" + sessionId + "|" + expiresEpoch);
    }

    private OtpSnapshot computeCurrentOtp(ClassSession session) {
        if (session.getStatus() != SessionStatus.OPEN) {
            throw new ConflictException("Session is not OPEN");
        }
        Instant now = clock.instant();
        int digits = adminService.effectivePolicy().otpDigits();
        byte[] rawSecret = sessionService.decodeSecretBytes(session);
        String staticCode = sessionService.decodeStaticCode(session);

        SessionConfig config = SessionConfig.builder()
                .sessionId(session.getId().toString())
                .open(true)
                .closed(false)
                .window(new SessionWindow(session.getOpenedAt(), session.getLateAfter(), session.getClosesAt()))
                .otpMode(session.getOtpMode())
                .otpStepSeconds(session.getOtpStepSeconds())
                .sessionSecret(rawSecret)
                .staticOtpCode(staticCode)
                .anchor(new GeoPoint(session.getAnchorLat(), session.getAnchorLng()))
                .radiusM(session.getRadiusM())
                .hardRejectRadiusM(adminService.effectivePolicy().hardRejectRadiusM())
                .bleEnabled(session.isBleEnabled())
                .build();

        OtpStrategy strategy = OtpStrategyFactory.create(config, digits);
        String code = strategy.currentCode(now);
        Instant validUntil = session.getOtpMode() == OtpMode.STATIC
                ? session.getClosesAt()
                : strategy.validUntil(now);
        return new OtpSnapshot(code, validUntil);
    }

    private record OtpSnapshot(String currentOtp, Instant validUntil) {
    }

    public record ProjectorViewData(
            String courseCode,
            String courseName,
            OtpMode otpMode,
            String currentOtp,
            Instant validUntil,
            String qrContent
    ) {
    }
}
