package com.xnacro.hazri.server;

import com.xnacro.hazri.server.config.DemoDataSeeder;
import com.xnacro.hazri.server.config.HazriProperties;
import com.xnacro.hazri.server.course.CourseRepository;
import com.xnacro.hazri.server.notification.NoOpNotificationGateway;
import com.xnacro.hazri.server.notification.NotificationGateway;
import com.xnacro.hazri.server.room.Room;
import com.xnacro.hazri.server.room.RoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:hazri-phase9-off;DB_CLOSE_DELAY=-1",
        "hazri.security.rate-limit.login-per-minute-per-ip=100"
})
class Phase9FeatureFlagsDefaultOffTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private HazriProperties properties;

    @Autowired
    private NotificationGateway notificationGateway;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Test
    void optionalFeaturesAreDisabledByDefault() throws Exception {
        assertThat(notificationGateway).isInstanceOf(NoOpNotificationGateway.class);
        assertThat(properties.features().qrOtpEnabled()).isFalse();
        assertThat(properties.features().projectorModeEnabled()).isFalse();
        assertThat(properties.features().teacherTotpEnabled()).isFalse();
        assertThat(properties.features().notificationsEnabled()).isFalse();
        assertThat(properties.features().coTeacherManagementEnabled()).isFalse();

        JsonNode teacherAuth = TestSupport.login(
                mockMvc, objectMapper, DemoDataSeeder.DEMO_TEACHER1_EMAIL, "Teacher@Hazri2026!", null);
        String token = teacherAuth.get("accessToken").asString();
        UUID courseId = courseRepository.findAll().get(0).getId();
        Room room = roomRepository.findAll().get(0);

        JsonNode openSess = objectMapper.readTree(mockMvc.perform(post("/api/v1/sessions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "courseId", courseId,
                                "roomId", room.getId(),
                                "otpMode", "ROTATING",
                                "otpStepSeconds", 30,
                                "bleAdvertiseSupported", false,
                                "anchorFixes", List.of(Map.of("lat", 24.9200, "lng", 86.2200, "accuracyM", 12.0))
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String sessionId = openSess.get("id").asString();

        mockMvc.perform(get("/api/v1/courses/" + courseId + "/co-teachers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/auth/totp/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/qr-payload")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/projector-token")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/present/" + sessionId).param("token", "1234.fake"))
                .andExpect(status().isUnauthorized());
    }
}
