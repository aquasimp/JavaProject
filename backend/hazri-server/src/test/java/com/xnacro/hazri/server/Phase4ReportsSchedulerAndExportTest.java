package com.xnacro.hazri.server;

import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.SecurityLevel;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.otp.OtpMode;
import com.xnacro.hazri.server.attendance.AttemptLocationSample;
import com.xnacro.hazri.server.attendance.AttemptLocationSampleRepository;
import com.xnacro.hazri.server.attendance.AttendanceAttempt;
import com.xnacro.hazri.server.attendance.AttendanceAttemptRepository;
import com.xnacro.hazri.server.attendance.AttendanceRecord;
import com.xnacro.hazri.server.attendance.AttendanceRecordRepository;
import com.xnacro.hazri.server.attendance.AttendanceSource;
import com.xnacro.hazri.server.attendance.Challenge;
import com.xnacro.hazri.server.attendance.ChallengeRepository;
import com.xnacro.hazri.server.config.ScheduledMaintenanceJobs;
import com.xnacro.hazri.server.session.ClassSession;
import com.xnacro.hazri.server.session.ClassSessionRepository;
import com.xnacro.hazri.server.session.SessionStatus;
import com.xnacro.hazri.server.user.UserRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase4ReportsSchedulerAndExportTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ClassSessionRepository sessionRepository;

    @Autowired
    private AttendanceRecordRepository recordRepository;

    @Autowired
    private AttendanceAttemptRepository attemptRepository;

    @Autowired
    private AttemptLocationSampleRepository sampleRepository;

    @Autowired
    private ChallengeRepository challengeRepository;

    @Autowired
    private ScheduledMaintenanceJobs maintenanceJobs;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void reportsExportsDefaultersBunkCalculatorAndScheduledJobsWork() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-p4-" + suffix + "@hazri.test";
        String adminPass = "AdminSecret#1234";
        TestSupport.ensureAdmin(userRepository, passwordEncoder, adminEmail, adminPass);
        String adminToken = TestSupport.login(mockMvc, objectMapper, adminEmail, adminPass, null)
                .get("accessToken").asString();

        String t1Email = "t1-p4-" + suffix + "@hazri.test";
        String t2Email = "t2-p4-" + suffix + "@hazri.test";
        String teacherPass = "TeacherPass#1234";
        mockMvc.perform(post("/api/v1/admin/users/import")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("csv",
                                "EP41-" + suffix + ",Prof. Reports," + t1Email + "," + teacherPass + "\n"
                                        + "EP42-" + suffix + ",Prof. Intruder," + t2Email + "," + teacherPass))))
                .andExpect(status().isOk());

        String t1Token = TestSupport.login(mockMvc, objectMapper, t1Email, teacherPass, null)
                .get("accessToken").asString();
        String t2Token = TestSupport.login(mockMvc, objectMapper, t2Email, teacherPass, null)
                .get("accessToken").asString();

        UUID courseId = UUID.fromString(objectMapper.readTree(mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + t1Token)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CS401-" + suffix,
                                "name", "Algorithms",
                                "term", "Sem-4",
                                "batchLabel", "CSE"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asString());

        // Student with formula-injection attempt inside name!
        String stuRoll = "26P4-" + suffix;
        String stuRes = mockMvc.perform(post("/api/v1/courses/" + courseId + "/students")
                        .header("Authorization", "Bearer " + t1Token)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", stuRoll,
                                "fullName", "=CMD|'/C calc'!A0",
                                "email", "p4stu-" + suffix + "@hazri.test"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode stuNode = objectMapper.readTree(stuRes);
        UUID stuId = UUID.fromString(stuNode.get("studentId").asString());
        String actCode = stuNode.get("activationCode").asString();

        String stuToken = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", stuRoll,
                                "activationCode", actCode,
                                "newPassword", "StudentPass#1234"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("accessToken").asString();

        UUID teacher1Id = userRepository.findByEmailIgnoreCase(t1Email).orElseThrow().getId();
        Instant now = Instant.now();

        // Create 4 closed sessions: 2 PRESENT, 1 PENDING_REVIEW (must NOT count as attended), 1 missed
        for (int i = 1; i <= 4; i++) {
            Instant open = now.minus(5 - i, ChronoUnit.DAYS);
            ClassSession s = new ClassSession(
                    UUID.randomUUID(), courseId, teacher1Id, null, true, SessionStatus.OPEN,
                    OtpMode.ROTATING, 30, "dummy", null, 24.92, 86.22, 10.0, "{}", false,
                    SecurityLevel.MEDIUM, SecurityMode.DEMO, 50.0,
                    open, open.plusSeconds(600), open.plusSeconds(300));
            s.close(open.plusSeconds(600));
            sessionRepository.save(s);

            if (i <= 2) {
                recordRepository.save(new AttendanceRecord(
                        UUID.randomUUID(), s.getId(), stuId, AttendanceStatus.PRESENT,
                        AttendanceSource.SELF, 0, "GPS: OK", "", open.plusSeconds(60), null, null));
            } else if (i == 3) {
                recordRepository.save(new AttendanceRecord(
                        UUID.randomUUID(), s.getId(), stuId, AttendanceStatus.PENDING_REVIEW,
                        AttendanceSource.SELF, 60, "Room proof unavailable", "ROOM_PROOF_UNAVAILABLE",
                        open.plusSeconds(60), null, null));
            }
        }

        // Student self-report: 2/4 = 50%, pendingReviewCount = 1, belowThreshold = true
        mockMvc.perform(get("/api/v1/reports/students/me")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courses[0].heldSessions").value(4))
                .andExpect(jsonPath("$.courses[0].attendedSessions").value(2))
                .andExpect(jsonPath("$.courses[0].pendingReviewCount").value(1))
                .andExpect(jsonPath("$.courses[0].percentage").value(50.0))
                .andExpect(jsonPath("$.courses[0].belowThreshold").value(true));

        // Bunk calculator: T=4, A=2, P=75 -> must attend 4 in a row
        mockMvc.perform(get("/api/v1/reports/students/me/bunk-calculator")
                        .param("courseId", courseId.toString())
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.safe").value(false))
                .andExpect(jsonPath("$.classesMustAttend").value(4));

        // Teacher defaulters list & summary
        mockMvc.perform(get("/api/v1/reports/courses/" + courseId + "/defaulters")
                        .header("Authorization", "Bearer " + t1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rollNo").value(stuRoll))
                .andExpect(jsonPath("$[0].defaulter").value(true));

        // Non-owner teacher cannot export
        mockMvc.perform(get("/api/v1/reports/courses/" + courseId + "/export")
                        .param("format", "csv")
                        .header("Authorization", "Bearer " + t2Token))
                .andExpect(status().isForbidden());

        // CSV export is formula-injection safe (prefixed with single quote)
        MvcResult csvRes = mockMvc.perform(get("/api/v1/reports/courses/" + courseId + "/export")
                        .param("format", "csv")
                        .header("Authorization", "Bearer " + t1Token))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        String csvBody = csvRes.getResponse().getContentAsString();
        assertThat(csvBody).contains("'=CMD|'/C calc'!A0");
        assertThat(csvBody).contains("50.0%");

        // XLSX export produces valid workbook readable by Apache POI
        byte[] xlsxBytes = mockMvc.perform(get("/api/v1/reports/courses/" + courseId + "/export")
                        .param("format", "xlsx")
                        .header("Authorization", "Bearer " + t1Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(2);
            assertThat(wb.getSheetAt(0).getRow(1).getCell(1).getStringCellValue()).isEqualTo(stuRoll);
        }

        // PDF export produces valid %PDF document
        byte[] pdfBytes = mockMvc.perform(get("/api/v1/reports/courses/" + courseId + "/export")
                        .param("format", "pdf")
                        .header("Authorization", "Bearer " + t1Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        // Scheduled jobs: auto-close past-due OPEN session + purge old location samples + purge expired challenges
        ClassSession pastDue = new ClassSession(
                UUID.randomUUID(), courseId, teacher1Id, null, true, SessionStatus.OPEN,
                OtpMode.ROTATING, 30, "dummy", null, 24.92, 86.22, 10.0, "{}", false,
                SecurityLevel.MEDIUM, SecurityMode.DEMO, 50.0,
                now.minusSeconds(1200), now.minusSeconds(60), now.minusSeconds(600));
        sessionRepository.save(pastDue);

        Challenge expiredCh = new Challenge(
                UUID.randomUUID(), pastDue.getId(), stuId, "exp-nonce-" + suffix,
                now.minusSeconds(300), now.minusSeconds(120));
        challengeRepository.save(expiredCh);

        AttendanceAttempt oldAttempt = new AttendanceAttempt(
                UUID.randomUUID(), pastDue.getId(), stuId, "REJECTED", "LOCATION_OUTSIDE", 60, "iphash",
                now.minus(35, ChronoUnit.DAYS));
        attemptRepository.save(oldAttempt);
        sampleRepository.save(new AttemptLocationSample(
                oldAttempt.getId(), "[{\"lat\":24.92}]", now.minus(35, ChronoUnit.DAYS)));

        int closedCount = maintenanceJobs.autoCloseExpiredSessions();
        assertThat(closedCount).isGreaterThanOrEqualTo(1);
        assertThat(sessionRepository.findById(pastDue.getId()).orElseThrow().getStatus())
                .isEqualTo(SessionStatus.CLOSED);

        maintenanceJobs.purgeExpiredChallengesAndTokens();
        assertThat(challengeRepository.findById(expiredCh.getId())).isEmpty();

        int purgedSamples = maintenanceJobs.purgeExpiredLocationSamples();
        assertThat(purgedSamples).isGreaterThanOrEqualTo(1);
        assertThat(sampleRepository.findById(oldAttempt.getId())).isEmpty();
    }
}
