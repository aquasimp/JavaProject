package com.xnacro.hazri.server;

import com.xnacro.hazri.core.model.AttendanceStatus;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.server.attendance.AttendanceRecordRepository;
import com.xnacro.hazri.server.attendance.Challenge;
import com.xnacro.hazri.server.attendance.ChallengeRepository;
import com.xnacro.hazri.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase3AttendanceAndAttackIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ChallengeRepository challengeRepository;

    @Autowired
    private AttendanceRecordRepository recordRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void fullHappyPathLiveMonitorReviewOverrideAndAllAttackVectorsWork() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-p3-" + suffix + "@hazri.test";
        String adminPass = "AdminSecret#1234";
        TestSupport.ensureAdmin(userRepository, passwordEncoder, adminEmail, adminPass);
        String adminToken = TestSupport.login(mockMvc, objectMapper, adminEmail, adminPass, null)
                .get("accessToken").asString();

        // Import teacher
        String teacherEmail = "teacher-p3-" + suffix + "@hazri.test";
        String teacherPass = "TeacherPass#1234";
        mockMvc.perform(post("/api/v1/admin/users/import")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "csv", "EMPP3-" + suffix + ",Prof. Security," + teacherEmail + "," + teacherPass
                        ))))
                .andExpect(status().isOk());
        String teacherToken = TestSupport.login(mockMvc, objectMapper, teacherEmail, teacherPass, null)
                .get("accessToken").asString();

        // Create & calibrate room
        String roomId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "CS-Lab-" + suffix,
                                "building", "Main",
                                "centerLat", 24.9200,
                                "centerLng", 86.2200,
                                "radiusM", 50.0
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asString();

        // Create course & add 4 students: stu1 (happy path), stu2 (attacks/pending), stu3 (unbound), stu4 (outside/not enrolled)
        String courseId = objectMapper.readTree(mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CS301-" + suffix,
                                "name", "Security Engineering",
                                "term", "Sem-3",
                                "batchLabel", "CSE"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asString();

        StudentHandle stu1 = createAndActivateStudent(teacherToken, courseId, "26P3A" + suffix);
        StudentHandle stu2 = createAndActivateStudent(teacherToken, courseId, "26P3B" + suffix);
        StudentHandle stu3 = createAndActivateStudent(teacherToken, courseId, "26P3C" + suffix);
        StudentHandle stuReview = createAndActivateStudent(teacherToken, courseId, "26P3R" + suffix);
        StudentHandle stuOtpLock = createAndActivateStudent(teacherToken, courseId, "26P3L" + suffix);

        // Unenrolled outsider student in another course
        String otherCourseId = objectMapper.readTree(mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "OTHER-" + suffix,
                                "name", "Other Course",
                                "term", "Sem-3",
                                "batchLabel", "ECE"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asString();
        StudentHandle outsider = createAndActivateStudent(teacherToken, otherCourseId, "26OUT" + suffix);

        // Bind stu1 device (first device -> ACTIVE + fresh token carrying deviceKeyId)
        KeyPair stu1Key = genP256();
        BoundDevice stu1Device = bindDevice(stu1, stu1Key, "Pixel 8");
        assertThat(stu1Device.status()).isEqualTo("ACTIVE");

        // Bind stu2 device, then attempt a second phone bind -> PENDING -> teacher approves
        KeyPair stu2Key = genP256();
        BoundDevice stu2Device = bindDevice(stu2, stu2Key, "Moto G");
        assertThat(stu2Device.status()).isEqualTo("ACTIVE");

        KeyPair stu2PhoneBKey = genP256();
        BoundDevice stu2SecondBind = bindDevice(stu2, stu2PhoneBKey, "Friend Phone");
        assertThat(stu2SecondBind.status()).isEqualTo("PENDING");
        // Teacher lists pending and sees stu2's request, then approves -> old key REVOKED, new key ACTIVE
        mockMvc.perform(get("/api/v1/devices/pending")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + stu2SecondBind.bindingId() + "')]").exists());

        mockMvc.perform(post("/api/v1/devices/" + stu2SecondBind.bindingId() + "/approve")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Re-login stu2 with new bound keyId so JWT matches active key
        String stu2NewKeyToken = TestSupport.login(
                        mockMvc, objectMapper, stu2.rollNo(), stu2.password(), stu2SecondBind.keyId())
                .get("accessToken").asString();
        stu2 = new StudentHandle(stu2.id(), stu2.rollNo(), stu2.password(), stu2NewKeyToken);

        // Bind outsider and stuReview devices
        KeyPair outsiderKey = genP256();
        BoundDevice outsiderDevice = bindDevice(outsider, outsiderKey, "Galaxy A15");
        KeyPair stuReviewKey = genP256();
        BoundDevice stuReviewDev = bindDevice(stuReview, stuReviewKey, "Redmi Note 13");

        // Switch admin settings to STRICT temporarily so STRICT session tests run with STRICT mode snapshot
        mockMvc.perform(put("/api/v1/admin/settings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"securityMode\":\"STRICT\",\"flagThreshold\":40,\"rejectThreshold\":100,\"defaulterThresholdPercent\":75,\"allowCredentialFallback\":false}"))
                .andExpect(status().isOk());

        // Teacher opens BLE-enabled STRICT session inside room
        String sessionId = objectMapper.readTree(mockMvc.perform(post("/api/v1/sessions")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "courseId", courseId,
                                "roomId", roomId,
                                "otpMode", "ROTATING",
                                "otpStepSeconds", 30,
                                "markingWindowMinutes", 15,
                                "lateAfterMinutes", 10,
                                "bleAdvertiseSupported", true,
                                "anchorFixes", List.of(Map.of("lat", 24.92001, "lng", 86.22001, "accuracyM", 8.0))
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        // Teacher fetches live secrets (Cache-Control: no-store)
        JsonNode secrets = objectMapper.readTree(mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/live-secrets")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString());
        String otp = secrets.get("currentOtp").asString();
        String bleToken = secrets.get("currentBleToken").asString();

        // Student cannot read live-secrets
        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/live-secrets")
                        .header("Authorization", "Bearer " + stu1Device.token()))
                .andExpect(status().isForbidden());

        // 1. Happy path: stu1 marks PRESENT after dwell > 2000ms
        JsonNode ch1 = requestChallenge(stu1Device.token(), sessionId);
        Thread.sleep(2100);
        Map<String, Object> env1 = buildSignedEnvelope(
                sessionId, stu1.id(), ch1.get("challengeId").asString(), ch1.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                stu1Key
        );
        MvcResult mark1 = mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu1Device.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(env1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PRESENT"))
                .andReturn();
        // Anti-oracle verification: no riskScore, distance, radius, or coordinates in student response
        String mark1Body = mark1.getResponse().getContentAsString();
        assertThat(mark1Body).doesNotContain("riskScore").doesNotContain("24.92").doesNotContain("radius");

        // 2. Attack: Replay captured valid request (env1) -> REJECTED + CHALLENGE_REUSED
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu1Device.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(env1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("CHALLENGE_REUSED"));

        // 3. Idempotency: stu1 requests fresh challenge & submits again -> PRESENT + ALREADY_MARKED, single DB row
        JsonNode ch1b = requestChallenge(stu1Device.token(), sessionId);
        Map<String, Object> env1b = buildSignedEnvelope(
                sessionId, stu1.id(), ch1b.get("challengeId").asString(), ch1b.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                stu1Key
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu1Device.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(env1b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PRESENT"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("ALREADY_MARKED"));
        assertThat(recordRepository.findBySessionIdAndStudentId(UUID.fromString(sessionId), UUID.fromString(stu1.id()))).isPresent();

        // 4. Teacher live monitor ETag + 304 Not Modified
        MvcResult live1 = mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/live")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.present").value(1))
                .andReturn();
        String etag = live1.getResponse().getHeader("ETag");
        assertThat(etag).isNotBlank();
        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/live")
                        .header("Authorization", "Bearer " + teacherToken)
                        .header("If-None-Match", etag))
                .andExpect(status().isNotModified());

        // 5. Attack: Unbound device (stu3) -> DEVICE_NOT_BOUND
        JsonNode ch3 = requestChallenge(stu3.token(), sessionId);
        Map<String, Object> env3 = buildSignedEnvelope(
                sessionId, stu3.id(), ch3.get("challengeId").asString(), ch3.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                genP256()
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu3.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(env3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("DEVICE_NOT_BOUND"));

        // 6. Attack: Not enrolled student (outsider) -> challenge 422 NOT_ENROLLED
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance/challenge")
                        .header("Authorization", "Bearer " + outsiderDevice.token()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOT_ENROLLED"));

        // 7. Attack: Student A's JWT with Student B's studentId inside signed payload -> 403
        Map<String, Object> mismatchedPayloadEnv = buildSignedEnvelope(
                sessionId, stu2.id(), ch1b.get("challengeId").asString(), ch1b.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED", List.of(), stu1Key
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu1Device.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatchedPayloadEnv)))
                .andExpect(status().isForbidden());

        // 8. Attack: Tampered payload bytes after signing -> SIGNATURE_INVALID
        JsonNode chTamper = requestChallenge(stu2.token(), sessionId);
        Map<String, Object> validForStu2 = buildSignedEnvelope(
                sessionId, stu2.id(), chTamper.get("challengeId").asString(), chTamper.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                stu2PhoneBKey
        );
        byte[] origBytes = Base64.getUrlDecoder().decode((String) validForStu2.get("payload"));
        String tamperedJson = new String(origBytes, StandardCharsets.UTF_8).replace(otp, "000000");
        Map<String, Object> tamperedEnv = Map.of(
                "payload", Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedJson.getBytes(StandardCharsets.UTF_8)),
                "signature", validForStu2.get("signature")
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu2.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tamperedEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("SIGNATURE_INVALID"));

        // 9. Attack: Wrong key signing -> SIGNATURE_INVALID
        JsonNode chWrongKey = requestChallenge(stu2.token(), sessionId);
        Map<String, Object> wrongKeyEnv = buildSignedEnvelope(
                sessionId, stu2.id(), chWrongKey.get("challengeId").asString(), chWrongKey.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                genP256()
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu2.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongKeyEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("SIGNATURE_INVALID"));

        // 10. Attack: Expired nonce -> CHALLENGE_EXPIRED
        JsonNode chExpired = requestChallenge(stu2.token(), sessionId);
        UUID expiredChId = UUID.fromString(chExpired.get("challengeId").asString());
        Challenge expEntity = challengeRepository.findById(expiredChId).orElseThrow();
        jdbcTemplate.update("UPDATE challenges SET expires_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(120)), expiredChId);
        Map<String, Object> expEnv = buildSignedEnvelope(
                sessionId, stu2.id(), expiredChId.toString(), expEntity.getNonce(),
                otp, classroomSamples(false), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                stu2PhoneBKey
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu2.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(expEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("CHALLENGE_EXPIRED"));

        // 11. Attack: Mock flag in STRICT session -> MOCK_LOCATION
        JsonNode chMock = requestChallenge(stu2.token(), sessionId);
        Map<String, Object> mockEnv = buildSignedEnvelope(
                sessionId, stu2.id(), chMock.get("challengeId").asString(), chMock.get("nonce").asString(),
                otp, classroomSamples(true), "COMPLETED", List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)),
                stu2PhoneBKey
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu2.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mockEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("MOCK_LOCATION"));

        // 12. Attack: Far location (~334m away) -> LOCATION_OUTSIDE
        JsonNode chFar = requestChallenge(stu2.token(), sessionId);
        List<Map<String, Object>> farSamples = List.of(
                sample(24.92301, 86.22001, 8.0, 1200, false, 1_000_000_000L),
                sample(24.92302, 86.22002, 8.5, 700, false, 2_000_000_000L),
                sample(24.92300, 86.22000, 7.5, 200, false, 3_000_000_000L)
        );
        Map<String, Object> farEnv = buildSignedEnvelope(
                sessionId, stu2.id(), chFar.get("challengeId").asString(), chFar.get("nonce").asString(),
                otp, farSamples, "COMPLETED", List.of(), stu2PhoneBKey
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stu2.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(farEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("LOCATION_OUTSIDE"));

        // 13. PENDING_REVIEW (clean student, BLE UNAVAILABLE -> risk 60) -> Teacher approves -> then manual override requires reason
        JsonNode chBleOff = requestChallenge(stuReviewDev.token(), sessionId);
        Thread.sleep(2100);
        Map<String, Object> bleOffEnv = buildSignedEnvelope(
                sessionId, stuReview.id(), chBleOff.get("challengeId").asString(), chBleOff.get("nonce").asString(),
                otp, classroomSamples(false), "UNAVAILABLE", List.of(), stuReviewKey
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stuReviewDev.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bleOffEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PENDING_REVIEW"));

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/records/" + stuReview.id() + "/review")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"approve\":true,\"finalStatus\":\"PRESENT\",\"note\":\"Verified visually in row 2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.source").value("REVIEW_APPROVED"));

        // Override without reason fails Bean Validation; valid override succeeds
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/records/" + stuReview.id() + "/override")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"status\":\"EXCUSED\",\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/records/" + stuReview.id() + "/override")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"status\":\"EXCUSED\",\"reason\":\"Representing college at hackathon\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXCUSED"))
                .andExpect(jsonPath("$.source").value("TEACHER_OVERRIDE"));

        // 14. Attack: 5 wrong OTPs -> 6th submission with correct OTP is OTP_LOCKED
        KeyPair stuOtpKey = genP256();
        BoundDevice stuOtpDev = bindDevice(stuOtpLock, stuOtpKey, "OnePlus 12");
        for (int i = 0; i < 5; i++) {
            JsonNode chOtp = requestChallenge(stuOtpDev.token(), sessionId);
            Map<String, Object> wrongOtpEnv = buildSignedEnvelope(
                    sessionId, stuOtpLock.id(), chOtp.get("challengeId").asString(), chOtp.get("nonce").asString(),
                    "000001", classroomSamples(false), "COMPLETED",
                    List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)), stuOtpKey
            );
            mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                            .header("Authorization", "Bearer " + stuOtpDev.token())
                            .contentType(APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(wrongOtpEnv)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.outcome").value("REJECTED"))
                    .andExpect(jsonPath("$.reasonCodes[0]").value("OTP_INVALID"));
        }
        JsonNode chLocked = requestChallenge(stuOtpDev.token(), sessionId);
        Map<String, Object> lockedEnv = buildSignedEnvelope(
                sessionId, stuOtpLock.id(), chLocked.get("challengeId").asString(), chLocked.get("nonce").asString(),
                otp, classroomSamples(false), "COMPLETED",
                List.of(Map.of("token", bleToken, "rssi", -60, "ageMs", 300)), stuOtpKey
        );
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance")
                        .header("Authorization", "Bearer " + stuOtpDev.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lockedEnv)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCodes[0]").value("OTP_LOCKED"));

        // Live monitor reflects otpLocked = true
        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/live")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.otpLocked").value(1));

        // 15. Closed session blocks new challenges
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/close")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance/challenge")
                        .header("Authorization", "Bearer " + stu3.token()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SESSION_CLOSED"));

        // Verify entire audit hash chain remained valid across all Phase 3 operations
        mockMvc.perform(get("/api/v1/admin/audit/verify")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    private StudentHandle createAndActivateStudent(String teacherToken, String courseId, String rollNo) throws Exception {
        String stuRes = mockMvc.perform(post("/api/v1/courses/" + courseId + "/students")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", rollNo,
                                "fullName", "Student " + rollNo,
                                "email", rollNo.toLowerCase() + "@hazri.test"
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String code = objectMapper.readTree(stuRes).get("activationCode").asString();
        String pass = "StudentSecret#1234";
        JsonNode auth = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", rollNo,
                                "activationCode", code,
                                "newPassword", pass
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return new StudentHandle(
                auth.get("user").get("id").asString(),
                rollNo,
                pass,
                auth.get("accessToken").asString()
        );
    }

    private BoundDevice bindDevice(StudentHandle student, KeyPair keyPair, String model) throws Exception {
        JsonNode devCh = objectMapper.readTree(mockMvc.perform(post("/api/v1/devices/challenge")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        String pubB64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        JsonNode bindRes = objectMapper.readTree(mockMvc.perform(post("/api/v1/devices/bind")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "challengeId", devCh.get("challengeId").asString(),
                                "publicKeyDer", pubB64,
                                "attestationChain", List.of(),
                                "deviceModel", model,
                                "osVersion", "Android 15",
                                "credentialFallback", false
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        String boundToken = bindRes.hasNonNull("auth")
                ? bindRes.get("auth").get("accessToken").asString()
                : student.token();
        return new BoundDevice(
                bindRes.get("id").asString(),
                bindRes.get("keyId").asString(),
                bindRes.get("status").asString(),
                boundToken
        );
    }

    private JsonNode requestChallenge(String token, String sessionId) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance/challenge")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private Map<String, Object> buildSignedEnvelope(
            String sessionId,
            String studentId,
            String challengeId,
            String nonce,
            String otp,
            List<Map<String, Object>> samples,
            String bleStatus,
            List<Map<String, Object>> bleHits,
            KeyPair signingKey
    ) throws Exception {
        Map<String, Object> payloadMap = new LinkedHashMap<>();
        payloadMap.put("v", 1);
        payloadMap.put("sessionId", sessionId);
        payloadMap.put("studentId", studentId);
        payloadMap.put("challengeId", challengeId);
        payloadMap.put("nonce", nonce);
        payloadMap.put("otp", otp);
        payloadMap.put("location", Map.of("samples", samples));
        payloadMap.put("wifi", Map.of("scans", List.of()));
        payloadMap.put("ble", Map.of("scanStatus", bleStatus, "hits", bleHits));
        payloadMap.put("device", Map.of(
                "appVersion", "0.1.0",
                "sdkInt", 35,
                "flags", Map.of(
                        "debuggable", false,
                        "emulator", false,
                        "rootSuspected", false,
                        "developerOptions", false,
                        "usbDebugging", false,
                        "mockProviderApps", false
                )
        ));

        byte[] payloadBytes = objectMapper.writeValueAsString(payloadMap).getBytes(StandardCharsets.UTF_8);
        Signature sig = Signature.getInstance("SHA256withECDSA");
        sig.initSign(signingKey.getPrivate());
        sig.update(payloadBytes);
        byte[] derSig = sig.sign();

        return Map.of(
                "payload", Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes),
                "signature", Base64.getEncoder().encodeToString(derSig)
        );
    }

    private static List<Map<String, Object>> classroomSamples(boolean mock) {
        return List.of(
                sample(24.92001, 86.22001, 8.0, 1500, mock, 1_000_000_000L),
                sample(24.92002, 86.22002, 8.5, 900, mock, 2_000_000_000L),
                sample(24.92000, 86.22000, 7.5, 200, mock, 3_000_000_000L)
        );
    }

    private static Map<String, Object> sample(double lat, double lng, double acc, long ageMs, boolean mock, long nanos) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lat", lat);
        m.put("lng", lng);
        m.put("accuracyM", acc);
        m.put("ageMs", ageMs);
        m.put("isMock", mock);
        m.put("provider", "fused");
        m.put("elapsedRealtimeNanos", nanos);
        return m;
    }

    private static KeyPair genP256() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        return kpg.generateKeyPair();
    }

    private record StudentHandle(String id, String rollNo, String password, String token) {
    }

    private record BoundDevice(String bindingId, String keyId, String status, String token) {
    }
}
