package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.core.model.AttendanceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Authoritative attendance outcome per (session, student) with domain-guarded review and override methods (§6, §8).
 */
@Entity
@Table(name = "attendance_records")
public class AttendanceRecord {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private AttendanceStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 24)
    private AttendanceSource source;

    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @Column(name = "evidence_summary", nullable = false, columnDefinition = "TEXT")
    private String evidenceSummary;

    @Column(name = "reason_codes", nullable = false, columnDefinition = "TEXT")
    private String reasonCodes;

    @Column(name = "marked_at", nullable = false)
    private Instant markedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    protected AttendanceRecord() {
    }

    public AttendanceRecord(
            UUID id,
            UUID sessionId,
            UUID studentId,
            AttendanceStatus status,
            AttendanceSource source,
            int riskScore,
            String evidenceSummary,
            String reasonCodes,
            Instant markedAt,
            UUID decidedBy,
            String decisionNote
    ) {
        this.id = Objects.requireNonNull(id);
        this.sessionId = Objects.requireNonNull(sessionId);
        this.studentId = Objects.requireNonNull(studentId);
        this.status = Objects.requireNonNull(status);
        this.source = Objects.requireNonNull(source);
        this.riskScore = riskScore;
        this.evidenceSummary = evidenceSummary == null ? "" : evidenceSummary;
        this.reasonCodes = reasonCodes == null ? "" : reasonCodes;
        this.markedAt = Objects.requireNonNull(markedAt);
        this.decidedBy = decidedBy;
        this.decisionNote = decisionNote;
    }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public UUID getStudentId() { return studentId; }
    public AttendanceStatus getStatus() { return status; }
    public AttendanceSource getSource() { return source; }
    public int getRiskScore() { return riskScore; }
    public String getEvidenceSummary() { return evidenceSummary; }
    public String getReasonCodes() { return reasonCodes; }
    public Instant getMarkedAt() { return markedAt; }
    public UUID getDecidedBy() { return decidedBy; }
    public String getDecisionNote() { return decisionNote; }

    public void resolveReview(AttendanceStatus finalStatus, UUID teacherId, String note) {
        if (this.status != AttendanceStatus.PENDING_REVIEW) {
            throw new ConflictException("Record is not pending review");
        }
        if (finalStatus != AttendanceStatus.PRESENT
                && finalStatus != AttendanceStatus.LATE
                && finalStatus != AttendanceStatus.ABSENT) {
            throw new ValidationException("Review status must be PRESENT, LATE, or ABSENT");
        }
        this.status = finalStatus;
        this.source = AttendanceSource.REVIEW_APPROVED;
        this.decidedBy = Objects.requireNonNull(teacherId);
        this.decisionNote = note;
    }

    public void applyOverride(AttendanceStatus newStatus, UUID teacherId, String mandatoryReason) {
        if (mandatoryReason == null || mandatoryReason.isBlank()) {
            throw new ValidationException("Override reason is mandatory");
        }
        if (newStatus != AttendanceStatus.PRESENT
                && newStatus != AttendanceStatus.LATE
                && newStatus != AttendanceStatus.ABSENT
                && newStatus != AttendanceStatus.EXCUSED) {
            throw new ValidationException("Override status must be PRESENT, LATE, ABSENT, or EXCUSED");
        }
        this.status = newStatus;
        this.source = AttendanceSource.TEACHER_OVERRIDE;
        this.decidedBy = Objects.requireNonNull(teacherId);
        this.decisionNote = mandatoryReason.trim();
    }
}
