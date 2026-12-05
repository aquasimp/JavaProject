package com.xnacro.hazri.server;

import com.xnacro.hazri.server.audit.AuditLog;
import com.xnacro.hazri.server.audit.AuditLogRepository;
import com.xnacro.hazri.server.room.Room;
import com.xnacro.hazri.server.room.RoomRepository;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2CourseRoomSessionLifecycleTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void roomsSessionStateTransitionsAdminSettingsAndAuditTamperDetectionWork() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-lc-" + suffix + "@hazri.test";
        String adminPass = "AdminSecret#1234";
        TestSupport.ensureAdmin(userRepository, passwordEncoder, adminEmail, adminPass);
        String adminToken = TestSupport.login(mockMvc, objectMapper, adminEmail, adminPass, null)
                .get("accessToken").asString();

        String teacherEmail = "teacher-lc-" + suffix + "@hazri.test";
        String teacherPass = "TeacherPass#1234";
        mockMvc.perform(post("/api/v1/admin/users/import")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "csv", "EMP-" + suffix + ",Prof. Lifecycle," + teacherEmail + "," + teacherPass
                        ))))
                .andExpect(status().isOk());
        String teacherToken = TestSupport.login(mockMvc, objectMapper, teacherEmail, teacherPass, null)
                .get("accessToken").asString();

        // Create and calibrate a room; raw BSSIDs must never be stored in DB
        MvcResult roomRes = mockMvc.perform(post("/api/v1/rooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "LH-101-" + suffix,
                                "building", "Academic Block",
                                "centerLat", 24.9200,
                                "centerLng", 86.2200,
                                "radiusM", 50.0
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        UUID roomId = UUID.fromString(objectMapper.readTree(roomRes.getResponse().getContentAsString()).get("id").asString());

        String rawBssid = "AA:BB:CC:DD:EE:FF";
        mockMvc.perform(post("/api/v1/rooms/" + roomId + "/calibrate")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "locationSamples", List.of(
                                        Map.of("lat", 24.92001, "lng", 86.22001, "accuracyM", 10.0),
                                        Map.of("lat", 24.92002, "lng", 86.22002, "accuracyM", 12.0)
                                ),
                                "wifiScans", List.of(
                                        Map.of("bssid", rawBssid, "rssiDbm", -55),
                                        Map.of("bssid", "11:22:33:44:55:66", "rssiDbm", -62),
                                        Map.of("bssid", "22:33:44:55:66:77", "rssiDbm", -70)
                                ),
                                "radiusM", 45.0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.wifiBaselineApCount").value(3));

        Room storedRoom = roomRepository.findById(roomId).orElseThrow();
        assertThat(storedRoom.getWifiBaselineJson()).doesNotContain(rawBssid);

        // Create course and enroll student
        MvcResult courseRes = mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CS201-" + suffix,
                                "name", "OOP Lab",
                                "term", "Sem-2",
                                "batchLabel", "CSE"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        UUID courseId = UUID.fromString(objectMapper.readTree(courseRes.getResponse().getContentAsString()).get("id").asString());

        String stuRoll = "26LC" + suffix;
        MvcResult stuRes = mockMvc.perform(post("/api/v1/courses/" + courseId + "/students")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", stuRoll,
                                "fullName", "Anurag Singh",
                                "email", "lc-stu-" + suffix + "@hazri.test"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String code = objectMapper.readTree(stuRes.getResponse().getContentAsString()).get("activationCode").asString();
        String stuToken = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", stuRoll,
                                "activationCode", code,
                                "newPassword", "StudentPass#1234"
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("accessToken").asString();

        // Teacher outside room geofence is refused with TEACHER_NOT_AT_ROOM
        mockMvc.perform(post("/api/v1/sessions")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "courseId", courseId,
                                "roomId", roomId,
                                "bleAdvertiseSupported", true,
                                "anchorFixes", List.of(Map.of("lat", 24.9500, "lng", 86.2500, "accuracyM", 10.0))
                        ))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TEACHER_NOT_AT_ROOM"));

        // Teacher inside room opens HIGH security session
        MvcResult sessRes = mockMvc.perform(post("/api/v1/sessions")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "courseId", courseId,
                                "roomId", roomId,
                                "otpMode", "ROTATING",
                                "otpStepSeconds", 30,
                                "markingWindowMinutes", 10,
                                "lateAfterMinutes", 5,
                                "bleAdvertiseSupported", true,
                                "anchorFixes", List.of(Map.of("lat", 24.92001, "lng", 86.22001, "accuracyM", 10.0))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.securityLevel").value("HIGH"))
                .andReturn();
        String sessionId = objectMapper.readTree(sessRes.getResponse().getContentAsString()).get("id").asString();

        // Student sees active session without coordinates or secrets
        MvcResult activeRes = mockMvc.perform(get("/api/v1/sessions/active")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andReturn();
        String activeBody = activeRes.getResponse().getContentAsString();
        assertThat(activeBody).contains(sessionId);
        assertThat(activeBody).doesNotContain("24.92");
        assertThat(activeBody).doesNotContain("secret");

        // Teacher extends and closes session; post-close transitions return 409 CONFLICT
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/extend")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"extraMinutes\":5}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/close")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/close")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/courses/" + courseId + "/sessions")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(sessionId));

        // Admin settings validation & update
        mockMvc.perform(put("/api/v1/admin/settings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"securityMode\":\"DEMO\",\"flagThreshold\":80,\"rejectThreshold\":40,\"defaulterThresholdPercent\":75,\"allowCredentialFallback\":false}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/admin/settings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"securityMode\":\"DEMO\",\"flagThreshold\":45,\"rejectThreshold\":105,\"defaulterThresholdPercent\":75,\"allowCredentialFallback\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flagThreshold").value(45));

        // Audit chain verifies intact, and detects tampering directly in DB
        mockMvc.perform(get("/api/v1/admin/audit/verify")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        AuditLog latest = auditLogRepository.findTopByOrderByIdDesc().orElseThrow();
        String originalAction = latest.getAction();
        try {
            jdbcTemplate.update("UPDATE audit_log SET action = ? WHERE id = ?", "TAMPERED_ACTION", latest.getId());
            JsonNode verifyTampered = objectMapper.readTree(mockMvc.perform(get("/api/v1/admin/audit/verify")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString());
            assertThat(verifyTampered.get("valid").asBoolean()).isFalse();
            assertThat(verifyTampered.get("brokenAtId").asLong()).isEqualTo(latest.getId());
        } finally {
            jdbcTemplate.update("UPDATE audit_log SET action = ? WHERE id = ?", originalAction, latest.getId());
        }
    }
}
