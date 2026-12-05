package com.xnacro.hazri.server;

import com.xnacro.hazri.server.config.DemoDataSeeder;
import com.xnacro.hazri.server.course.CourseRepository;
import com.xnacro.hazri.server.course.EnrollmentRepository;
import com.xnacro.hazri.server.room.RoomRepository;
import com.xnacro.hazri.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:hazri-demo-test;DB_CLOSE_DELAY=-1",
        "hazri.security.rate-limit.login-per-minute-per-ip=100"
})
class Phase4DemoSeedAndOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Test
    void demoSeedOpenApiAndTimetableWork() throws Exception {
        assertThat(userRepository.findByEmailIgnoreCase(DemoDataSeeder.DEMO_ADMIN_EMAIL)).isPresent();
        assertThat(userRepository.findByEmailIgnoreCase(DemoDataSeeder.DEMO_TEACHER1_EMAIL)).isPresent();
        assertThat(userRepository.findByEmailIgnoreCase(DemoDataSeeder.DEMO_TEACHER2_EMAIL)).isPresent();
        assertThat(courseRepository.findAll()).hasSize(1);
        assertThat(courseRepository.findAll().get(0).getName()).isEqualTo("OOPS with Java");
        assertThat(enrollmentRepository.count()).isEqualTo(29);
        assertThat(roomRepository.findAll()).hasSize(1);
        assertThat(roomRepository.findAll().get(0).getCalibratedAt()).isNull();

        // Student 26CSE001 activates with seeded demo activation code HAZR0001
        JsonNode stuAuth = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/activate")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rollNo", "26CSE001",
                                "activationCode", "HAZR0001",
                                "newPassword", "PrinceDemo#2026"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.rollNo").value("26CSE001"))
                .andReturn().getResponse().getContentAsString());
        String stuToken = stuAuth.get("accessToken").asString();

        mockMvc.perform(get("/api/v1/timetable/me")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseCode").value("CS102"));

        mockMvc.perform(get("/api/v1/reports/students/me")
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courses[0].heldSessions").value(3))
                .andExpect(jsonPath("$.courses[0].attendedSessions").value(2))
                .andExpect(jsonPath("$.courses[0].belowThreshold").value(true));

        // OpenAPI spec is exposed in demo profile
        MvcResult apiDocs = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode spec = objectMapper.readTree(apiDocs.getResponse().getContentAsString());
        assertThat(spec.get("paths").has("/api/v1/sessions/{id}/attendance")).isTrue();
        assertThat(spec.get("paths").has("/api/v1/reports/courses/{id}/export")).isTrue();
    }
}
