package com.xnacro.hazri.server;

import com.xnacro.hazri.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2AuthAndRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void activationLoginRefreshRotationLockoutAndRbacMatrixWork() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-" + suffix + "@hazri.test";
        String adminPass = "AdminSecret#1234";
        TestSupport.ensureAdmin(userRepository, passwordEncoder, adminEmail, adminPass);

        // Unauthenticated requests fail cleanly with RFC 7807 ProblemDetail
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        JsonNode adminAuth = TestSupport.login(mockMvc, objectMapper, adminEmail, adminPass, null);
        String adminToken = adminAuth.get("accessToken").asString();

        // Admin imports two teachers via CSV
        String t1Email = "t1-" + suffix + "@hazri.test";
        String t2Email = "t2-" + suffix + "@hazri.test";
        String teacherPass = "TeacherPass#1234";
        String teacherCsv = "employeeId,fullName,email,password\n"
                + "EMP1-" + suffix + ",Prof. Alpha," + t1Email + "," + teacherPass + "\n"
                + "EMP2-" + suffix + ",Prof. Beta," + t2Email + "," + teacherPass + "\n";

        mockMvc.perform(post("/api/v1/admin/users/import")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("csv", teacherCsv))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(2));

        String t1Token = TestSupport.login(mockMvc, objectMapper, t1Email, teacherPass, null)
                .get("accessToken").asString();
        String t2Token = TestSupport.login(mockMvc, objectMapper, t2Email, teacherPass, null)
                .get("accessToken").asString();

        // Teacher cannot hit admin endpoints
        mockMvc.perform(get("/api/v1/admin/settings")
                        .header("Authorization", "Bearer " + t1Token))
                .andExpect(status().isForbidden());

        // Unknown JSON fields and oversized bodies (>256 KB) are rejected
        mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + t1Token)
                        .contentType(APPLICATION_JSON)
                        .content("{\"code\":\"CS101\",\"name\":\"Java\",\"term\":\"2026\",\"batchLabel\":\"CSE\",\"unexpected\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        byte[] bigPayload = new byte[260 * 1024];
        java.util.Arrays.fill(bigPayload, (byte) 'a');
        mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + t1Token)
                        .contentType(APPLICATION_JSON)
                        .content(bigPayload))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));

        // Teacher T1 creates a course and imports a student roster
        MvcResult courseRes = mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + t1Token)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CS101-" + suffix,
                                "name", "OOPS with Java",
                                "term", "Sem-2",
                                "batchLabel", "2026-CSE"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String courseId = objectMapper.readTree(courseRes.getResponse().getContentAsString()).get("id").asString();

        String roll = "26CSE" + suffix;
        String studentEmail = "stu-" + suffix + "@hazri.test";
        String rosterCsv = "rollNo,fullName,email\n" + roll + ",Prince Kumar," + studentEmail + "\n";

        MvcResult importRes = mockMvc.perform(post("/api/v1/courses/" + courseId + "/roster/import")
                        .header("Authorization", "Bearer " + t1Token)
                        .contentType("text/csv")
                        .content(rosterCsv))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedCount").value(1))
                .andReturn();
        String activationCode = objectMapper.readTree(importRes.getResponse().getContentAsString())
                .get("students").get(0).get("activationCode").asString();
        assertThat(activationCode).isNotBlank();

        // Non-owner teacher T2 cannot read or mutate T1's course (IDOR protection)
        mockMvc.perform(get("/api/v1/courses/" + courseId)
                        .header("Authorization", "Bearer " + t2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/courses/" + courseId + "/roster")
                        .header("Authorization", "Bearer " + t2Token))
                .andExpect(status().isForbidden());

        // Student activates account
        String studentPass = "StudentPass#1234";
        MvcResult activateRes = mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", roll,
                                "activationCode", activationCode,
                                "newPassword", studentPass
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andReturn();
        JsonNode studentAuth = objectMapper.readTree(activateRes.getResponse().getContentAsString());
        String studentToken = studentAuth.get("accessToken").asString();
        String refresh1 = studentAuth.get("refreshToken").asString();

        // Reusing activation code fails
        mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", roll,
                                "activationCode", activationCode,
                                "newPassword", studentPass
                        ))))
                .andExpect(status().isBadRequest());

        // Student profile & RBAC restriction
        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rollNo").value(roll));
        mockMvc.perform(post("/api/v1/courses")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"code\":\"X\",\"name\":\"Y\",\"term\":\"T\",\"batchLabel\":\"B\"}"))
                .andExpect(status().isForbidden());

        // Refresh rotation & reuse detection revokes entire token family
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh1))))
                .andExpect(status().isOk())
                .andReturn();
        String refresh2 = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("refreshToken").asString();
        assertThat(refresh2).isNotEqualTo(refresh1);

        // Replay old refresh1 -> rejected and revokes family
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh1))))
                .andExpect(status().isForbidden());
        // Even refresh2 from the same family is now revoked!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh2))))
                .andExpect(status().isForbidden());

        // Account lockout after 5 wrong login attempts
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "identifier", roll,
                                    "password", "WrongPassword#1234"
                            ))))
                    .andExpect(status().isForbidden());
        }
        // Even correct password is locked out immediately after 5 failures
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", roll,
                                "password", studentPass
                        ))))
                .andExpect(status().isForbidden());
    }
}
