package com.xnacro.hazri.server;

import com.xnacro.hazri.server.config.DatabaseUrlEnvironmentPostProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"demo", "vercel"})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:hazri-vercel-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "hazri.public.apk-download-url=https://example.public.blob.vercel-storage.com/hazri-demo.apk",
        "hazri.public.apk-sha256=deadbeef1234",
        "hazri.public.apk-size-bytes=9538229"
})
class VercelSupportAndPortalTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void landingPagePublicMetaAndFaviconAreAccessible() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("HAZRI Attendance System")));

        mockMvc.perform(get("/favicon.ico"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/public/meta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("hazri-server"))
                .andExpect(jsonPath("$.demoMode").value(true))
                .andExpect(jsonPath("$.swaggerEnabled").value(true))
                .andExpect(jsonPath("$.apkDownloadUrl").value("https://example.public.blob.vercel-storage.com/hazri-demo.apk"))
                .andExpect(jsonPath("$.apkSha256").value("deadbeef1234"))
                .andExpect(jsonPath("$.apkSizeBytes").value(9538229))
                .andExpect(jsonPath("$.demoAccounts").isArray())
                .andExpect(jsonPath("$.demoAccounts.length()").value(4));
    }

    @Test
    void databaseUrlPostProcessorParsesNeonAndPgEnvVars() {
        DatabaseUrlEnvironmentPostProcessor processor = new DatabaseUrlEnvironmentPostProcessor();

        MockEnvironment env = new MockEnvironment()
                .withProperty("DATABASE_URL", "postgres://neon_user:p%40ss%2B1@ep-pooler.us-east-1.aws.neon.tech:5432/neondb?sslmode=require&channel_binding=require")
                .withProperty("DATABASE_URL_UNPOOLED", "postgresql://neon_user:p%40ss%2B1@ep-direct.us-east-1.aws.neon.tech/neondb?sslmode=require");

        processor.postProcessEnvironment(env, new SpringApplication(HazriApplication.class));

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://ep-pooler.us-east-1.aws.neon.tech:5432/neondb?sslmode=require&channelBinding=require");
        assertThat(env.getProperty("spring.datasource.driver-class-name")).isEqualTo("org.postgresql.Driver");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("neon_user");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("p@ss+1");
        assertThat(env.getProperty("spring.flyway.url"))
                .isEqualTo("jdbc:postgresql://ep-direct.us-east-1.aws.neon.tech/neondb?sslmode=require");
    }

    @Test
    void databaseUrlPostProcessorRespectsExplicitSystemJdbcUrlAndSupportsPgVars() {
        DatabaseUrlEnvironmentPostProcessor processor = new DatabaseUrlEnvironmentPostProcessor();

        MockEnvironment explicitEnv = new MockEnvironment();
        explicitEnv.getPropertySources().addFirst(new MapPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                Map.of("SPRING_DATASOURCE_URL", "jdbc:h2:mem:explicit")
        ));
        explicitEnv.setProperty("DATABASE_URL", "postgres://user:pass@host/db");
        processor.postProcessEnvironment(explicitEnv, new SpringApplication(HazriApplication.class));
        assertThat(explicitEnv.getPropertySources().get("hazriDatabaseUrl")).isNull();

        MockEnvironment pgEnv = new MockEnvironment()
                .withProperty("PGHOST", "ep-host.neon.tech")
                .withProperty("PGDATABASE", "hazri")
                .withProperty("PGUSER", "pguser")
                .withProperty("PGPASSWORD", "secret")
                .withProperty("PGPORT", "5432");
        processor.postProcessEnvironment(pgEnv, new SpringApplication(HazriApplication.class));
        assertThat(pgEnv.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://ep-host.neon.tech:5432/hazri?sslmode=require");
        assertThat(pgEnv.getProperty("spring.datasource.username")).isEqualTo("pguser");
        assertThat(pgEnv.getProperty("spring.datasource.password")).isEqualTo("secret");
    }
}
