package com.xnacro.hazri.server;

import com.xnacro.hazri.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "hazri.security.rate-limit.login-per-minute-per-ip=3",
        "hazri.security.rate-limit.challenge-per-minute-per-user=2",
        "hazri.security.rate-limit.attendance-per-minute-per-user=2"
})
class Phase3RateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void rateLimiterReturns429WithRetryAfterOnChallengeAttendanceAndLogin() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-rl-" + suffix + "@hazri.test";
        String adminPass = "AdminSecret#1234";
        TestSupport.ensureAdmin(userRepository, passwordEncoder, adminEmail, adminPass);

        String adminToken = TestSupport.login(mockMvc, objectMapper, adminEmail, adminPass, null)
                .get("accessToken").asString();
        String teacherEmail = "teacher-rl-" + suffix + "@hazri.test";
        String teacherPass = "TeacherPass#1234";
        mockMvc.perform(post("/api/v1/admin/users/import")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "csv", "EMPRL-" + suffix + ",Prof. Rate," + teacherEmail + "," + teacherPass
                        ))))
                .andExpect(status().isOk());
        String teacherToken = TestSupport.login(mockMvc, objectMapper, teacherEmail, teacherPass, null)
                .get("accessToken").asString();

        String courseId = objectMapper.readTree(mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "RL101-" + suffix,
                                "name", "Rate Limiting",
                                "term", "Sem-1",
                                "batchLabel", "CSE"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asString();

        String roll = "26RL" + suffix;
        String stuRes = mockMvc.perform(post("/api/v1/courses/" + courseId + "/students")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", roll,
                                "fullName", "Student RL",
                                "email", "rl-" + suffix + "@hazri.test"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String actCode = objectMapper.readTree(stuRes).get("activationCode").asString();
        String stuToken = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", roll,
                                "activationCode", actCode,
                                "newPassword", "StudentPass#1234"
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asString();

        String sessionId = objectMapper.readTree(mockMvc.perform(post("/api/v1/sessions")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "courseId", courseId,
                                "bleAdvertiseSupported", false,
                                "anchorFixes", List.of(
                                        Map.of("lat", 24.92, "lng", 86.22, "accuracyM", 10.0),
                                        Map.of("lat", 24.92, "lng", 86.22, "accuracyM", 10.0),
                                        Map.of("lat", 24.92, "lng", 86.22, "accuracyM", 10.0),
                                        Map.of("lat", 24.92, "lng", 86.22, "accuracyM", 10.0),
                                        Map.of("lat", 24.92, "lng", 86.22, "accuracyM", 10.0)
                                )
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asString();

        // Challenge limit = 2/min -> 3rd returns 429
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance/challenge")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance/challenge")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/attendance/challenge")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        // Login limit = 3/min -> 2 logins already happened (admin + teacher), 3rd succeeds, 4th returns 429
        TestSupport.login(mockMvc, objectMapper, adminEmail, adminPass, null);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", adminEmail,
                                "password", adminPass
                        ))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}
