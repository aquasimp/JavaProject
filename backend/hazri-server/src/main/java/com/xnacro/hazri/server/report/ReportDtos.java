package com.xnacro.hazri.server.report;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTO records for student self-reports, bunk calculator,
 * course analytics, defaulters, and exports (§7).
 */
public final class ReportDtos {

    private ReportDtos() {
    }

    public record StudentCourseSummary(
            UUID courseId,
            String courseCode,
            String courseName,
            int heldSessions,
            int attendedSessions,
            int presentCount,
            int lateCount,
            int excusedCount,
            int pendingReviewCount,
            double percentage,
            boolean belowThreshold,
            int thresholdPercent
    ) {
    }

    public record StudentHistoryItem(
            UUID sessionId,
            UUID courseId,
            String courseCode,
            String courseName,
            Instant openedAt,
            String status,
            String source,
            Instant markedAt,
            String decisionNote
    ) {
    }

    public record StudentReportResponse(
            List<StudentCourseSummary> courses,
            List<StudentHistoryItem> history
    ) {
    }

    public record BunkCalculatorResponse(
            UUID courseId,
            String courseCode,
            String courseName,
            int heldSessions,
            int attendedSessions,
            int thresholdPercent,
            double percentage,
            boolean safe,
            boolean recoverable,
            int classesCanMiss,
            int classesMustAttend
    ) {
    }

    public record CourseStudentStat(
            UUID studentId,
            String rollNo,
            String fullName,
            int heldSessions,
            int attendedSessions,
            int presentCount,
            int lateCount,
            int excusedCount,
            int absentCount,
            int pendingReviewCount,
            double percentage,
            boolean defaulter
    ) {
    }

    public record SessionTrendPoint(
            UUID sessionId,
            Instant openedAt,
            int presentCount,
            int lateCount,
            int pendingReviewCount,
            int totalEnrolled,
            double attendancePercentage
    ) {
    }

    public record CourseSummaryResponse(
            UUID courseId,
            String courseCode,
            String courseName,
            int thresholdPercent,
            int totalClosedSessions,
            List<CourseStudentStat> students,
            List<SessionTrendPoint> trend
    ) {
    }
}
