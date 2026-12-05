package com.xnacro.hazri.server.course;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserRole;
import com.xnacro.hazri.server.user.UserStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages courses, co-teachers, student roster entries, enrollments, and ownership guards.
 */
@Service
public class CourseService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final Duration ACTIVATION_TTL = Duration.ofDays(7);

    private final CourseRepository courseRepository;
    private final CourseTeacherRepository courseTeacherRepository;
    private final RosterEntryRepository rosterEntryRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CryptoService cryptoService;
    private final AuditService auditService;
    private final Clock clock;

    public CourseService(
            CourseRepository courseRepository,
            CourseTeacherRepository courseTeacherRepository,
            RosterEntryRepository rosterEntryRepository,
            EnrollmentRepository enrollmentRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            CryptoService cryptoService,
            AuditService auditService,
            Clock clock
    ) {
        this.courseRepository = courseRepository;
        this.courseTeacherRepository = courseTeacherRepository;
        this.rosterEntryRepository = rosterEntryRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CourseDtos.CourseResponse> listCourses(AuthenticatedUser principal) {
        List<Course> courses = switch (principal.role()) {
            case TEACHER -> courseRepository.findForTeacher(principal.userId());
            case STUDENT -> courseRepository.findForStudent(principal.userId());
            case ADMIN -> courseRepository.findAll();
        };
        return courses.stream().map(CourseService::toDto).toList();
    }

    @Transactional
    public CourseDtos.CourseResponse createCourse(
            CourseDtos.CreateCourseRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        Instant now = clock.instant();
        Course course = new Course(
                UUID.randomUUID(),
                request.code().trim(),
                request.name().trim(),
                request.term().trim(),
                request.batchLabel().trim(),
                principal.userId(),
                now
        );
        courseRepository.save(course);
        auditService.record(principal.userId(), "COURSE_CREATED", "Course", course.getId().toString(),
                Map.of("code", course.getCode()), clientIp);
        return toDto(course);
    }

    @Transactional(readOnly = true)
    public CourseDtos.CourseResponse getCourse(UUID courseId, AuthenticatedUser principal) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        ensureCanReadCourse(course, principal);
        return toDto(course);
    }

    @Transactional
    public CourseDtos.AddStudentResponse addStudent(
            UUID courseId,
            CourseDtos.AddStudentRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        Course course = requireTeacherOwnsCourse(courseId, principal);
        CourseDtos.AddStudentResponse result = addOrUpdateStudentInternal(
                course.getId(),
                request.rollNo().trim(),
                request.fullName().trim(),
                request.email().trim()
        );
        auditService.record(principal.userId(), "ROSTER_STUDENT_ADDED", "Course", course.getId().toString(),
                Map.of("rollNo", result.rollNo()), clientIp);
        return result;
    }

    @Transactional
    public CourseDtos.RosterImportResponse importRosterCsv(
            UUID courseId,
            String csvText,
            AuthenticatedUser principal,
            String clientIp
    ) {
        Course course = requireTeacherOwnsCourse(courseId, principal);
        if (csvText == null || csvText.isBlank()) {
            throw new ValidationException("CSV content must not be empty");
        }
        String[] lines = csvText.split("\\R");
        List<CourseDtos.AddStudentResponse> results = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] cols = line.split(",", -1);
            if (cols.length < 3) {
                throw new ValidationException("Invalid CSV row at line " + (i + 1) + ": expected rollNo,fullName,email");
            }
            String col0 = cols[0].trim();
            String col1 = cols[1].trim();
            String col2 = cols[2].trim();
            if (i == 0 && col0.equalsIgnoreCase("rollno")) {
                continue;
            }
            if (col0.isEmpty() || col1.isEmpty() || !col2.contains("@")) {
                throw new ValidationException("Invalid student fields at CSV line " + (i + 1));
            }
            results.add(addOrUpdateStudentInternal(course.getId(), col0, col1, col2));
        }

        if (results.isEmpty()) {
            throw new ValidationException("CSV contained no student rows");
        }
        auditService.record(principal.userId(), "ROSTER_IMPORTED", "Course", course.getId().toString(),
                Map.of("count", results.size()), clientIp);
        return new CourseDtos.RosterImportResponse(results.size(), List.copyOf(results));
    }

    @Transactional(readOnly = true)
    public List<CourseDtos.RosterEntryResponse> getRoster(UUID courseId, AuthenticatedUser principal) {
        requireTeacherOwnsCourse(courseId, principal);
        return rosterEntryRepository.findByCourseIdOrderByRollNoAsc(courseId).stream()
                .map(entry -> new CourseDtos.RosterEntryResponse(
                        entry.getId(),
                        entry.getRollNo(),
                        entry.getFullName(),
                        entry.getEmail(),
                        entry.getActivatedAt() != null,
                        entry.getActivatedAt(),
                        entry.getActivationExpiresAt()
                ))
                .toList();
    }

    public Course requireTeacherOwnsCourse(UUID courseId, AuthenticatedUser principal) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (principal.role() == UserRole.ADMIN) {
            return course;
        }
        if (principal.role() != UserRole.TEACHER) {
            throw new AuthorizationException("Only teachers can manage course sessions and rosters");
        }
        boolean isOwner = course.getOwnerTeacherId().equals(principal.userId());
        boolean isCoTeacher = courseTeacherRepository.existsByIdCourseIdAndIdTeacherId(courseId, principal.userId());
        if (!isOwner && !isCoTeacher) {
            throw new AuthorizationException("You do not teach this course");
        }
        return course;
    }

    public void ensureCanReadCourse(Course course, AuthenticatedUser principal) {
        if (principal.role() == UserRole.ADMIN) {
            return;
        }
        if (principal.role() == UserRole.TEACHER) {
            requireTeacherOwnsCourse(course.getId(), principal);
            return;
        }
        if (!enrollmentRepository.existsByCourseIdAndStudentId(course.getId(), principal.userId())) {
            throw new AuthorizationException("You are not enrolled in this course");
        }
    }

    private CourseDtos.AddStudentResponse addOrUpdateStudentInternal(
            UUID courseId,
            String rollNo,
            String fullName,
            String email
    ) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ACTIVATION_TTL);

        Student student = userRepository.findStudentByRollNo(rollNo).orElse(null);
        if (student == null) {
            String unguessableInitialHash = passwordEncoder.encode(cryptoService.randomUrlToken(24));
            student = new Student(
                    UUID.randomUUID(),
                    fullName,
                    email,
                    rollNo,
                    unguessableInitialHash,
                    UserStatus.INVITED,
                    now
            );
            userRepository.save(student);
        }

        if (!enrollmentRepository.existsByCourseIdAndStudentId(courseId, student.getId())) {
            enrollmentRepository.save(new Enrollment(UUID.randomUUID(), courseId, student.getId(), now));
        }

        boolean alreadyActive = student.getStatus() == UserStatus.ACTIVE;
        String rawCode = alreadyActive ? null : generateActivationCode();
        String codeHash = alreadyActive
                ? cryptoService.hashWithPepper("ALREADY-ACTIVE-" + UUID.randomUUID())
                : cryptoService.hashWithPepper(rawCode);

        RosterEntry entry = rosterEntryRepository.findByCourseIdAndRollNoIgnoreCase(courseId, rollNo)
                .orElse(null);
        if (entry == null) {
            entry = new RosterEntry(UUID.randomUUID(), courseId, rollNo, fullName, email, codeHash, expiresAt);
            if (alreadyActive) {
                entry.markActivated(now);
            }
        } else if (!alreadyActive) {
            entry.refreshCode(codeHash, expiresAt);
        }
        rosterEntryRepository.save(entry);

        return new CourseDtos.AddStudentResponse(
                student.getId(),
                student.getRollNo(),
                student.getFullName(),
                student.getEmail(),
                alreadyActive,
                rawCode,
                expiresAt
        );
    }

    private String generateActivationCode() {
        byte[] bytes = cryptoService.randomBytes(8);
        StringBuilder sb = new StringBuilder(8);
        for (byte b : bytes) {
            int idx = (b & 0xFF) % CODE_ALPHABET.length();
            sb.append(CODE_ALPHABET.charAt(idx));
        }
        return sb.toString();
    }

    private static CourseDtos.CourseResponse toDto(Course c) {
        return new CourseDtos.CourseResponse(
                c.getId(), c.getCode(), c.getName(), c.getTerm(), c.getBatchLabel(),
                c.getOwnerTeacherId(), c.getCreatedAt()
        );
    }
}
