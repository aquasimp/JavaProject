package com.xnacro.hazri.server;

import com.xnacro.hazri.server.auth.TotpHelper;
import com.xnacro.hazri.server.config.DemoDataSeeder;
import com.xnacro.hazri.server.course.CourseRepository;
import com.xnacro.hazri.server.notification.LoggingNotificationGateway;
import com.xnacro.hazri.server.notification.NotificationGateway;
import com.xnacro.hazri.server.room.Room;
import com.xnacro.hazri.server.room.RoomRepository;
import com.xnacro.hazri.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:hazri-phase9-on;DB_CLOSE_DELAY=-1",
        "hazri.security.rate-limit.login-per-minute-per-ip=100",
        "hazri.features.qr-otp-enabled=true",
        "hazri.features.projector-mode-enabled=true",
        "hazri.features.teacher-totp-enabled=true",
        "hazri.features.notifications-enabled=true",
        "hazri.features.co-teacher-management-enabled=true"
})
class Phase9FeatureFlagsEnabledTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationGateway notificationGateway;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void allFeatureFlaggedCapabilitiesWorkWhenExplicitlyEnabled() throws Exception {
        assertThat(notificationGateway).isInstanceOf(LoggingNotificationGateway.class);

        JsonNode teacherAuth = TestSupport.login(
                mockMvc, objectMapper, DemoDataSeeder.DEMO_TEACHER1_EMAIL, "Teacher@Hazri2026!", null);
        String token = teacherAuth.get("accessToken").asString();
        UUID courseId = courseRepository.findAll().get(0).getId();
        UUID teacher2Id = userRepository.findByEmailIgnoreCase(DemoDataSeeder.DEMO_TEACHER2_EMAIL)
                .orElseThrow().getId();
        Room room = roomRepository.findAll().get(0);

        // 1. Co-teacher list, remove, re-add
        mockMvc.perform(get("/api/v1/courses/" + courseId + "/co-teachers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(delete("/api/v1/courses/" + courseId + "/co-teachers/" + teacher2Id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/courses/" + courseId + "/co-teachers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", DemoDataSeeder.DEMO_TEACHER2_EMAIL))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner").value(false));

        // 2. Open session, QR OTP payload & Projector display page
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

        mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/qr-payload")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.qrContent", startsWith("hazri://attend?s=" + sessionId + "&c=")));

        JsonNode projTokenResp = objectMapper.readTree(mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/projector-token")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String projToken = projTokenResp.get("token").asString();

        mockMvc.perform(get("/present/" + sessionId).param("token", projToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));

        mockMvc.perform(get("/present/" + sessionId + "/otp").param("token", projToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseCode").value("CS102"))
                .andExpect(jsonPath("$.currentOtp").isNotEmpty());

        mockMvc.perform(get("/present/" + sessionId + "/otp").param("token", "9999999999.tampered"))
                .andExpect(status().isForbidden());

        // 3. Teacher TOTP 2FA setup, enable, verify login requirement, then disable
        JsonNode setupResp = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/totp/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpauthUri", startsWith("otpauth://totp/Hazri:")))
                .andReturn().getResponse().getContentAsString());
        String base32 = setupResp.get("base32Secret").asString();
        byte[] secretBytes = TotpHelper.decodeBase32(base32);
        String liveCode = TotpHelper.codeAtStep(secretBytes, Math.floorDiv(Instant.now().getEpochSecond(), 30));

        mockMvc.perform(post("/api/v1/auth/totp/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", liveCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        // Login without code must fail once TOTP is enabled
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", DemoDataSeeder.DEMO_TEACHER1_EMAIL,
                                "password", "Teacher@Hazri2026!"
                        ))))
                .andExpect(status().isForbidden());

        // Login with valid TOTP code succeeds
        String freshCode = TotpHelper.codeAtStep(secretBytes, Math.floorDiv(Instant.now().getEpochSecond(), 30));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", DemoDataSeeder.DEMO_TEACHER1_EMAIL,
                                "password", "Teacher@Hazri2026!",
                                "totpCode", freshCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mockMvc.perform(post("/api/v1/auth/totp/disable")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
    }
}
