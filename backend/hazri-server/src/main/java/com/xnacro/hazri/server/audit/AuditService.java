package com.xnacro.hazri.server.audit;

import com.xnacro.hazri.server.common.CryptoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Central append-only security audit writer and hash-chain verifier (§6, §9).
 */
@Service
public class AuditService {

    public static final String GENESIS_HASH = "0".repeat(64);

    private final AuditLogRepository auditLogRepository;
    private final CryptoService cryptoService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AuditService(
            AuditLogRepository auditLogRepository,
            CryptoService cryptoService,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.auditLogRepository = auditLogRepository;
        this.cryptoService = cryptoService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * Appends one hash-chained audit entry. Synchronized to linearize chain tip reads/writes.
     */
    @Transactional
    public synchronized AuditLog record(
            UUID actorId,
            String action,
            String entityType,
            String entityId,
            Map<String, Object> metadata,
            String rawIp
    ) {
        String prevHash = auditLogRepository.findTopByOrderByIdDesc()
                .map(AuditLog::getHash)
                .orElse(GENESIS_HASH);

        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        String metadataJson = serializeMetadata(metadata);
        String ipHash = cryptoService.hashWithPepper(rawIp);
        String hash = computeHash(prevHash, actorId, action, entityType, entityId, metadataJson, ipHash, now);

        AuditLog entry = new AuditLog(
                actorId,
                action,
                entityType,
                entityId,
                metadataJson,
                ipHash,
                now,
                prevHash,
                hash
        );
        return auditLogRepository.save(entry);
    }

    /**
     * Recomputes the full hash chain from genesis and returns tamper status and first broken ID.
     */
    @Transactional(readOnly = true)
    public AuditVerificationResponse verifyChain() {
        List<AuditLog> entries = auditLogRepository.findAllByOrderByIdAsc();
        String expectedPrev = GENESIS_HASH;
        for (AuditLog entry : entries) {
            if (!expectedPrev.equals(entry.getPrevHash())) {
                return new AuditVerificationResponse(false, entries.size(), entry.getId(),
                        "Broken prevHash link at audit row " + entry.getId());
            }
            String expectedHash = computeHash(
                    entry.getPrevHash(),
                    entry.getActorId(),
                    entry.getAction(),
                    entry.getEntityType(),
                    entry.getEntityId(),
                    entry.getMetadataJson(),
                    entry.getIpHash(),
                    entry.getCreatedAt().truncatedTo(ChronoUnit.MILLIS)
            );
            if (!expectedHash.equals(entry.getHash())) {
                return new AuditVerificationResponse(false, entries.size(), entry.getId(),
                        "Content hash mismatch at audit row " + entry.getId());
            }
            expectedPrev = entry.getHash();
        }
        return new AuditVerificationResponse(true, entries.size(), null, "Audit chain intact");
    }

    @Transactional(readOnly = true)
    public List<AuditLog> recent() {
        return auditLogRepository.findTop100ByOrderByIdDesc();
    }

    private String serializeMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return "{}";
        }
        return objectMapper.writeValueAsString(metadata);
    }

    static String computeHash(
            String prevHash,
            UUID actorId,
            String action,
            String entityType,
            String entityId,
            String metadataJson,
            String ipHash,
            Instant createdAt
    ) {
        String canonical = prevHash
                + "|" + (actorId == null ? "" : actorId)
                + "|" + action
                + "|" + entityType
                + "|" + (entityId == null ? "" : entityId)
                + "|" + metadataJson
                + "|" + ipHash
                + "|" + createdAt.toEpochMilli();
        return CryptoService.sha256Hex(canonical.getBytes(StandardCharsets.UTF_8));
    }

    public record AuditVerificationResponse(
            boolean valid,
            int totalEntries,
            Long brokenAtId,
            String message
    ) {
    }
}
