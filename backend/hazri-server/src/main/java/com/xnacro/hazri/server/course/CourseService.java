package com.xnacro.hazri.server.course;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.notification.NotificationGateway;
import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.Teacher;
import com.xnacro.hazri.server.user.User;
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
    private final NotificationGateway notificationGateway;
    private final HazriProperties properties;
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
            NotificationGateway notificationGateway,
            HazriProperties properties,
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
        this.notificationGateway = notificationGateway;
        this.properties = properties;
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
        if (!alreadyActive) {
            courseRepository.findById(courseId).ifPresent(course ->
                    notificationGateway.notifyActivationIssued(email, course.getCode(), expiresAt));
        }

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

    @Transactional(readOnly = true)
    public List<CourseDtos.CoTeacherResponse> listCoTeachers(UUID courseId, AuthenticatedUser principal) {
        requireCoTeacherFeatureEnabled();
        Course course = requireTeacherOwnsCourse(courseId, principal);
        List<CourseDtos.CoTeacherResponse> out = new ArrayList<>();
        userRepository.findById(course.getOwnerTeacherId()).ifPresent(owner -> {
            if (owner instanceof Teacher t) {
                out.add(new CourseDtos.CoTeacherResponse(
                        t.getId(), t.getFullName(), t.getEmail(), t.getEmployeeId(), true));
            }
        });
        for (CourseTeacher link : courseTeacherRepository.findByIdCourseId(courseId)) {
            userRepository.findById(link.getId().getTeacherId()).ifPresent(u -> {
                if (u instanceof Teacher t) {
                    out.add(new CourseDtos.CoTeacherResponse(
                            t.getId(), t.getFullName(), t.getEmail(), t.getEmployeeId(), false));
                }
            });
        }
        return List.copyOf(out);
    }

    @Transactional
    public CourseDtos.CoTeacherResponse addCoTeacher(
            UUID courseId,
            CourseDtos.AddCoTeacherRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        requireCoTeacherFeatureEnabled();
        Course course = requirePrimaryOwnerOrAdmin(courseId, principal);
        User target = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new NotFoundException("Teacher account not found"));
        if (!(target instanceof Teacher teacher) || target.getStatus() != UserStatus.ACTIVE) {
            throw new ValidationException("Target user must be an active teacher");
        }
        if (course.getOwnerTeacherId().equals(teacher.getId())) {
            throw new ConflictException("Teacher is already the primary owner of this course");
        }
        if (courseTeacherRepository.existsByIdCourseIdAndIdTeacherId(courseId, teacher.getId())) {
            throw new ConflictException("Teacher is already a co-teacher on this course");
        }
        courseTeacherRepository.save(new CourseTeacher(courseId, teacher.getId()));
        auditService.record(principal.userId(), "CO_TEACHER_ADDED", "Course", courseId.toString(),
                Map.of("coTeacherId", teacher.getId().toString()), clientIp);
        return new CourseDtos.CoTeacherResponse(
                teacher.getId(), teacher.getFullName(), teacher.getEmail(), teacher.getEmployeeId(), false);
    }

    @Transactional
    public void removeCoTeacher(
            UUID courseId,
            UUID teacherId,
            AuthenticatedUser principal,
            String clientIp
    ) {
        requireCoTeacherFeatureEnabled();
        Course course = requirePrimaryOwnerOrAdmin(courseId, principal);
        if (course.getOwnerTeacherId().equals(teacherId)) {
            throw new ValidationException("Cannot remove primary course owner");
        }
        CourseTeacher.Id linkId = new CourseTeacher.Id(courseId, teacherId);
        if (!courseTeacherRepository.existsById(linkId)) {
            throw new NotFoundException("Co-teacher link not found");
        }
        courseTeacherRepository.deleteById(linkId);
        auditService.record(principal.userId(), "CO_TEACHER_REMOVED", "Course", courseId.toString(),
                Map.of("coTeacherId", teacherId.toString()), clientIp);
    }

    private Course requirePrimaryOwnerOrAdmin(UUID courseId, AuthenticatedUser principal) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (principal.role() != UserRole.ADMIN
                && !(principal.role() == UserRole.TEACHER && course.getOwnerTeacherId().equals(principal.userId()))) {
            throw new AuthorizationException("Only the primary course owner or admin can manage co-teachers");
        }
        return course;
    }

    private void requireCoTeacherFeatureEnabled() {
        if (!properties.features().coTeacherManagementEnabled()) {
            throw new NotFoundException("Co-teacher management feature is disabled");
        }
    }
}
