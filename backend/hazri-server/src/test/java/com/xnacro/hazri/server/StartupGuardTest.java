package com.xnacro.hazri.server;

import com.xnacro.hazri.server.device.DevAttestationVerifier;
import com.xnacro.hazri.server.device.DeviceAttestationVerifier;
import com.xnacro.hazri.server.device.AndroidKeyAttestationVerifier;
import com.xnacro.hazri.server.device.AttestationVerifierConfig.TrustAnchorStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartupGuardTest {

    @Configuration
    static class DevVerifierOverrideConfig {
        @Bean
        DeviceAttestationVerifier deviceAttestationVerifier(ObjectMapper objectMapper) {
            return new DevAttestationVerifier(objectMapper, false);
        }
    }

    @Test
    void prodProfileRefusesToStartWithDevAttestationVerifier() {
        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(
                    HazriApplication.class, DevVerifierOverrideConfig.class)
                    .web(WebApplicationType.SERVLET)
                    .profiles("prod")
                    .run(
                            "--server.port=0",
                            "--spring.main.allow-bean-definition-overriding=true",
                            "--spring.datasource.url=jdbc:h2:mem:prodguard1;DB_CLOSE_DELAY=-1",
                            "--spring.datasource.driver-class-name=org.h2.Driver",
                            "--spring.datasource.username=sa",
                            "--spring.datasource.password=",
                            "--hazri.security.mode=STRICT",
                            "--hazri.security.secrets.jwt-secret=prod-test-jwt-secret-with-more-than-32-chars!!",
                            "--hazri.security.secrets.crypto-master-key=cHJvZC10ZXN0LWNyeXB0by1tYXN0ZXIta2V5LTAx",
                            "--hazri.security.secrets.hash-pepper=prod-test-pepper-at-least-16-chars",
                            "--hazri.security.attestation.allowed-signing-cert-sha256=AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899"
                    )) {
                assertThat(ctx.isActive()).isFalse();
            }
        }).hasRootCauseInstanceOf(IllegalStateException.class)
                .hasStackTraceContaining("DevAttestationVerifier");
    }

    @Test
    void prodProfileRefusesToStartWithDefaultSecrets() {
        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(HazriApplication.class)
                    .web(WebApplicationType.SERVLET)
                    .profiles("prod")
                    .run(
                            "--server.port=0",
                            "--spring.datasource.url=jdbc:h2:mem:prodguard2;DB_CLOSE_DELAY=-1",
                            "--spring.datasource.driver-class-name=org.h2.Driver",
                            "--spring.datasource.username=sa",
                            "--spring.datasource.password=",
                            "--hazri.security.mode=STRICT",
                            "--hazri.security.attestation.allowed-signing-cert-sha256=AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899"
                    )) {
                assertThat(ctx.isActive()).isFalse();
            }
        }).hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void prodRejectsEmptyTrustDirectory(@TempDir Path roots) {
        assertThatThrownBy(() -> {
            try (var context = startStrict(roots)) {
                throw new AssertionError("Production started with no trust anchors");
            }
        }).hasRootCauseInstanceOf(IllegalStateException.class)
                .hasStackTraceContaining("No attestation root certificates loaded in prod");
    }

    @Test
    void prodLoadsConfiguredRootAndStrictVerifier(@TempDir Path roots) throws Exception {
        var certificate = AndroidKeyAttestationVerifierTest.temporaryTestRoot();
        var body = Base64.getMimeEncoder().encodeToString(certificate.getEncoded());
        Files.writeString(roots.resolve("test-ca.pem"),
                "-----BEGIN CERTIFICATE-----\n" + body + "\n-----END CERTIFICATE-----\n");
        try (var ctx = startStrict(roots)) {
            assertThat(ctx.isActive()).isTrue();
            assertThat(ctx.getBean(DeviceAttestationVerifier.class))
                    .isInstanceOf(AndroidKeyAttestationVerifier.class);
            assertThat(ctx.getBean(TrustAnchorStore.class).anchors())
                    .extracting(anchor -> anchor.getTrustedCert()).containsExactly(certificate);
        }
    }

    private ConfigurableApplicationContext startStrict(Path roots) {
        return new SpringApplicationBuilder(HazriApplication.class)
                .web(WebApplicationType.SERVLET)
                .profiles("prod")
                .run(
                        "--server.port=0",
                        "--spring.datasource.url=jdbc:h2:mem:prodguard3",
                        "--hazri.security.attestation.trust-anchors-path=" + roots.toUri(),
                        "--spring.datasource.driver-class-name=org.h2.Driver",
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--hazri.security.mode=STRICT",
                        "--hazri.security.secrets.jwt-secret=prod-test-jwt-secret-with-more-than-32-chars!!",
                        "--hazri.security.secrets.crypto-master-key=cHJvZC10ZXN0LWNyeXB0by1tYXN0ZXIta2V5LTAx",
                        "--hazri.security.secrets.hash-pepper=prod-test-pepper-at-least-16-chars",
                        "--hazri.security.attestation.allowed-signing-cert-sha256=AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899"
                );
    }
}
