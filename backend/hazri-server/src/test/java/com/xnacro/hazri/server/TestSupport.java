package com.xnacro.hazri.server;

import com.xnacro.hazri.server.user.Admin;
import com.xnacro.hazri.server.user.UserRepository;
import com.xnacro.hazri.server.user.UserStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared integration-test helpers for seeding test principals and parsing JSON responses.
 */
public final class TestSupport {

    private TestSupport() {
    }

    public static Admin ensureAdmin(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            String email,
            String rawPassword
    ) {
        return userRepository.findByEmailIgnoreCase(email)
                .map(Admin.class::cast)
                .orElseGet(() -> userRepository.save(new Admin(
                        UUID.randomUUID(),
                        "Test Admin",
                        email,
                        passwordEncoder.encode(rawPassword),
                        UserStatus.ACTIVE,
                        Instant.now()
                )));
    }

    public static JsonNode login(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            String identifier,
            String password,
            String deviceKeyId
    ) throws Exception {
        Map<String, Object> body = deviceKeyId == null
                ? Map.of("identifier", identifier, "password", password)
                : Map.of("identifier", identifier, "password", password, "deviceKeyId", deviceKeyId);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
