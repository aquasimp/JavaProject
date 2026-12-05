package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.core.exception.VerificationException;
import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.BleHit;
import com.xnacro.hazri.core.model.BleScanStatus;
import com.xnacro.hazri.core.model.DeviceBindingState;
import com.xnacro.hazri.core.model.DeviceIntegrityFlags;
import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.LocationSample;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.SessionWindow;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.model.VerificationDecision;
import com.xnacro.hazri.core.model.WifiScan;
import com.xnacro.hazri.core.otp.BleTokenGenerator;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.core.otp.OtpStrategy;
import com.xnacro.hazri.core.otp.OtpStrategyFactory;
import com.xnacro.hazri.core.rules.VerificationPipeline;
import com.xnacro.hazri.core.rules.VerificationPolicy;
import com.xnacro.hazri.server.admin.AdminService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.course.Enrollment;
import com.xnacro.hazri.server.course.EnrollmentRepository;
import com.xnacro.hazri.server.device.DeviceBinding;
import com.xnacro.hazri.server.device.DeviceBindingRepository;
import com.xnacro.hazri.server.device.DeviceBindingStatus;
import com.xnacro.hazri.server.room.RoomService;
import com.xnacro.hazri.server.session.ClassSession;
import com.xnacro.hazri.server.session.ClassSessionRepository;
import com.xnacro.hazri.server.session.SessionDtos;
import com.xnacro.hazri.server.session.SessionService;
import com.xnacro.hazri.server.session.SessionStatus;
import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.User;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserRole;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Coordinates challenge issuance, signed-envelope verification against {@link VerificationPipeline},
 * live monitor aggregation, review resolution, and reasoned overrides.
 */
@Service
public class StandardAttendanceService implements AttendanceOperations {

    private final ClassSessionRepository sessionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final ChallengeRepository challengeRepository;
    private final AttendanceRecordRepository recordRepository;
    private final AttendanceAttemptRepository attemptRepository;
    private final AttemptLocationSampleRepository locationSampleRepository;
    private final DeviceBindingRepository deviceBindingRepository;
    private final UserRepository userRepository;
    private final SessionService sessionService;
    private final RoomService roomService;
    private final AdminService adminService;
    private final CryptoService cryptoService;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final Clock clock;

    public StandardAttendanceService(
            ClassSessionRepository sessionRepository,
            EnrollmentRepository enrollmentRepository,
            ChallengeRepository challengeRepository,
            AttendanceRecordRepository recordRepository,
            AttendanceAttemptRepository attemptRepository,
            AttemptLocationSampleRepository locationSampleRepository,
            DeviceBindingRepository deviceBindingRepository,
            UserRepository userRepository,
            SessionService sessionService,
            RoomService roomService,
            AdminService adminService,
            CryptoService cryptoService,
            ObjectMapper objectMapper,
            Validator validator,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.challengeRepository = challengeRepository;
        this.recordRepository = recordRepository;
        this.attemptRepository = attemptRepository;
        this.locationSampleRepository = locationSampleRepository;
        this.deviceBindingRepository = deviceBindingRepository;
        this.userRepository = userRepository;
        this.sessionService = sessionService;
        this.roomService = roomService;
        this.adminService = adminService;
        this.cryptoService = cryptoService;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AttendanceDtos.AttendanceChallengeResponse issueChallenge(
            UUID sessionId,
            AuthenticatedUser principal,
            String clientIp
    ) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can request attendance challenges");
        }
        ClassSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        Instant now = clock.instant();
        if (session.getStatus() != SessionStatus.OPEN || now.isAfter(session.getClosesAt())) {
            throw new VerificationException(ReasonCode.SESSION_CLOSED, ReasonCode.SESSION_CLOSED.getStudentHint());
        }
        if (!enrollmentRepository.existsByCourseIdAndStudentId(session.getCourseId(), principal.userId())) {
            throw new VerificationException(ReasonCode.NOT_ENROLLED, ReasonCode.NOT_ENROLLED.getStudentHint());
        }

        VerificationPolicy policy = adminService.effectivePolicy();
        int wifiApCount = roomService.parseBaselineJson(session.getWifiBaselineJson()).size();
        boolean requireWifi = wifiApCount >= policy.wifiMinBaselineAps();

        DeviceBinding activeBinding = deviceBindingRepository
                .findFirstByStudentIdAndStatusOrderByBoundAtDesc(principal.userId(), DeviceBindingStatus.ACTIVE)
                .orElse(null);
        boolean requireBiometric = activeBinding == null || !activeBinding.isCredentialFallback();

        Challenge challenge = new Challenge(
                UUID.randomUUID(),
                session.getId(),
                principal.userId(),
                cryptoService.randomUrlToken(24),
                now,
                now.plusSeconds(policy.challengeTtlSeconds())
        );
        challengeRepository.save(challenge);

        return new AttendanceDtos.AttendanceChallengeResponse(
                challenge.getId(),
                challenge.getNonce(),
                challenge.getExpiresAt(),
                new AttendanceDtos.ChallengeRequirements(session.isBleEnabled(), requireWifi, requireBiometric)
        );
    }

    @Override
    @Transactional
    public AttendanceDtos.MarkAttendanceResponse submitAttendance(
            UUID sessionId,
            AttendanceDtos.SignedEnvelopeRequest envelope,
            AuthenticatedUser principal,
            String clientIp
    ) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can mark attendance");
        }

        byte[] exactPayloadBytes = decodeBase64Url(envelope.payload());
        byte[] signatureBytes = decodeBase64StandardOrUrl(envelope.signature());
        AttendanceDtos.SignedAttendancePayload payload = parseAndValidatePayload(exactPayloadBytes);

        if (!sessionId.equals(payload.sessionId())) {
            throw new ValidationException("Payload sessionId does not match request session");
        }
        if (!principal.userId().equals(payload.studentId())) {
            throw new AuthorizationException("Payload studentId does not match authenticated student");
        }

        ClassSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        Instant now = clock.instant();
        VerificationPolicy policy = adminService.effectivePolicy();
        boolean enrolled = enrollmentRepository.existsByCourseIdAndStudentId(session.getCourseId(), principal.userId());

        Challenge challenge = challengeRepository.findById(payload.challengeId()).orElse(null);
        boolean challengeMatches = challenge != null
                && challenge.getSessionId().equals(sessionId)
                && challenge.getStudentId().equals(principal.userId());
        boolean challengeAlreadyConsumed = challengeMatches && challenge.isConsumed();

        AttendanceRecord existingRecord = recordRepository.findBySessionIdAndStudentId(sessionId, principal.userId())
                .orElse(null);
        // Replay of an already-consumed challenge must always surface CHALLENGE_REUSED rather than ALREADY_MARKED.
        AttendanceStatus existingStatusForPipeline = (existingRecord != null && !challengeAlreadyConsumed)
                ? existingRecord.getStatus()
                : null;

        DeviceBinding binding = resolveStudentBinding(principal.userId());
        DeviceBindingState bindingState = binding == null ? DeviceBindingState.NONE : binding.getStatus().toCoreState();
        boolean keyMatchesToken = binding != null
                && binding.getStatus() == DeviceBindingStatus.ACTIVE
                && principal.deviceKeyId() != null
                && binding.getKeyId().equals(principal.deviceKeyId());

        List<AttendanceAttempt> priorAttempts = attemptRepository
                .findBySessionIdAndStudentIdOrderByCreatedAtDesc(sessionId, principal.userId());
        int priorWrongOtps = (int) priorAttempts.stream()
                .filter(a -> a.getReasonCodes().contains(ReasonCode.OTP_INVALID.name()))
                .count();
        int recentRejections = (int) priorAttempts.stream()
                .filter(a -> AttendanceStatus.REJECTED.name().equals(a.getOutcome()))
                .count();

        String ipHash = cryptoService.hashWithPepper(clientIp);
        long otherIpStudents = attemptRepository.countDistinctOtherStudentsByIpSince(
                ipHash, now.minusSeconds(60), principal.userId());
        int sharedIpCount = (int) otherIpStudents + 1;

        SessionConfig sessionConfig = toSessionConfig(session, policy);
        List<LocationSample> samples = mapSamples(payload.location().samples());
        List<WifiScan> wifiScans = mapWifiScans(payload.wifi());
        BleScanStatus bleStatus = payload.ble() != null && payload.ble().scanStatus() != null
                ? payload.ble().scanStatus()
                : BleScanStatus.UNAVAILABLE;
        List<BleHit> bleHits = mapBleHits(payload.ble());
        DeviceIntegrityFlags integrityFlags = mapIntegrityFlags(payload.device());

        byte[] publicKeyDer = binding == null
                ? new byte[0]
                : Base64.getDecoder().decode(binding.getPublicKeyDer());

        VerificationContext context = VerificationContext.builder()
                .evaluatedAt(now)
                .securityMode(session.getSecurityMode())
                .session(sessionConfig)
                .studentId(principal.userId().toString())
                .studentEnrolled(enrolled)
                .existingAttendanceStatus(existingStatusForPipeline)
                .challengeFound(challenge != null)
                .challengeMatchesBinding(challengeMatches)
                .challengeConsumed(challengeAlreadyConsumed)
                .challengeIssuedAt(challenge != null ? challenge.getIssuedAt() : null)
                .challengeExpiresAt(challenge != null ? challenge.getExpiresAt() : null)
                .expectedNonce(challenge != null ? challenge.getNonce() : null)
                .submittedNonce(payload.nonce())
                .deviceBindingState(bindingState)
                .deviceKeyMatchesToken(keyMatchesToken)
                .boundPublicKeyDer(publicKeyDer)
                .signedPayloadBytes(exactPayloadBytes)
                .signatureDerBytes(signatureBytes)
                .strongBiometricUsed(binding != null && binding.isStrongBiometric())
                .credentialFallbackUsed(binding != null && binding.isCredentialFallback())
                .osPatchExpired(binding != null && binding.isOsPatchExpired())
                .integrityFlags(integrityFlags)
                .submittedOtp(payload.otp())
                .priorWrongOtpAttempts(priorWrongOtps)
                .locationSamples(samples)
                .bleScanStatus(bleStatus)
                .bleHits(bleHits)
                .wifiScans(wifiScans)
                .sharedIpDistinctStudentsLast60s(sharedIpCount)
                .recentRejectionsInSession(recentRejections)
                .build();

        VerificationDecision decision = VerificationPipeline.defaultPipeline(policy).evaluate(context);

        if (challengeMatches && !challenge.isConsumed()) {
            challenge.markConsumed(now);
            challengeRepository.save(challenge);
        }

        String joinedCodes = decision.reasonCodes().stream()
                .map(ReasonCode::name)
                .collect(Collectors.joining(","));

        AttendanceAttempt attempt = new AttendanceAttempt(
                UUID.randomUUID(),
                sessionId,
                principal.userId(),
                decision.status().name(),
                joinedCodes,
                decision.riskScore().value(),
                ipHash,
                now
        );
        attemptRepository.save(attempt);
        locationSampleRepository.save(new AttemptLocationSample(
                attempt.getId(),
                objectMapper.writeValueAsString(payload.location().samples()),
                now
        ));

        if (existingRecord == null
                && (decision.status() == AttendanceStatus.PRESENT
                || decision.status() == AttendanceStatus.LATE
                || decision.status() == AttendanceStatus.PENDING_REVIEW)) {
            AttendanceRecord record = new AttendanceRecord(
                    UUID.randomUUID(),
                    sessionId,
                    principal.userId(),
                    decision.status(),
                    AttendanceSource.SELF,
                    decision.riskScore().value(),
                    decision.evidenceSummary(),
                    joinedCodes,
                    now,
                    null,
                    null
            );
            recordRepository.save(record);
        }

        return new AttendanceDtos.MarkAttendanceResponse(
                decision.status(),
                decision.reasonCodes(),
                decision.hint(),
                decision.retryable()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceDtos.LiveSecretsResponse getLiveSecrets(UUID sessionId, AuthenticatedUser principal) {
        ClassSession session = sessionService.requireSessionTeacher(sessionId, principal);
        if (session.getStatus() != SessionStatus.OPEN) {
            throw new ConflictException("Live secrets are available only for OPEN sessions");
        }
        Instant now = clock.instant();
        VerificationPolicy policy = adminService.effectivePolicy();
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
                .hardRejectRadiusM(policy.hardRejectRadiusM())
                .bleEnabled(session.isBleEnabled())
                .build();

        OtpStrategy otpStrategy = OtpStrategyFactory.create(config, policy.otpDigits());
        String currentOtp = otpStrategy.currentCode(now);
        Instant validUntil = session.getOtpMode() == OtpMode.STATIC
                ? session.getClosesAt()
                : otpStrategy.validUntil(now);

        String currentBle = null;
        String nextBle = null;
        Instant bleValidUntil = null;
        if (session.isBleEnabled()) {
            int bleStep = policy.bleStepSeconds();
            long step = Math.floorDiv(now.getEpochSecond(), bleStep);
            currentBle = BleTokenGenerator.tokenHexForStep(rawSecret, step);
            nextBle = BleTokenGenerator.tokenHexForStep(rawSecret, step + 1L);
            bleValidUntil = Instant.ofEpochSecond((step + 1L) * bleStep);
        }

        return new AttendanceDtos.LiveSecretsResponse(
                now,
                session.getOtpMode(),
                currentOtp,
                validUntil,
                session.getOtpStepSeconds(),
                session.isBleEnabled(),
                currentBle,
                nextBle,
                bleValidUntil
        );
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceDtos.LiveMonitorSnapshot getLiveMonitor(UUID sessionId, AuthenticatedUser principal) {
        ClassSession session = sessionService.requireSessionTeacher(sessionId, principal);
        SessionDtos.TeacherSessionResponse sessionDto = sessionService.getTeacherSession(sessionId, principal);

        List<Enrollment> enrollments = enrollmentRepository.findByCourseId(session.getCourseId());
        Map<UUID, AttendanceRecord> recordByStudent = new HashMap<>();
        for (AttendanceRecord r : recordRepository.findBySessionId(sessionId)) {
            recordByStudent.put(r.getStudentId(), r);
        }

        VerificationPolicy policy = adminService.effectivePolicy();
        Map<UUID, List<AttendanceAttempt>> attemptsByStudent = new HashMap<>();
        for (AttendanceAttempt a : attemptRepository.findBySessionIdOrderByCreatedAtDesc(sessionId)) {
            attemptsByStudent.computeIfAbsent(a.getStudentId(), ignored -> new ArrayList<>()).add(a);
        }

        List<UUID> studentIds = enrollments.stream().map(Enrollment::getStudentId).toList();
        Map<UUID, User> users = new HashMap<>();
        for (User u : userRepository.findAllById(studentIds)) {
            users.put(u.getId(), u);
        }

        List<AttendanceDtos.LiveStudentRow> rows = new ArrayList<>();
        int present = 0;
        int late = 0;
        int pending = 0;
        int notYet = 0;
        int absentOrRejected = 0;
        int excused = 0;
        int otpLockedCount = 0;

        for (Enrollment e : enrollments) {
            User u = users.get(e.getStudentId());
            if (u == null) {
                continue;
            }
            String rollNo = u instanceof Student s ? s.getRollNo() : "";
            AttendanceRecord rec = recordByStudent.get(u.getId());
            List<AttendanceAttempt> stuAttempts = attemptsByStudent.getOrDefault(u.getId(), List.of());
            long wrongOtpCount = stuAttempts.stream()
                    .filter(a -> a.getReasonCodes().contains(ReasonCode.OTP_INVALID.name()))
                    .count();
            boolean otpLocked = wrongOtpCount >= policy.maxWrongOtpAttempts()
                    || stuAttempts.stream().anyMatch(a -> a.getReasonCodes().contains(ReasonCode.OTP_LOCKED.name()));
            if (otpLocked) {
                otpLockedCount++;
            }

            if (rec != null) {
                switch (rec.getStatus()) {
                    case PRESENT -> present++;
                    case LATE -> late++;
                    case PENDING_REVIEW -> pending++;
                    case EXCUSED -> excused++;
                    case ABSENT, REJECTED -> absentOrRejected++;
                }
                List<String> codes = parseCodes(rec.getReasonCodes());
                rows.add(new AttendanceDtos.LiveStudentRow(
                        u.getId(), rollNo, u.getFullName(), rec.getStatus().name(), rec.getSource(),
                        rec.getRiskScore(), rec.getEvidenceSummary(), codes, rec.getMarkedAt(),
                        rec.getDecisionNote(), otpLocked
                ));
            } else {
                AttendanceAttempt latestRejected = stuAttempts.isEmpty() ? null : stuAttempts.get(0);
                if (session.getStatus() == SessionStatus.CLOSED || session.getStatus() == SessionStatus.CANCELLED) {
                    absentOrRejected++;
                } else {
                    notYet++;
                }
                String displayStatus = (session.getStatus() == SessionStatus.CLOSED) ? "ABSENT" : "NOT_MARKED";
                List<String> codes = latestRejected == null ? List.of() : parseCodes(latestRejected.getReasonCodes());
                rows.add(new AttendanceDtos.LiveStudentRow(
                        u.getId(), rollNo, u.getFullName(), displayStatus, null,
                        latestRejected == null ? null : latestRejected.getRiskScore(),
                        latestRejected == null ? "" : "Last attempt: " + latestRejected.getOutcome(),
                        codes,
                        latestRejected == null ? null : latestRejected.getCreatedAt(),
                        null, otpLocked
                ));
            }
        }

        rows.sort(Comparator.comparing(AttendanceDtos.LiveStudentRow::rollNo, String.CASE_INSENSITIVE_ORDER));
        List<AttendanceDtos.LiveStudentRow> flagged = rows.stream()
                .filter(r -> AttendanceStatus.PENDING_REVIEW.name().equals(r.status()))
                .toList();

        AttendanceDtos.LiveMonitorResponse response = new AttendanceDtos.LiveMonitorResponse(
                sessionDto,
                new AttendanceDtos.LiveMonitorCounts(present, late, pending, notYet, absentOrRejected, excused, otpLockedCount),
                List.copyOf(rows),
                flagged
        );
        String etagPayload = objectMapper.writeValueAsString(response);
        String etag = "\"" + CryptoService.sha256Hex(etagPayload.getBytes(StandardCharsets.UTF_8)).substring(0, 24) + "\"";
        return new AttendanceDtos.LiveMonitorSnapshot(etag, response);
    }

    @Override
    @Transactional
    public AttendanceDtos.LiveStudentRow reviewPending(
            UUID sessionId,
            UUID studentId,
            AttendanceDtos.ReviewRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        ClassSession session = sessionService.requireSessionTeacher(sessionId, principal);
        AttendanceRecord record = recordRepository.findBySessionIdAndStudentId(session.getId(), studentId)
                .orElseThrow(() -> new NotFoundException("Attendance record not found for student"));

        AttendanceStatus finalStatus;
        if (request.approve()) {
            finalStatus = (request.finalStatus() == AttendanceStatus.LATE)
                    ? AttendanceStatus.LATE
                    : AttendanceStatus.PRESENT;
        } else {
            finalStatus = AttendanceStatus.ABSENT;
        }
        record.resolveReview(finalStatus, principal.userId(), request.note());
        recordRepository.save(record);

        User student = userRepository.findById(studentId).orElse(null);
        return toLiveRow(record, student);
    }

    @Override
    @Transactional
    public AttendanceDtos.LiveStudentRow overrideAttendance(
            UUID sessionId,
            UUID studentId,
            AttendanceDtos.OverrideRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        ClassSession session = sessionService.requireSessionTeacher(sessionId, principal);
        if (!enrollmentRepository.existsByCourseIdAndStudentId(session.getCourseId(), studentId)) {
            throw new ValidationException("Student is not enrolled in this session's course");
        }
        Instant now = clock.instant();
        AttendanceRecord record = recordRepository.findBySessionIdAndStudentId(session.getId(), studentId)
                .orElse(null);
        if (record == null) {
            record = new AttendanceRecord(
                    UUID.randomUUID(),
                    session.getId(),
                    studentId,
                    request.status(),
                    AttendanceSource.TEACHER_OVERRIDE,
                    0,
                    "Teacher manual override",
                    "",
                    now,
                    principal.userId(),
                    request.reason().trim()
            );
        }
        record.applyOverride(request.status(), principal.userId(), request.reason());
        recordRepository.save(record);

        User student = userRepository.findById(studentId).orElse(null);
        return toLiveRow(record, student);
    }

    private DeviceBinding resolveStudentBinding(UUID studentId) {
        DeviceBinding active = deviceBindingRepository
                .findFirstByStudentIdAndStatusOrderByBoundAtDesc(studentId, DeviceBindingStatus.ACTIVE)
                .orElse(null);
        if (active != null) {
            return active;
        }
        return deviceBindingRepository.findTopByStudentIdOrderByBoundAtDesc(studentId).orElse(null);
    }

    private SessionConfig toSessionConfig(ClassSession session, VerificationPolicy policy) {
        byte[] rawSecret = sessionService.decodeSecretBytes(session);
        String staticCode = sessionService.decodeStaticCode(session);
        Map<String, Integer> wifiBaseline = roomService.parseBaselineJson(session.getWifiBaselineJson());
        return SessionConfig.builder()
                .sessionId(session.getId().toString())
                .open(session.getStatus() == SessionStatus.OPEN)
                .closed(session.getStatus() == SessionStatus.CLOSED || session.getStatus() == SessionStatus.CANCELLED)
                .window(new SessionWindow(session.getOpenedAt(), session.getLateAfter(), session.getClosesAt()))
                .otpMode(session.getOtpMode())
                .otpStepSeconds(session.getOtpStepSeconds())
                .sessionSecret(rawSecret)
                .staticOtpCode(staticCode)
                .anchor(new GeoPoint(session.getAnchorLat(), session.getAnchorLng()))
                .anchorAccuracyM(session.getAnchorAccuracyM())
                .calibratedRoom(session.getRoomId() != null)
                .radiusM(session.getRadiusM())
                .hardRejectRadiusM(policy.hardRejectRadiusM())
                .bleEnabled(session.isBleEnabled())
                .wifiBaseline(wifiBaseline)
                .build();
    }

    private AttendanceDtos.SignedAttendancePayload parseAndValidatePayload(byte[] exactPayloadBytes) {
        AttendanceDtos.SignedAttendancePayload payload;
        try {
            payload = objectMapper.readValue(exactPayloadBytes, AttendanceDtos.SignedAttendancePayload.class);
        } catch (JacksonException ex) {
            throw new ValidationException("Malformed signed attendance payload JSON");
        }
        Set<ConstraintViolation<AttendanceDtos.SignedAttendancePayload>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            ConstraintViolation<AttendanceDtos.SignedAttendancePayload> first = violations.iterator().next();
            throw new ValidationException(first.getPropertyPath() + ": " + first.getMessage());
        }
        return payload;
    }

    private static byte[] decodeBase64Url(String encoded) {
        try {
            return Base64.getUrlDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Invalid Base64URL payload encoding");
        }
    }

    private static byte[] decodeBase64StandardOrUrl(String encoded) {
        String trimmed = encoded.trim();
        try {
            return Base64.getDecoder().decode(trimmed);
        } catch (IllegalArgumentException ex) {
            try {
                return Base64.getUrlDecoder().decode(trimmed);
            } catch (IllegalArgumentException ex2) {
                throw new ValidationException("Invalid Base64 signature encoding");
            }
        }
    }

    private static List<LocationSample> mapSamples(List<AttendanceDtos.LocationSampleDto> dtos) {
        if (dtos == null) {
            return List.of();
        }
        return dtos.stream()
                .map(s -> new LocationSample(
                        new GeoPoint(s.lat(), s.lng()),
                        s.accuracyM(),
                        s.ageMs(),
                        s.isMock(),
                        s.provider() == null ? "fused" : s.provider(),
                        s.elapsedRealtimeNanos()
                ))
                .toList();
    }

    private List<WifiScan> mapWifiScans(AttendanceDtos.WifiPayload wifi) {
        if (wifi == null || wifi.scans() == null) {
            return List.of();
        }
        return wifi.scans().stream()
                .map(w -> new WifiScan(
                        cryptoService.hashWithPepper(w.bssid().trim().toLowerCase(Locale.ROOT)),
                        w.rssiDbm(),
                        w.ageMs()
                ))
                .toList();
    }

    private static List<BleHit> mapBleHits(AttendanceDtos.BlePayload ble) {
        if (ble == null || ble.hits() == null) {
            return List.of();
        }
        return ble.hits().stream()
                .map(h -> new BleHit(h.token().trim().toLowerCase(Locale.ROOT), h.rssi(), h.ageMs()))
                .toList();
    }

    private static DeviceIntegrityFlags mapIntegrityFlags(AttendanceDtos.DevicePayload device) {
        if (device == null || device.flags() == null) {
            return DeviceIntegrityFlags.clean();
        }
        AttendanceDtos.IntegrityFlagsDto f = device.flags();
        return new DeviceIntegrityFlags(
                f.debuggable(), f.emulator(), f.rootSuspected(),
                f.developerOptions(), f.usbDebugging(), f.mockProviderApps()
        );
    }

    private static List<String> parseCodes(String joined) {
        if (joined == null || joined.isBlank()) {
            return List.of();
        }
        return Arrays.stream(joined.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static AttendanceDtos.LiveStudentRow toLiveRow(AttendanceRecord rec, User student) {
        String rollNo = student instanceof Student s ? s.getRollNo() : "";
        String fullName = student != null ? student.getFullName() : "";
        return new AttendanceDtos.LiveStudentRow(
                rec.getStudentId(),
                rollNo,
                fullName,
                rec.getStatus().name(),
                rec.getSource(),
                rec.getRiskScore(),
                rec.getEvidenceSummary(),
                parseCodes(rec.getReasonCodes()),
                rec.getMarkedAt(),
                rec.getDecisionNote(),
                false
        );
    }
}
