package com.xnacro.hazri.server.admin;

import com.xnacro.hazri.core.model.SecurityMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Admin request and response DTO records for teacher import, settings, and audit review.
 */
public final class AdminDtos {

    private AdminDtos() {
    }

    public record ImportUsersRequest(
            @NotBlank @Size(max = 200_000) String csv
    ) {
    }

    public record ImportedTeacherSummary(
            UUID id,
            String employeeId,
            String fullName,
            String email
    ) {
    }

    public record ImportUsersResponse(
            int createdCount,
            List<ImportedTeacherSummary> teachers
    ) {
    }

    public record SystemSettingsResponse(
            SecurityMode securityMode,
            int flagThreshold,
            int rejectThreshold,
            int defaulterThresholdPercent,
            boolean allowCredentialFallback
    ) {
    }

    public record UpdateSettingsRequest(
            @NotNull SecurityMode securityMode,
            @Min(10) @Max(99) int flagThreshold,
            @Min(20) @Max(500) int rejectThreshold,
            @Min(1) @Max(100) int defaulterThresholdPercent,
            boolean allowCredentialFallback
    ) {
    }

    public record AuditEntryResponse(
            Long id,
            UUID actorId,
            String action,
            String entityType,
            String entityId,
            String metadataJson,
            Instant createdAt,
            String prevHash,
            String hash
    ) {
    }
}
