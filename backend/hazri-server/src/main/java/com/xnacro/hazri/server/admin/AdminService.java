package com.xnacro.hazri.server.admin;

import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.rules.VerificationPolicy;
import com.xnacro.hazri.server.audit.AuditLog;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.user.Teacher;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Administrative service handling teacher CSV import, live threshold settings, and audit queries.
 */
@Service
public class AdminService {

    private static final String KEY_SECURITY_MODE = "security.mode";
    private static final String KEY_FLAG_THRESHOLD = "risk.flag_threshold";
    private static final String KEY_REJECT_THRESHOLD = "risk.reject_threshold";
    private static final String KEY_DEFAULTER_PERCENT = "attendance.defaulter_percent";
    private static final String KEY_CREDENTIAL_FALLBACK = "security.allow_credential_fallback";

    private final SystemSettingRepository settingRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final HazriProperties properties;
    private final Clock clock;

    public AdminService(
            SystemSettingRepository settingRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            HazriProperties properties,
            Clock clock
    ) {
        this.settingRepository = settingRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public AdminDtos.ImportUsersResponse importTeachers(
            String csvText,
            AuthenticatedUser principal,
            String clientIp
    ) {
        if (csvText == null || csvText.isBlank()) {
            throw new ValidationException("CSV content must not be empty");
        }
        String[] lines = csvText.split("\\R");
        List<AdminDtos.ImportedTeacherSummary> created = new ArrayList<>();
        Instant now = clock.instant();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] cols = line.split(",", -1);
            if (cols.length < 4) {
                throw new ValidationException("Expected CSV columns: employeeId,fullName,email,password at line " + (i + 1));
            }
            String empId = cols[0].trim();
            String fullName = cols[1].trim();
            String email = cols[2].trim();
            String password = cols[3].trim();

            if (i == 0 && empId.equalsIgnoreCase("employeeId")) {
                continue;
            }
            if (empId.isEmpty() || fullName.isEmpty() || !email.contains("@") || password.length() < 10) {
                throw new ValidationException("Invalid teacher fields or short password (< 10 chars) at line " + (i + 1));
            }
            if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
                continue;
            }

            Teacher teacher = new Teacher(
                    UUID.randomUUID(),
                    fullName,
                    email,
                    empId,
                    passwordEncoder.encode(password),
                    UserStatus.ACTIVE,
                    now
            );
            userRepository.save(teacher);
            created.add(new AdminDtos.ImportedTeacherSummary(
                    teacher.getId(), teacher.getEmployeeId(), teacher.getFullName(), teacher.getEmail()));
        }

        auditService.record(principal.userId(), "TEACHERS_IMPORTED", "User", null,
                Map.of("createdCount", created.size()), clientIp);
        return new AdminDtos.ImportUsersResponse(created.size(), List.copyOf(created));
    }

    @Transactional(readOnly = true)
    public AdminDtos.SystemSettingsResponse getSettings() {
        return new AdminDtos.SystemSettingsResponse(
                effectiveSecurityMode(),
                effectiveFlagThreshold(),
                effectiveRejectThreshold(),
                effectiveDefaulterThresholdPercent(),
                effectiveAllowCredentialFallback()
        );
    }

    @Transactional
    public AdminDtos.SystemSettingsResponse updateSettings(
            AdminDtos.UpdateSettingsRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        if (request.rejectThreshold() <= request.flagThreshold()) {
            throw new ValidationException("rejectThreshold must exceed flagThreshold");
        }
        Instant now = clock.instant();
        saveSetting(KEY_SECURITY_MODE, request.securityMode().name(), now, principal.userId());
        saveSetting(KEY_FLAG_THRESHOLD, Integer.toString(request.flagThreshold()), now, principal.userId());
        saveSetting(KEY_REJECT_THRESHOLD, Integer.toString(request.rejectThreshold()), now, principal.userId());
        saveSetting(KEY_DEFAULTER_PERCENT, Integer.toString(request.defaulterThresholdPercent()), now, principal.userId());
        saveSetting(KEY_CREDENTIAL_FALLBACK, Boolean.toString(request.allowCredentialFallback()), now, principal.userId());

        auditService.record(principal.userId(), "ADMIN_SETTINGS_UPDATED", "SystemSetting", "global",
                Map.of("securityMode", request.securityMode().name(),
                        "flagThreshold", request.flagThreshold(),
                        "rejectThreshold", request.rejectThreshold()),
                clientIp);
        return getSettings();
    }

    @Transactional(readOnly = true)
    public SecurityMode effectiveSecurityMode() {
        return settingRepository.findById(KEY_SECURITY_MODE)
                .map(s -> SecurityMode.valueOf(s.getSettingValue()))
                .orElse(properties.security().mode());
    }

    @Transactional(readOnly = true)
    public int effectiveFlagThreshold() {
        return settingRepository.findById(KEY_FLAG_THRESHOLD)
                .map(s -> Integer.parseInt(s.getSettingValue()))
                .orElse(properties.security().risk().flagThreshold());
    }

    @Transactional(readOnly = true)
    public int effectiveRejectThreshold() {
        return settingRepository.findById(KEY_REJECT_THRESHOLD)
                .map(s -> Integer.parseInt(s.getSettingValue()))
                .orElse(properties.security().risk().rejectThreshold());
    }

    @Transactional(readOnly = true)
    public int effectiveDefaulterThresholdPercent() {
        return settingRepository.findById(KEY_DEFAULTER_PERCENT)
                .map(s -> Integer.parseInt(s.getSettingValue()))
                .orElse(properties.attendance().defaulterThresholdPercent());
    }

    @Transactional(readOnly = true)
    public boolean effectiveAllowCredentialFallback() {
        return settingRepository.findById(KEY_CREDENTIAL_FALLBACK)
                .map(s -> Boolean.parseBoolean(s.getSettingValue()))
                .orElse(properties.security().allowCredentialFallback());
    }

    @Transactional(readOnly = true)
    public VerificationPolicy effectivePolicy() {
        VerificationPolicy base = properties.toVerificationPolicy();
        return VerificationPolicy.builder()
                .otpDigits(base.otpDigits())
                .maxWrongOtpAttempts(base.maxWrongOtpAttempts())
                .challengeTtlSeconds(base.challengeTtlSeconds())
                .minDwellMillis(base.minDwellMillis())
                .defaultRadiusM(base.defaultRadiusM())
                .hardRejectRadiusM(base.hardRejectRadiusM())
                .anchorMaxAccuracyM(base.anchorMaxAccuracyM())
                .anchorStrongAccuracyM(base.anchorStrongAccuracyM())
                .maxAcceptableAccuracyM(base.maxAcceptableAccuracyM())
                .accuracyCapM(base.accuracyCapM())
                .maxSampleAgeMs(base.maxSampleAgeMs())
                .minLocationSamples(base.minLocationSamples())
                .maxSpeedMps(base.maxSpeedMps())
                .bleStepSeconds(base.bleStepSeconds())
                .bleAcceptPreviousSteps(base.bleAcceptPreviousSteps())
                .bleMinRssi(base.bleMinRssi())
                .wifiMinBaselineAps(base.wifiMinBaselineAps())
                .wifiPassSimilarity(base.wifiPassSimilarity())
                .wifiFailSimilarity(base.wifiFailSimilarity())
                .wifiMaxScanAgeMs(base.wifiMaxScanAgeMs())
                .flagThreshold(effectiveFlagThreshold())
                .rejectThreshold(effectiveRejectThreshold())
                .allowCredentialFallback(effectiveAllowCredentialFallback())
                .sharedIpClusterThreshold(base.sharedIpClusterThreshold())
                .build();
    }

    @Transactional(readOnly = true)
    public List<AdminDtos.AuditEntryResponse> recentAuditEntries() {
        return auditService.recent().stream().map(AdminService::toAuditDto).toList();
    }

    @Transactional(readOnly = true)
    public AuditService.AuditVerificationResponse verifyAuditChain() {
        return auditService.verifyChain();
    }

    private void saveSetting(String key, String value, Instant now, UUID actorId) {
        SystemSetting setting = settingRepository.findById(key)
                .orElse(new SystemSetting(key, value, now, actorId));
        setting.update(value, now, actorId);
        settingRepository.save(setting);
    }

    private static AdminDtos.AuditEntryResponse toAuditDto(AuditLog log) {
        return new AdminDtos.AuditEntryResponse(
                log.getId(), log.getActorId(), log.getAction(), log.getEntityType(),
                log.getEntityId(), log.getMetadataJson(), log.getCreatedAt(),
                log.getPrevHash(), log.getHash()
        );
    }
}
