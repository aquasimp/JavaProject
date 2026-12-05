package com.xnacro.hazri.server.report;

import com.xnacro.hazri.core.calc.BunkCalculator;
import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.server.admin.AdminService;
import com.xnacro.hazri.server.attendance.AttendanceRecord;
import com.xnacro.hazri.server.attendance.AttendanceRecordRepository;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.course.Course;
import com.xnacro.hazri.server.course.CourseRepository;
import com.xnacro.hazri.server.course.CourseService;
import com.xnacro.hazri.server.course.Enrollment;
import com.xnacro.hazri.server.course.EnrollmentRepository;
import com.xnacro.hazri.server.session.ClassSession;
import com.xnacro.hazri.server.session.ClassSessionRepository;
import com.xnacro.hazri.server.session.SessionStatus;
import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.User;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Generates student self-reports, Appendix C bunk calculations, teacher course analytics,
 * defaulter lists, and audited CSV/XLSX/PDF exports (§7, §9, Appendix C).
 */
@Service
public class ReportService {

    public record ExportedFile(String fileName, String contentType, byte[] bytes) {
    }

    private final CourseRepository courseRepository;
    private final CourseService courseService;
    private final EnrollmentRepository enrollmentRepository;
    private final ClassSessionRepository sessionRepository;
    private final AttendanceRecordRepository recordRepository;
    private final UserRepository userRepository;
    private final AdminService adminService;
    private final ReportExporterFactory exporterFactory;
    private final AuditService auditService;

    public ReportService(
            CourseRepository courseRepository,
            CourseService courseService,
            EnrollmentRepository enrollmentRepository,
            ClassSessionRepository sessionRepository,
            AttendanceRecordRepository recordRepository,
            UserRepository userRepository,
            AdminService adminService,
            ReportExporterFactory exporterFactory,
            AuditService auditService
    ) {
        this.courseRepository = courseRepository;
        this.courseService = courseService;
        this.enrollmentRepository = enrollmentRepository;
        this.sessionRepository = sessionRepository;
        this.recordRepository = recordRepository;
        this.userRepository = userRepository;
        this.adminService = adminService;
        this.exporterFactory = exporterFactory;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public ReportDtos.StudentReportResponse studentReport(AuthenticatedUser principal) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can view personal student attendance reports");
        }
        int threshold = adminService.effectiveDefaulterThresholdPercent();
        List<Course> courses = courseRepository.findForStudent(principal.userId());
        Map<UUID, Course> courseById = new HashMap<>();
        for (Course c : courses) {
            courseById.put(c.getId(), c);
        }

        List<AttendanceRecord> myRecords = recordRepository.findByStudentIdOrderByMarkedAtDesc(principal.userId());
        Map<UUID, AttendanceRecord> recordBySession = new HashMap<>();
        for (AttendanceRecord r : myRecords) {
            recordBySession.put(r.getSessionId(), r);
        }

        List<ReportDtos.StudentCourseSummary> summaries = new ArrayList<>();
        Map<UUID, ClassSession> sessionLookup = new HashMap<>();

        for (Course c : courses) {
            List<ClassSession> allCourseSessions = sessionRepository.findByCourseIdOrderByOpenedAtDesc(c.getId());
            for (ClassSession s : allCourseSessions) {
                sessionLookup.put(s.getId(), s);
            }
            List<ClassSession> closed = allCourseSessions.stream()
                    .filter(s -> s.getStatus() == SessionStatus.CLOSED)
                    .toList();

            int present = 0;
            int late = 0;
            int excused = 0;
            for (ClassSession s : closed) {
                AttendanceRecord r = recordBySession.get(s.getId());
                if (r != null) {
                    switch (r.getStatus()) {
                        case PRESENT -> present++;
                        case LATE -> late++;
                        case EXCUSED -> excused++;
                        default -> { }
                    }
                }
            }

            // PENDING_REVIEW across non-cancelled sessions is shown separately per Appendix C.
            int pendingReview = (int) allCourseSessions.stream()
                    .filter(s -> s.getStatus() != SessionStatus.CANCELLED)
                    .map(s -> recordBySession.get(s.getId()))
                    .filter(r -> r != null && r.getStatus() == AttendanceStatus.PENDING_REVIEW)
                    .count();

            int held = closed.size();
            int attended = present + late + excused;
            BunkCalculator.BunkSummary calc = BunkCalculator.calculate(held, attended, threshold);
            boolean belowThreshold = held > 0 && calc.percentage() < threshold;

            summaries.add(new ReportDtos.StudentCourseSummary(
                    c.getId(),
                    c.getCode(),
                    c.getName(),
                    held,
                    attended,
                    present,
                    late,
                    excused,
                    pendingReview,
                    calc.percentage(),
                    belowThreshold,
                    threshold
            ));
        }

        List<ReportDtos.StudentHistoryItem> history = new ArrayList<>();
        for (AttendanceRecord r : myRecords) {
            ClassSession s = sessionLookup.get(r.getSessionId());
            if (s == null) {
                s = sessionRepository.findById(r.getSessionId()).orElse(null);
            }
            if (s == null) {
                continue;
            }
            Course c = courseById.get(s.getCourseId());
            history.add(new ReportDtos.StudentHistoryItem(
                    s.getId(),
                    s.getCourseId(),
                    c != null ? c.getCode() : "",
                    c != null ? c.getName() : "",
                    s.getOpenedAt(),
                    r.getStatus().name(),
                    r.getSource().name(),
                    r.getMarkedAt(),
                    r.getDecisionNote()
            ));
        }

        return new ReportDtos.StudentReportResponse(List.copyOf(summaries), List.copyOf(history));
    }

    @Transactional(readOnly = true)
    public ReportDtos.BunkCalculatorResponse bunkCalculator(UUID courseId, AuthenticatedUser principal) {
        if (principal.role() != UserRole.STUDENT) {
            throw new AuthorizationException("Only students can access the bunk calculator");
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (!enrollmentRepository.existsByCourseIdAndStudentId(courseId, principal.userId())) {
            throw new AuthorizationException("You are not enrolled in this course");
        }

        int threshold = adminService.effectiveDefaulterThresholdPercent();
        List<ClassSession> closedSessions = sessionRepository.findByCourseIdOrderByOpenedAtDesc(courseId).stream()
                .filter(s -> s.getStatus() == SessionStatus.CLOSED)
                .toList();

        List<UUID> closedIds = closedSessions.stream().map(ClassSession::getId).toList();
        Map<UUID, AttendanceRecord> recordBySession = new HashMap<>();
        if (!closedIds.isEmpty()) {
            for (AttendanceRecord r : recordRepository.findBySessionIdIn(closedIds)) {
                if (r.getStudentId().equals(principal.userId())) {
                    recordBySession.put(r.getSessionId(), r);
                }
            }
        }

        int attended = 0;
        for (ClassSession s : closedSessions) {
            AttendanceRecord r = recordBySession.get(s.getId());
            if (r != null && isCountedAttended(r.getStatus())) {
                attended++;
            }
        }

        BunkCalculator.BunkSummary calc = BunkCalculator.calculate(closedSessions.size(), attended, threshold);
        return new ReportDtos.BunkCalculatorResponse(
                course.getId(),
                course.getCode(),
                course.getName(),
                calc.heldSessions(),
                calc.attendedSessions(),
                calc.thresholdPercent(),
                calc.percentage(),
                calc.safe(),
                calc.recoverable(),
                calc.classesCanMiss(),
                calc.classesMustAttend()
        );
    }

    @Transactional(readOnly = true)
    public ReportDtos.CourseSummaryResponse courseSummary(
            UUID courseId,
            Instant from,
            Instant to,
            Integer thresholdOverride,
            AuthenticatedUser principal
    ) {
        Course course = courseService.requireTeacherOwnsCourse(courseId, principal);
        int threshold = thresholdOverride != null
                ? Math.max(1, Math.min(100, thresholdOverride))
                : adminService.effectiveDefaulterThresholdPercent();

        List<ClassSession> closedSessions = sessionRepository.findByCourseIdOrderByOpenedAtDesc(courseId).stream()
                .filter(s -> s.getStatus() == SessionStatus.CLOSED)
                .filter(s -> from == null || !s.getOpenedAt().isBefore(from))
                .filter(s -> to == null || !s.getOpenedAt().isAfter(to))
                .sorted(Comparator.comparing(ClassSession::getOpenedAt))
                .toList();

        List<UUID> closedIds = closedSessions.stream().map(ClassSession::getId).toList();
        Map<UUID, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!closedIds.isEmpty()) {
            for (AttendanceRecord r : recordRepository.findBySessionIdIn(closedIds)) {
                recordsBySession.computeIfAbsent(r.getSessionId(), ignored -> new ArrayList<>()).add(r);
            }
        }

        List<Enrollment> enrollments = enrollmentRepository.findByCourseId(courseId);
        List<UUID> studentIds = enrollments.stream().map(Enrollment::getStudentId).toList();
        Map<UUID, User> users = new HashMap<>();
        for (User u : userRepository.findAllById(studentIds)) {
            users.put(u.getId(), u);
        }

        Map<UUID, Map<UUID, AttendanceRecord>> recordsByStudentAndSession = new HashMap<>();
        for (Map.Entry<UUID, List<AttendanceRecord>> entry : recordsBySession.entrySet()) {
            for (AttendanceRecord r : entry.getValue()) {
                recordsByStudentAndSession
                        .computeIfAbsent(r.getStudentId(), ignored -> new HashMap<>())
                        .put(entry.getKey(), r);
            }
        }

        List<ReportDtos.CourseStudentStat> studentStats = new ArrayList<>();
        int held = closedSessions.size();
        for (Enrollment e : enrollments) {
            User u = users.get(e.getStudentId());
            if (u == null) {
                continue;
            }
            String rollNo = u instanceof Student s ? s.getRollNo() : "";
            Map<UUID, AttendanceRecord> stuRecs = recordsByStudentAndSession.getOrDefault(u.getId(), Map.of());

            int present = 0;
            int late = 0;
            int excused = 0;
            int pending = 0;
            int absent = 0;

            for (ClassSession s : closedSessions) {
                AttendanceRecord r = stuRecs.get(s.getId());
                if (r == null) {
                    absent++;
                } else {
                    switch (r.getStatus()) {
                        case PRESENT -> present++;
                        case LATE -> late++;
                        case EXCUSED -> excused++;
                        case PENDING_REVIEW -> pending++;
                        case ABSENT, REJECTED -> absent++;
                    }
                }
            }
            int attended = present + late + excused;
            double pct = held == 0 ? 100.0 : (attended * 100.0) / held;
            boolean defaulter = held > 0 && pct < threshold;

            studentStats.add(new ReportDtos.CourseStudentStat(
                    u.getId(), rollNo, u.getFullName(),
                    held, attended, present, late, excused, absent, pending,
                    pct, defaulter
            ));
        }
        studentStats.sort(Comparator.comparing(ReportDtos.CourseStudentStat::rollNo, String.CASE_INSENSITIVE_ORDER));

        int totalEnrolled = enrollments.size();
        List<ReportDtos.SessionTrendPoint> trend = new ArrayList<>();
        for (ClassSession s : closedSessions) {
            List<AttendanceRecord> recs = recordsBySession.getOrDefault(s.getId(), List.of());
            int sPresent = (int) recs.stream().filter(r -> r.getStatus() == AttendanceStatus.PRESENT).count();
            int sLate = (int) recs.stream().filter(r -> r.getStatus() == AttendanceStatus.LATE).count();
            int sExcused = (int) recs.stream().filter(r -> r.getStatus() == AttendanceStatus.EXCUSED).count();
            int sPending = (int) recs.stream().filter(r -> r.getStatus() == AttendanceStatus.PENDING_REVIEW).count();
            int sAttended = sPresent + sLate + sExcused;
            double pct = totalEnrolled == 0 ? 0.0 : (sAttended * 100.0) / totalEnrolled;
            trend.add(new ReportDtos.SessionTrendPoint(
                    s.getId(), s.getOpenedAt(), sPresent, sLate, sPending, totalEnrolled, pct
            ));
        }

        return new ReportDtos.CourseSummaryResponse(
                course.getId(),
                course.getCode(),
                course.getName(),
                threshold,
                held,
                List.copyOf(studentStats),
                List.copyOf(trend)
        );
    }

    @Transactional(readOnly = true)
    public List<ReportDtos.CourseStudentStat> defaulters(
            UUID courseId,
            Integer thresholdOverride,
            AuthenticatedUser principal
    ) {
        ReportDtos.CourseSummaryResponse summary = courseSummary(courseId, null, null, thresholdOverride, principal);
        return summary.students().stream()
                .filter(ReportDtos.CourseStudentStat::defaulter)
                .toList();
    }

    @Transactional
    public ExportedFile exportCourseReport(
            UUID courseId,
            String format,
            Instant from,
            Instant to,
            AuthenticatedUser principal,
            String clientIp
    ) {
        ReportDtos.CourseSummaryResponse summary = courseSummary(courseId, from, to, null, principal);
        ReportExporter exporter = exporterFactory.get(format);
        byte[] bytes = exporter.export(summary);

        auditService.record(principal.userId(), "REPORT_EXPORTED", "Course", courseId.toString(),
                Map.of("format", exporter.format(), "studentCount", summary.students().size()), clientIp);

        String safeCode = summary.courseCode().replaceAll("[^A-Za-z0-9_-]", "_");
        String fileName = "hazri-" + safeCode + "." + exporter.fileExtension();
        return new ExportedFile(fileName, exporter.contentType(), bytes);
    }

    private static boolean isCountedAttended(AttendanceStatus status) {
        return status == AttendanceStatus.PRESENT
                || status == AttendanceStatus.LATE
                || status == AttendanceStatus.EXCUSED;
    }
}
