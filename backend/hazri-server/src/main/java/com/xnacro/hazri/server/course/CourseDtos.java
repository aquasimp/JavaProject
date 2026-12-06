package com.xnacro.hazri.server.course;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTO records for courses, rosters, and activation invitations.
 */
public final class CourseDtos {

    private CourseDtos() {
    }

    public record CreateCourseRequest(
            @NotBlank @Size(max = 32) String code,
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 40) String term,
            @NotBlank @Size(max = 40) String batchLabel
    ) {
    }

    public record AddStudentRequest(
            @NotBlank @Size(max = 40) String rollNo,
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email @Size(max = 180) String email
    ) {
    }

    public record ImportRosterJsonRequest(
            @NotBlank @Size(max = 200_000) String csv
    ) {
    }

    public record CourseResponse(
            UUID id,
            String code,
            String name,
            String term,
            String batchLabel,
            UUID ownerTeacherId,
            Instant createdAt
    ) {
    }

    public record AddStudentResponse(
            UUID studentId,
            String rollNo,
            String fullName,
            String email,
            boolean alreadyActive,
            String activationCode,
            Instant activationExpiresAt
    ) {
    }

    public record RosterImportResponse(
            int processedCount,
            List<AddStudentResponse> students
    ) {
    }

    public record RosterEntryResponse(
            UUID id,
            String rollNo,
            String fullName,
            String email,
            boolean activated,
            Instant activatedAt,
            Instant activationExpiresAt
    ) {
    }

    public record AddCoTeacherRequest(
            @NotBlank @Email @Size(max = 180) String email
    ) {
    }

    public record CoTeacherResponse(
            UUID teacherId,
            String fullName,
            String email,
            String employeeId,
            boolean owner
    ) {
    }
}
