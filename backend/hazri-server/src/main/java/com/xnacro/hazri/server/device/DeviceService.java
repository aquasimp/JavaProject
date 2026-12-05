package com.xnacro.hazri.server.device;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.core.exception.VerificationException;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthDtos;
import com.xnacro.hazri.server.auth.AuthService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.course.EnrollmentRepository;
import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.User;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages single-active-device binding, key attestation verification, and teacher/admin approvals (§5.5).
 */
@Service
public class DeviceService {

    private static final Duration DEVICE_CHALLENGE_TTL = Duration.ofMinutes(5);

    private final DeviceChallengeRepository challengeRepository;
    private final DeviceBindingRepository bindingRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final DeviceAttestationVerifier attestationVerifier;
    private final AuthService authService;
    private final CryptoService cryptoService;
    private final AuditService auditService;
    private final Clock clock;

    public DeviceService(
            DeviceChallengeRepository challengeRepository,
            DeviceBindingRepository bindingRepository,
            EnrollmentRepository enrollmentRepository,
            UserRepository userRepository,
            DeviceAttestationVerifier attestationVerifier,
            AuthService authService,
            CryptoService cryptoService,
            AuditService auditService,
            Clock clock
    ) {
        this.challengeRepository = challengeRepository;
        this.bindingRepository = bindingRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userRepository = userRepository;
        this.attestationVerifier = attestationVerifier;
        this.authService = authService;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public DeviceDtos.DeviceChallengeResponse issueChallenge(AuthenticatedUser principal, String clientIp) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can bind personal attendance devices");
        }
        Instant now = clock.instant();
        DeviceChallenge challenge = new DeviceChallenge(
                UUID.randomUUID(),
                principal.userId(),
                cryptoService.randomUrlToken(24),
                now,
                now.plus(DEVICE_CHALLENGE_TTL)
        );
        challengeRepository.save(challenge);
        auditService.record(principal.userId(), "DEVICE_CHALLENGE_ISSUED", "DeviceChallenge",
                challenge.getId().toString(), Map.of(), clientIp);
        return new DeviceDtos.DeviceChallengeResponse(challenge.getId(), challenge.getNonce(), challenge.getExpiresAt());
    }

    @Transactional(noRollbackFor = VerificationException.class)
    public DeviceDtos.DeviceBindingResponse bindDevice(
            DeviceDtos.BindDeviceRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can bind personal attendance devices");
        }
        Instant now = clock.instant();
        DeviceChallenge challenge = challengeRepository.findById(request.challengeId())
                .orElseThrow(() -> new VerificationException(ReasonCode.CHALLENGE_INVALID,
                        ReasonCode.CHALLENGE_INVALID.getStudentHint()));
        if (!challenge.getStudentId().equals(principal.userId())) {
            throw new VerificationException(ReasonCode.CHALLENGE_INVALID,
                    ReasonCode.CHALLENGE_INVALID.getStudentHint());
        }
        if (challenge.isConsumed()) {
            throw new VerificationException(ReasonCode.CHALLENGE_REUSED,
                    ReasonCode.CHALLENGE_REUSED.getStudentHint());
        }
        if (challenge.isExpired(now)) {
            throw new VerificationException(ReasonCode.CHALLENGE_EXPIRED,
                    ReasonCode.CHALLENGE_EXPIRED.getStudentHint());
        }
        challenge.markConsumed(now);
        challengeRepository.save(challenge);

        byte[] publicKeyBytes;
        try {
            publicKeyBytes = Base64.getDecoder().decode(request.publicKeyDer().trim());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("publicKeyDer must be valid Base64 X.509 DER bytes");
        }
        String keyId = CryptoService.sha256Hex(publicKeyBytes);

        AttestationResult attResult = attestationVerifier.verify(
                publicKeyBytes,
                request.attestationChain() == null ? List.of() : request.attestationChain(),
                challenge.getNonce(),
                request.credentialFallback()
        );
        if (!attResult.valid()) {
            auditService.record(principal.userId(), "DEVICE_ATTESTATION_FAILED", "DeviceBinding", keyId,
                    Map.of("reason", attResult.failureReason() == null ? "invalid" : attResult.failureReason()),
                    clientIp);
            throw new VerificationException(ReasonCode.ATTESTATION_FAILED,
                    ReasonCode.ATTESTATION_FAILED.getStudentHint());
        }

        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new NotFoundException("User not found"));

        DeviceBinding existingActive = bindingRepository
                .findFirstByStudentIdAndStatusOrderByBoundAtDesc(principal.userId(), DeviceBindingStatus.ACTIVE)
                .orElse(null);

        if (existingActive != null && existingActive.getKeyId().equals(keyId)) {
            AuthDtos.AuthResponse refreshedAuth = authService.issueTokenPair(user, keyId);
            return toDto(existingActive, user, refreshedAuth);
        }

        DeviceBindingStatus targetState = existingActive == null
                ? DeviceBindingStatus.ACTIVE
                : DeviceBindingStatus.PENDING;

        DeviceBinding binding = new DeviceBinding(
                UUID.randomUUID(),
                principal.userId(),
                Base64.getEncoder().encodeToString(publicKeyBytes),
                keyId,
                attResult.trustLevel(),
                attResult.summaryJson(),
                request.deviceModel().trim(),
                request.osVersion().trim(),
                targetState,
                now,
                attResult.strongBiometricRequired(),
                attResult.credentialFallbackUsed(),
                attResult.osPatchExpired()
        );
        bindingRepository.save(binding);

        AuthDtos.AuthResponse auth = null;
        if (targetState == DeviceBindingStatus.ACTIVE) {
            auth = authService.issueTokenPair(user, keyId);
            auditService.record(principal.userId(), "DEVICE_BOUND", "DeviceBinding", binding.getId().toString(),
                    Map.of("trustLevel", attResult.trustLevel().name(), "keyId", keyId), clientIp);
        } else {
            auditService.record(principal.userId(), "DEVICE_BIND_PENDING", "DeviceBinding", binding.getId().toString(),
                    Map.of("trustLevel", attResult.trustLevel().name(), "keyId", keyId), clientIp);
        }
        return toDto(binding, user, auth);
    }

    @Transactional(readOnly = true)
    public DeviceDtos.DeviceBindingResponse getMyDevice(AuthenticatedUser principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new NotFoundException("User not found"));
        DeviceBinding active = bindingRepository
                .findFirstByStudentIdAndStatusOrderByBoundAtDesc(principal.userId(), DeviceBindingStatus.ACTIVE)
                .orElse(null);
        if (active != null) {
            return toDto(active, user, null);
        }
        DeviceBinding latest = bindingRepository.findTopByStudentIdOrderByBoundAtDesc(principal.userId())
                .orElse(null);
        if (latest != null) {
            return toDto(latest, user, null);
        }
        return new DeviceDtos.DeviceBindingResponse(
                null, user.getId(), user.getFullName(),
                user instanceof Student s ? s.getRollNo() : null,
                null, null, "NONE", null, null, false, false, null, null
        );
    }

    @Transactional(readOnly = true)
    public List<DeviceDtos.DeviceBindingResponse> listPending(AuthenticatedUser principal) {
        List<DeviceBinding> list = switch (principal.role()) {
            case ADMIN -> bindingRepository.findByStatusOrderByBoundAtAsc(DeviceBindingStatus.PENDING);
            case TEACHER -> bindingRepository.findPendingForTeacher(principal.userId(), DeviceBindingStatus.PENDING);
            case STUDENT -> throw new AuthorizationException("Students cannot view device approval queues");
        };
        return list.stream().map(b -> {
            User student = userRepository.findById(b.getStudentId()).orElse(null);
            return toDto(b, student, null);
        }).toList();
    }

    @Transactional
    public DeviceDtos.DeviceBindingResponse approveDevice(
            UUID bindingId,
            AuthenticatedUser principal,
            String clientIp
    ) {
        DeviceBinding binding = requirePendingManageable(bindingId, principal);
        List<DeviceBinding> oldActives = bindingRepository.findByStudentIdAndStatus(
                binding.getStudentId(), DeviceBindingStatus.ACTIVE);
        for (DeviceBinding old : oldActives) {
            old.revoke(principal.userId());
            bindingRepository.save(old);
        }
        binding.approve(principal.userId());
        bindingRepository.save(binding);

        auditService.record(principal.userId(), "DEVICE_CHANGE_APPROVED", "DeviceBinding", binding.getId().toString(),
                Map.of("studentId", binding.getStudentId().toString(), "keyId", binding.getKeyId()), clientIp);

        User student = userRepository.findById(binding.getStudentId()).orElse(null);
        return toDto(binding, student, null);
    }

    @Transactional
    public DeviceDtos.DeviceBindingResponse rejectDevice(
            UUID bindingId,
            AuthenticatedUser principal,
            String clientIp
    ) {
        DeviceBinding binding = requirePendingManageable(bindingId, principal);
        binding.reject(principal.userId());
        bindingRepository.save(binding);

        auditService.record(principal.userId(), "DEVICE_CHANGE_REJECTED", "DeviceBinding", binding.getId().toString(),
                Map.of("studentId", binding.getStudentId().toString()), clientIp);

        User student = userRepository.findById(binding.getStudentId()).orElse(null);
        return toDto(binding, student, null);
    }

    private DeviceBinding requirePendingManageable(UUID bindingId, AuthenticatedUser principal) {
        if (principal.role() == UserRole.STUDENT) {
            throw new AuthorizationException("Students cannot approve or reject devices");
        }
        DeviceBinding binding = bindingRepository.findById(bindingId)
                .orElseThrow(() -> new NotFoundException("Device binding request not found"));
        if (principal.role() == UserRole.TEACHER
                && !enrollmentRepository.teacherTeachesStudent(principal.userId(), binding.getStudentId())) {
            throw new AuthorizationException("You do not teach any course for this student");
        }
        if (binding.getStatus() != DeviceBindingStatus.PENDING) {
            throw new ConflictException("Device binding is not in PENDING state");
        }
        return binding;
    }

    private static DeviceDtos.DeviceBindingResponse toDto(
            DeviceBinding binding,
            User user,
            AuthDtos.AuthResponse auth
    ) {
        String name = user != null ? user.getFullName() : "";
        String rollNo = user instanceof Student s ? s.getRollNo() : null;
        return new DeviceDtos.DeviceBindingResponse(
                binding.getId(),
                binding.getStudentId(),
                name,
                rollNo,
                binding.getKeyId(),
                binding.getTrustLevel(),
                binding.getStatus().name(),
                binding.getDeviceModel(),
                binding.getOsVersion(),
                binding.isStrongBiometric(),
                binding.isCredentialFallback(),
                binding.getBoundAt(),
                auth
        );
    }
}
