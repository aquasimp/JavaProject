package com.xnacro.hazri.server.config;

import com.xnacro.hazri.server.attendance.AttemptLocationSampleRepository;
import com.xnacro.hazri.server.attendance.ChallengeRepository;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.RefreshTokenRepository;
import com.xnacro.hazri.server.device.DeviceChallengeRepository;
import com.xnacro.hazri.server.session.ClassSession;
import com.xnacro.hazri.server.session.ClassSessionRepository;
import com.xnacro.hazri.server.session.SessionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Scheduled maintenance jobs driven exclusively by the injected {@link Clock} (§9):
 * auto-closes expired sessions, purges expired challenges & refresh tokens,
 * and deletes raw GPS location samples beyond the configured privacy retention window.
 */
@Component
public class ScheduledMaintenanceJobs {

    private static final Logger log = LoggerFactory.getLogger(ScheduledMaintenanceJobs.class);

    private final ClassSessionRepository sessionRepository;
    private final ChallengeRepository challengeRepository;
    private final DeviceChallengeRepository deviceChallengeRepository;
    private final AttemptLocationSampleRepository locationSampleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;
    private final HazriProperties properties;
    private final Clock clock;

    public ScheduledMaintenanceJobs(
            ClassSessionRepository sessionRepository,
            ChallengeRepository challengeRepository,
            DeviceChallengeRepository deviceChallengeRepository,
            AttemptLocationSampleRepository locationSampleRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuditService auditService,
            HazriProperties properties,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.challengeRepository = challengeRepository;
        this.deviceChallengeRepository = deviceChallengeRepository;
        this.locationSampleRepository = locationSampleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public int autoCloseExpiredSessions() {
        Instant now = clock.instant();
        List<ClassSession> expired = sessionRepository.findByStatusAndClosesAtBefore(SessionStatus.OPEN, now);
        for (ClassSession session : expired) {
            session.close(now);
            sessionRepository.save(session);
            auditService.record(null, "SESSION_AUTO_CLOSED", "ClassSession", session.getId().toString(),
                    Map.of("closedAt", now.toString()), "scheduler");
        }
        if (!expired.isEmpty()) {
            log.info("Auto-closed {} expired attendance session(s)", expired.size());
        }
        return expired.size();
    }

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void purgeExpiredChallengesAndTokens() {
        Instant now = clock.instant();
        int challenges = challengeRepository.deleteExpiredBefore(now);
        int devChallenges = deviceChallengeRepository.deleteExpiredBefore(now);
        int tokens = refreshTokenRepository.deleteExpiredBefore(now);
        if (challenges + devChallenges + tokens > 0) {
            log.debug("Purged {} attendance challenges, {} device challenges, {} refresh tokens",
                    challenges, devChallenges, tokens);
        }
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "UTC")
    @Transactional
    public int purgeExpiredLocationSamples() {
        Instant cutoff = clock.instant().minus(Duration.ofDays(properties.privacy().rawLocationRetentionDays()));
        int deleted = locationSampleRepository.deleteCreatedBefore(cutoff);
        if (deleted > 0) {
            log.info("Privacy retention purge deleted {} raw location sample batch(es) older than {} days",
                    deleted, properties.privacy().rawLocationRetentionDays());
        }
        return deleted;
    }
}
