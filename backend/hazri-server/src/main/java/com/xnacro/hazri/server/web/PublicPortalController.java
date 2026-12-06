package com.xnacro.hazri.server.web;

import com.xnacro.hazri.server.config.DemoDataSeeder;
import com.xnacro.hazri.server.config.HazriProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Unauthenticated deployment metadata endpoint used by the web landing portal ({@code /})
 * to expose health links, Swagger availability (only outside prod), and Android APK download metadata.
 */
@RestController
public class PublicPortalController {

    public record DemoAccountSummary(String role, String email, String credentialHint) {
    }

    public record PublicPortalMetadata(
            String service,
            String mode,
            boolean demoMode,
            boolean swaggerEnabled,
            String swaggerUrl,
            String healthUrl,
            String apiBasePath,
            String apkDownloadUrl,
            String apkVersion,
            String apkSha256,
            long apkSizeBytes,
            List<DemoAccountSummary> demoAccounts
    ) {
    }

    private final HazriProperties properties;
    private final Environment environment;
    private final boolean swaggerEnabled;
    private final String apkDownloadUrl;
    private final String apkVersion;
    private final String apkSha256;
    private final long apkSizeBytes;

    public PublicPortalController(
            HazriProperties properties,
            Environment environment,
            @Value("${springdoc.swagger-ui.enabled:false}") boolean swaggerEnabled,
            @Value("${hazri.public.apk-download-url:}") String apkDownloadUrl,
            @Value("${hazri.public.apk-version:0.1.0-demo}") String apkVersion,
            @Value("${hazri.public.apk-sha256:}") String apkSha256,
            @Value("${hazri.public.apk-size-bytes:0}") long apkSizeBytes
    ) {
        this.properties = properties;
        this.environment = environment;
        this.swaggerEnabled = swaggerEnabled;
        this.apkDownloadUrl = apkDownloadUrl == null ? "" : apkDownloadUrl.trim();
        this.apkVersion = apkVersion == null ? "0.1.0-demo" : apkVersion.trim();
        this.apkSha256 = apkSha256 == null ? "" : apkSha256.trim();
        this.apkSizeBytes = Math.max(0L, apkSizeBytes);
    }

    @GetMapping("/api/v1/public/meta")
    public PublicPortalMetadata metadata() {
        boolean nonProdTools = environment.acceptsProfiles(Profiles.of("dev", "demo", "test"));
        boolean exposeSwagger = nonProdTools && swaggerEnabled;
        boolean demoActive = environment.acceptsProfiles(Profiles.of("demo"));

        List<DemoAccountSummary> demoAccounts = demoActive
                ? List.of(
                new DemoAccountSummary("ADMIN", DemoDataSeeder.DEMO_ADMIN_EMAIL, "Admin@Hazri2026!"),
                new DemoAccountSummary("TEACHER", DemoDataSeeder.DEMO_TEACHER1_EMAIL, "Teacher@Hazri2026!"),
                new DemoAccountSummary("TEACHER", DemoDataSeeder.DEMO_TEACHER2_EMAIL, "Teacher@Hazri2026!"),
                new DemoAccountSummary("STUDENT_ACTIVATION", "Roll 26CSE001 .. 26CSE029", "Code HAZR0001 .. HAZR0029")
        )
                : List.of();

        return new PublicPortalMetadata(
                "hazri-server",
                properties.security().mode().name(),
                demoActive,
                exposeSwagger,
                exposeSwagger ? "/swagger-ui/index.html" : null,
                "/actuator/health",
                "/api/v1",
                apkDownloadUrl.isEmpty() ? null : apkDownloadUrl,
                apkVersion,
                apkSha256.isEmpty() ? null : apkSha256,
                apkSizeBytes,
                demoAccounts
        );
    }

    @GetMapping("/favicon.ico")
    public ResponseEntity<Void> favicon() {
        return ResponseEntity.noContent().build();
    }
}
