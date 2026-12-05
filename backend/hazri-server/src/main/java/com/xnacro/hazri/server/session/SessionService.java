package com.xnacro.hazri.server.session;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.core.exception.VerificationException;
import com.xnacro.hazri.core.geo.RoomAnchorValidator;
import com.xnacro.hazri.core.geo.SessionSecurityEvaluator;
import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.Result;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.rules.VerificationPolicy;
import com.xnacro.hazri.server.admin.AdminService;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.course.Course;
import com.xnacro.hazri.server.course.CourseRepository;
import com.xnacro.hazri.server.course.CourseService;
import com.xnacro.hazri.server.room.Room;
import com.xnacro.hazri.server.room.RoomRepository;
import com.xnacro.hazri.server.room.RoomService;
import com.xnacro.hazri.server.user.UserRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Coordinates opening, extending, closing, cancelling, and querying attendance sessions.
 */
@Service
public class SessionService {

    private final ClassSessionRepository sessionRepository;
    private final CourseRepository courseRepository;
    private final CourseService courseService;
    private final RoomRepository roomRepository;
    private final RoomService roomService;
    private final AdminService adminService;
    private final CryptoService cryptoService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final HazriProperties properties;
    private final Clock clock;

    public SessionService(
            ClassSessionRepository sessionRepository,
            CourseRepository courseRepository,
            CourseService courseService,
            RoomRepository roomRepository,
            RoomService roomService,
            AdminService adminService,
            CryptoService cryptoService,
            AuditService auditService,
            ObjectMapper objectMapper,
            HazriProperties properties,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.courseRepository = courseRepository;
        this.courseService = courseService;
        this.roomRepository = roomRepository;
        this.roomService = roomService;
        this.adminService = adminService;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public SessionDtos.TeacherSessionResponse openSession(
            SessionDtos.OpenSessionRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        Course course = courseService.requireTeacherOwnsCourse(request.courseId(), principal);
        VerificationPolicy policy = adminService.effectivePolicy();
        SecurityMode effectiveMode = adminService.effectiveSecurityMode();
        Instant now = clock.instant();

        OtpMode otpMode = request.otpMode() != null ? request.otpMode() : OtpMode.ROTATING;
        int otpStep = request.otpStepSeconds() != null
                ? request.otpStepSeconds()
                : properties.security().otp().defaultStepSeconds();
        if (otpStep != 15 && otpStep != 30 && otpStep != 60) {
            throw new ValidationException("otpStepSeconds must be 15, 30, or 60");
        }

        int windowMins = request.markingWindowMinutes() != null
                ? request.markingWindowMinutes()
                : properties.attendance().defaultMarkingWindowMinutes();
        int lateMins = request.lateAfterMinutes() != null
                ? request.lateAfterMinutes()
                : properties.attendance().defaultLateAfterMinutes();
        if (lateMins > windowMins) {
            throw new ValidationException("lateAfterMinutes cannot exceed markingWindowMinutes");
        }

        boolean adHoc = request.roomId() == null;
        double bestAccuracy = request.anchorFixes().stream()
                .mapToDouble(SessionDtos.AnchorFix::accuracyM)
                .min()
                .orElse(Double.MAX_VALUE);
        double avgLat = request.anchorFixes().stream().mapToDouble(SessionDtos.AnchorFix::lat).average().orElseThrow();
        double avgLng = request.anchorFixes().stream().mapToDouble(SessionDtos.AnchorFix::lng).average().orElseThrow();
        GeoPoint teacherPoint = new GeoPoint(avgLat, avgLng);

        GeoPoint finalAnchor;
        double finalRadius;
        boolean calibratedRoom = false;
        Map<String, Integer> wifiBaseline = new HashMap<>();

        if (!adHoc) {
            Room room = roomRepository.findById(request.roomId())
                    .orElseThrow(() -> new NotFoundException("Room not found"));
            Result<GeoPoint> roomCheck = RoomAnchorValidator.validateTeacherInRoom(
                    teacherPoint, bestAccuracy, new GeoPoint(room.getCenterLat(), room.getCenterLng()),
                    room.getRadiusM(), policy
            );
            if (roomCheck.isFailure()) {
                ReasonCode code = roomCheck.errorCode().orElse(ReasonCode.TEACHER_NOT_AT_ROOM);
                throw new VerificationException(code, roomCheck.errorMessage().orElse(code.getStudentHint()));
            }
            finalAnchor = new GeoPoint(room.getCenterLat(), room.getCenterLng());
            finalRadius = request.radiusM() != null ? request.radiusM() : room.getRadiusM();
            calibratedRoom = room.getCalibratedAt() != null;
            wifiBaseline.putAll(roomService.parseBaselineJson(room.getWifiBaselineJson()));
        } else {
            if (request.anchorFixes().size() < 5) {
                throw new ValidationException(ReasonCode.LOCATION_INSUFFICIENT,
                        "Capture at least 5 GPS fixes to establish an ad-hoc anchor");
            }
            Result<GeoPoint> adHocCheck = RoomAnchorValidator.validateAdHocAnchor(teacherPoint, bestAccuracy, policy);
            if (adHocCheck.isFailure()) {
                ReasonCode code = adHocCheck.errorCode().orElse(ReasonCode.LOCATION_INSUFFICIENT);
                throw new ValidationException(code, adHocCheck.errorMessage().orElse(code.getStudentHint()));
            }
            finalAnchor = teacherPoint;
            finalRadius = request.radiusM() != null ? request.radiusM() : policy.defaultRadiusM();
        }

        Map<String, Integer> teacherWifi = roomService.hashAndAverageWifi(request.wifiScans());
        teacherWifi.forEach((bssid, rssi) -> wifiBaseline.merge(bssid, rssi, (a, b) -> (a + b) / 2));

        SessionSecurityEvaluator.Assessment assessment = SessionSecurityEvaluator.evaluate(
                request.bleAdvertiseSupported(),
                wifiBaseline.size(),
                calibratedRoom,
                bestAccuracy,
                otpMode,
                policy
        );

        byte[] rawSecret = cryptoService.randomBytes(32);
        String staticCode = otpMode == OtpMode.STATIC ? generateStaticCode() : null;
        String secretEnc = encryptSecretPayload(rawSecret, staticCode);
        String staticHash = staticCode == null ? null : cryptoService.hashWithPepper(staticCode);

        ClassSession session = new ClassSession(
                UUID.randomUUID(),
                course.getId(),
                principal.userId(),
                request.roomId(),
                adHoc,
                SessionStatus.OPEN,
                otpMode,
                otpStep,
                secretEnc,
                staticHash,
                finalAnchor.latitude(),
                finalAnchor.longitude(),
                bestAccuracy,
                objectMapper.writeValueAsString(wifiBaseline),
                request.bleAdvertiseSupported(),
                assessment.level(),
                effectiveMode,
                finalRadius,
                now,
                now.plus(Duration.ofMinutes(windowMins)),
                now.plus(Duration.ofMinutes(lateMins))
        );
        sessionRepository.save(session);

        auditService.record(principal.userId(), "SESSION_OPENED", "ClassSession", session.getId().toString(),
                Map.of("courseId", course.getId().toString(),
                        "securityLevel", assessment.level().name(),
                        "otpMode", otpMode.name()),
                clientIp);

        return toTeacherDto(session, assessment.reasons());
    }

    @Transactional(readOnly = true)
    public SessionDtos.TeacherSessionResponse getTeacherSession(UUID sessionId, AuthenticatedUser principal) {
        ClassSession session = requireSessionTeacher(sessionId, principal);
        VerificationPolicy policy = adminService.effectivePolicy();
        int apCount = roomService.parseBaselineJson(session.getWifiBaselineJson()).size();
        boolean calibrated = isRoomCalibrated(session.getRoomId());
        var assessment = SessionSecurityEvaluator.evaluate(
                session.isBleEnabled(), apCount, calibrated,
                session.getAnchorAccuracyM(), session.getOtpMode(), policy
        );
        return toTeacherDto(session, assessment.reasons());
    }

    @Transactional(readOnly = true)
    public List<SessionDtos.TeacherSessionResponse> listCourseSessions(UUID courseId, AuthenticatedUser principal) {
        courseService.requireTeacherOwnsCourse(courseId, principal);
        VerificationPolicy policy = adminService.effectivePolicy();
        return sessionRepository.findByCourseIdOrderByOpenedAtDesc(courseId).stream()
                .map(session -> {
                    int apCount = roomService.parseBaselineJson(session.getWifiBaselineJson()).size();
                    boolean calibrated = isRoomCalibrated(session.getRoomId());
                    var assessment = SessionSecurityEvaluator.evaluate(
                            session.isBleEnabled(), apCount, calibrated,
                            session.getAnchorAccuracyM(), session.getOtpMode(), policy
                    );
                    return toTeacherDto(session, assessment.reasons());
                })
                .toList();
    }

    private boolean isRoomCalibrated(UUID roomId) {
        if (roomId == null) {
            return false;
        }
        return roomRepository.findById(roomId)
                .map(r -> r.getCalibratedAt() != null)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public List<SessionDtos.ActiveStudentSessionResponse> listActiveStudentSessions(AuthenticatedUser principal) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can query active sessions for self marking");
        }
        Instant now = clock.instant();
        List<ClassSession> active = sessionRepository.findActiveForStudent(principal.userId(), now);
        Map<UUID, Course> courseMap = new HashMap<>();
        for (Course c : courseRepository.findForStudent(principal.userId())) {
            courseMap.put(c.getId(), c);
        }
        return active.stream().map(s -> {
            Course c = courseMap.get(s.getCourseId());
            return new SessionDtos.ActiveStudentSessionResponse(
                    s.getId(),
                    s.getCourseId(),
                    c != null ? c.getCode() : "",
                    c != null ? c.getName() : "",
                    s.getOtpMode(),
                    s.isBleEnabled(),
                    s.getSecurityLevel(),
                    s.getOpenedAt(),
                    s.getLateAfter(),
                    s.getClosesAt()
            );
        }).toList();
    }

    @Transactional
    public SessionDtos.TeacherSessionResponse closeSession(UUID sessionId, AuthenticatedUser principal, String clientIp) {
        ClassSession session = requireSessionTeacher(sessionId, principal);
        session.close(clock.instant());
        sessionRepository.save(session);
        auditService.record(principal.userId(), "SESSION_CLOSED", "ClassSession", session.getId().toString(),
                Map.of(), clientIp);
        return getTeacherSession(sessionId, principal);
    }

    @Transactional
    public SessionDtos.TeacherSessionResponse extendSession(
            UUID sessionId,
            SessionDtos.ExtendSessionRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        ClassSession session = requireSessionTeacher(sessionId, principal);
        Instant now = clock.instant();
        Instant newClosesAt = session.getClosesAt().plus(Duration.ofMinutes(request.extraMinutes()));
        session.extend(newClosesAt, now);
        sessionRepository.save(session);
        auditService.record(principal.userId(), "SESSION_EXTENDED", "ClassSession", session.getId().toString(),
                Map.of("newClosesAt", newClosesAt.toString()), clientIp);
        return getTeacherSession(sessionId, principal);
    }

    @Transactional
    public SessionDtos.TeacherSessionResponse cancelSession(UUID sessionId, AuthenticatedUser principal, String clientIp) {
        ClassSession session = requireSessionTeacher(sessionId, principal);
        session.cancel(clock.instant());
        sessionRepository.save(session);
        auditService.record(principal.userId(), "SESSION_CANCELLED", "ClassSession", session.getId().toString(),
                Map.of(), clientIp);
        return getTeacherSession(sessionId, principal);
    }

    @Transactional
    public void regenerateStaticCode(UUID sessionId, AuthenticatedUser principal, String clientIp) {
        ClassSession session = requireSessionTeacher(sessionId, principal);
        if (session.getOtpMode() != OtpMode.STATIC || session.getStatus() != SessionStatus.OPEN) {
            throw new ValidationException("Static OTP regeneration requires an OPEN STATIC session");
        }
        byte[] rawSecret = decodeSecretBytes(session);
        String newCode = generateStaticCode();
        session.replaceStaticSecret(encryptSecretPayload(rawSecret, newCode), cryptoService.hashWithPepper(newCode));
        sessionRepository.save(session);
        auditService.record(principal.userId(), "STATIC_OTP_REGENERATED", "ClassSession", session.getId().toString(),
                Map.of(), clientIp);
    }

    public ClassSession requireSessionTeacher(UUID sessionId, AuthenticatedUser principal) {
        ClassSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        courseService.requireTeacherOwnsCourse(session.getCourseId(), principal);
        return session;
    }

    public byte[] decodeSecretBytes(ClassSession session) {
        String raw = new String(cryptoService.decryptAesGcm(session.getSecretEnc()), StandardCharsets.UTF_8);
        int sep = raw.indexOf('|');
        String b64 = sep >= 0 ? raw.substring(0, sep) : raw;
        return Base64.getDecoder().decode(b64);
    }

    public String decodeStaticCode(ClassSession session) {
        String raw = new String(cryptoService.decryptAesGcm(session.getSecretEnc()), StandardCharsets.UTF_8);
        int sep = raw.indexOf('|');
        return sep >= 0 ? raw.substring(sep + 1) : null;
    }

    private String encryptSecretPayload(byte[] rawSecret, String staticCode) {
        String base64Secret = Base64.getEncoder().encodeToString(rawSecret);
        String payload = staticCode == null ? base64Secret : base64Secret + "|" + staticCode;
        return cryptoService.encryptAesGcm(payload.getBytes(StandardCharsets.UTF_8));
    }

    private String generateStaticCode() {
        byte[] bytes = cryptoService.randomBytes(4);
        int val = ((bytes[0] & 0x7F) << 24)
                | ((bytes[1] & 0xFF) << 16)
                | ((bytes[2] & 0xFF) << 8)
                | (bytes[3] & 0xFF);
        return String.format(Locale.ROOT, "%06d", val % 1_000_000);
    }

    private static SessionDtos.TeacherSessionResponse toTeacherDto(ClassSession s, List<String> reasons) {
        return new SessionDtos.TeacherSessionResponse(
                s.getId(), s.getCourseId(), s.getRoomId(), s.isAdHoc(),
                s.getStatus(), s.getOtpMode(), s.getOtpStepSeconds(),
                s.isBleEnabled(), s.getSecurityLevel(), s.getSecurityMode(),
                reasons, s.getRadiusM(), s.getOpenedAt(), s.getLateAfter(),
                s.getClosesAt(), s.getClosedAt()
        );
    }
}
