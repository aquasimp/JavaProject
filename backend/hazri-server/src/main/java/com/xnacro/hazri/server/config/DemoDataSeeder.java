package com.xnacro.hazri.server.config;

import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.SecurityLevel;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.server.attendance.AttendanceRecord;
import com.xnacro.hazri.server.attendance.AttendanceRecordRepository;
import com.xnacro.hazri.server.attendance.AttendanceSource;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.course.Course;
import com.xnacro.hazri.server.course.CourseRepository;
import com.xnacro.hazri.server.course.CourseTeacher;
import com.xnacro.hazri.server.course.CourseTeacherRepository;
import com.xnacro.hazri.server.course.Enrollment;
import com.xnacro.hazri.server.course.EnrollmentRepository;
import com.xnacro.hazri.server.course.RosterEntry;
import com.xnacro.hazri.server.course.RosterEntryRepository;
import com.xnacro.hazri.server.course.TimetableSlot;
import com.xnacro.hazri.server.course.TimetableSlotRepository;
import com.xnacro.hazri.server.room.Room;
import com.xnacro.hazri.server.room.RoomRepository;
import com.xnacro.hazri.server.session.ClassSession;
import com.xnacro.hazri.server.session.ClassSessionRepository;
import com.xnacro.hazri.server.session.SessionStatus;
import com.xnacro.hazri.server.user.Admin;
import com.xnacro.hazri.server.user.Student;
import com.xnacro.hazri.server.user.Teacher;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Seeds reproducible demonstration data strictly under the {@code demo} profile (§9):
 * 1 admin, 2 teachers, 1 course ("OOPS with Java"), 29 students with one-time activation codes
 * printed to the console, 1 uncalibrated room, timetable slots, and 3 sample closed sessions.
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    public static final String DEMO_ADMIN_EMAIL = "admin@hazri.edu.in";
    public static final String DEMO_TEACHER1_EMAIL = "anita.sharma@hazri.edu.in";
    public static final String DEMO_TEACHER2_EMAIL = "rajesh.verma@hazri.edu.in";

    private static final List<String> STUDENT_NAMES = List.of(
            "Prince Kumar", "Aarav Sharma", "Ananya Verma", "Rohan Gupta", "Sneha Kumari",
            "Vikash Yadav", "Priya Singh", "Aditya Raj", "Neha Kumari", "Saurabh Jha",
            "Kajal Mishra", "Rahul Kumar", "Pooja Kumari", "Harshvardhan Roy", "Nikita Sinha",
            "Deepak Kumar", "Shruti Kumari", "Manish Tiwari", "Ritu Rani", "Abhishek Kumar",
            "Kavita Kumari", "Nikhil Thakur", "Muskan Kumari", "Vivek Pandey", "Anjali Kumari",
            "Gaurav Kumar", "Swati Jha", "Kunal Kishore", "Pallavi Kumari"
    );

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseTeacherRepository courseTeacherRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final RosterEntryRepository rosterEntryRepository;
    private final RoomRepository roomRepository;
    private final TimetableSlotRepository timetableSlotRepository;
    private final ClassSessionRepository sessionRepository;
    private final AttendanceRecordRepository recordRepository;
    private final PasswordEncoder passwordEncoder;
    private final CryptoService cryptoService;
    private final HazriProperties properties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public DemoDataSeeder(
            UserRepository userRepository,
            CourseRepository courseRepository,
            CourseTeacherRepository courseTeacherRepository,
            EnrollmentRepository enrollmentRepository,
            RosterEntryRepository rosterEntryRepository,
            RoomRepository roomRepository,
            TimetableSlotRepository timetableSlotRepository,
            ClassSessionRepository sessionRepository,
            AttendanceRecordRepository recordRepository,
            PasswordEncoder passwordEncoder,
            CryptoService cryptoService,
            HazriProperties properties,
            Clock clock,
            PlatformTransactionManager transactionManager
    ) {
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.courseTeacherRepository = courseTeacherRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.rosterEntryRepository = rosterEntryRepository;
        this.roomRepository = roomRepository;
        this.timetableSlotRepository = timetableSlotRepository;
        this.sessionRepository = sessionRepository;
        this.recordRepository = recordRepository;
        this.passwordEncoder = passwordEncoder;
        this.cryptoService = cryptoService;
        this.properties = properties;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            transactionTemplate.executeWithoutResult(status -> seedIfMissing());
        } catch (DataIntegrityViolationException ex) {
            if (userRepository.findByEmailIgnoreCase(DEMO_ADMIN_EMAIL).isPresent()) {
                log.info("Demo seed data already committed concurrently by another instance.");
                return;
            }
            throw ex;
        }
    }

    private void seedIfMissing() {
        if (userRepository.findByEmailIgnoreCase(DEMO_ADMIN_EMAIL).isPresent()) {
            log.info("Demo seed data already present; skipping re-seed.");
            return;
        }

        Instant now = clock.instant();
        Admin admin = userRepository.save(new Admin(
                UUID.randomUUID(), "GEC Jamui Admin", DEMO_ADMIN_EMAIL,
                passwordEncoder.encode("Admin@Hazri2026!"), UserStatus.ACTIVE, now));

        Teacher teacher1 = userRepository.save(new Teacher(
                UUID.randomUUID(), "Dr. Anita Sharma", DEMO_TEACHER1_EMAIL, "EMP-CSE-101",
                passwordEncoder.encode("Teacher@Hazri2026!"), UserStatus.ACTIVE, now));

        Teacher teacher2 = userRepository.save(new Teacher(
                UUID.randomUUID(), "Prof. Rajesh Verma", DEMO_TEACHER2_EMAIL, "EMP-CSE-102",
                passwordEncoder.encode("Teacher@Hazri2026!"), UserStatus.ACTIVE, now));

        Room room = roomRepository.save(new Room(
                UUID.randomUUID(), "LH-204", "Academic Block A",
                24.9200, 86.2200, 50.0, null, "{}"));

        Course course = courseRepository.save(new Course(
                UUID.randomUUID(), "CS102", "OOPS with Java",
                "Sem-2", "2026-CSE", teacher1.getId(), now));

        courseTeacherRepository.save(new CourseTeacher(course.getId(), teacher2.getId()));

        String todayDay = now.atZone(ZoneId.of(properties.zone())).getDayOfWeek().name();
        timetableSlotRepository.save(new TimetableSlot(
                UUID.randomUUID(), course.getId(), todayDay, "10:00", "11:00", room.getId()));
        timetableSlotRepository.save(new TimetableSlot(
                UUID.randomUUID(), course.getId(), "FRIDAY", "14:00", "15:00", room.getId()));

        String unguessableInitialHash = passwordEncoder.encode(cryptoService.randomUrlToken(24));
        Instant activationExpiry = now.plus(Duration.ofDays(30));

        StringBuilder banner = new StringBuilder();
        banner.append("\n====================================================================\n");
        banner.append(" HAZRI DEMO DATA SEEDED (DEMO PROFILE ONLY — NEVER USE IN PROD)\n");
        banner.append("====================================================================\n");
        banner.append(" Admin   : ").append(DEMO_ADMIN_EMAIL).append(" / Admin@Hazri2026!\n");
        banner.append(" Teacher1: ").append(DEMO_TEACHER1_EMAIL).append(" / Teacher@Hazri2026!\n");
        banner.append(" Teacher2: ").append(DEMO_TEACHER2_EMAIL).append(" / Teacher@Hazri2026!\n");
        banner.append(" Room    : LH-204 (uncalibrated @ 24.9200, 86.2200, radius 50 m)\n");
        banner.append(" Course  : CS102 - OOPS with Java (29 students)\n");
        banner.append("--------------------------------------------------------------------\n");
        banner.append(" Student One-Time Activation Codes:\n");

        List<Student> students = new java.util.ArrayList<>(29);
        for (int i = 0; i < 29; i++) {
            int num = i + 1;
            String rollNo = String.format(Locale.ROOT, "26CSE%03d", num);
            String fullName = STUDENT_NAMES.get(i);
            String email = rollNo.toLowerCase(Locale.ROOT) + "@student.hazri.edu.in";
            String activationCode = String.format(Locale.ROOT, "HAZR%04d", num);

            Student student = userRepository.save(new Student(
                    UUID.randomUUID(), fullName, email, rollNo,
                    unguessableInitialHash, UserStatus.INVITED, now));
            students.add(student);

            enrollmentRepository.save(new Enrollment(UUID.randomUUID(), course.getId(), student.getId(), now));
            rosterEntryRepository.save(new RosterEntry(
                    UUID.randomUUID(), course.getId(), rollNo, fullName, email,
                    cryptoService.hashWithPepper(activationCode), activationExpiry));

            banner.append(String.format(Locale.ROOT, "   %-10s | %-20s | Code: %s%n",
                    rollNo, fullName, activationCode));
        }
        banner.append("====================================================================\n");

        // Seed 3 historical closed sessions so attendance percentages and bunk calculator show live numbers
        for (int sIdx = 1; sIdx <= 3; sIdx++) {
            Instant opened = now.minus(Duration.ofDays(4L - sIdx));
            Instant lateAfter = opened.plus(Duration.ofMinutes(5));
            Instant closes = opened.plus(Duration.ofMinutes(10));
            String encSecret = cryptoService.encryptAesGcm(
                    Base64.getEncoder().encodeToString(cryptoService.randomBytes(32)).getBytes(StandardCharsets.UTF_8));
            ClassSession past = new ClassSession(
                    UUID.randomUUID(), course.getId(), teacher1.getId(), room.getId(),
                    false, SessionStatus.OPEN, OtpMode.ROTATING, 30, encSecret, null,
                    room.getCenterLat(), room.getCenterLng(), 12.0, "{}", true,
                    SecurityLevel.HIGH, SecurityMode.DEMO, 50.0, opened, closes, lateAfter);
            past.close(closes);
            sessionRepository.save(past);

            for (int i = 0; i < students.size(); i++) {
                // First 2 students miss session 3 so 2/3 = 66.7% triggers the <75% defaulter warning demo!
                if (i < 2 && sIdx == 3) {
                    continue;
                }
                AttendanceStatus status = (i % 7 == 0 && sIdx == 2) ? AttendanceStatus.LATE : AttendanceStatus.PRESENT;
                recordRepository.save(new AttendanceRecord(
                        UUID.randomUUID(), past.getId(), students.get(i).getId(),
                        status, AttendanceSource.SELF, 0, "Seeded historical session", "",
                        opened.plusSeconds(90), null, null));
            }
        }

        log.info("Seeded demo admin={} teachers=2 students=29 course={} room={}",
                admin.getEmail(), course.getCode(), room.getName());
        System.out.println(banner);
    }
}
