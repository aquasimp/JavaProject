package com.xnacro.hazri.server.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Translates Vercel / Neon PostgreSQL connection URLs ({@code DATABASE_URL}, {@code POSTGRES_URL},
 * {@code DATABASE_URL_UNPOOLED}, or standard {@code PG*} env vars) into Spring Boot JDBC properties.
 *
 * <p>Runs after config data loading so that a provisioned cloud Postgres URL overrides profile YAML
 * H2 defaults (such as {@code application-demo.yml}) while yielding to an explicit {@code SPRING_DATASOURCE_URL}.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "hazriDatabaseUrl";

    public record JdbcDataSourceConfig(
            String jdbcUrl,
            String username,
            String password,
            String driverClassName
    ) {
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 10;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (hasExplicitSystemJdbcUrl(environment)) {
            return;
        }

        JdbcDataSourceConfig primary = resolvePrimaryDataSource(environment);
        if (primary == null) {
            return;
        }

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("spring.datasource.url", primary.jdbcUrl());
        if (primary.driverClassName() != null) {
            props.put("spring.datasource.driver-class-name", primary.driverClassName());
        }
        if (primary.username() != null) {
            props.put("spring.datasource.username", primary.username());
        }
        if (primary.password() != null) {
            props.put("spring.datasource.password", primary.password());
        }

        // Flyway uses advisory locks & DDL transactions that run most reliably over Neon's direct endpoint.
        String unpooledRaw = firstNonBlank(
                getRawEnv(environment, "DATABASE_URL_UNPOOLED"),
                getRawEnv(environment, "POSTGRES_URL_NON_POOLING")
        );
        if (unpooledRaw != null) {
            JdbcDataSourceConfig flywayConfig = parseDatabaseUrl(unpooledRaw);
            if (flywayConfig != null) {
                props.put("spring.flyway.url", flywayConfig.jdbcUrl());
                if (flywayConfig.username() != null) {
                    props.put("spring.flyway.user", flywayConfig.username());
                }
                if (flywayConfig.password() != null) {
                    props.put("spring.flyway.password", flywayConfig.password());
                }
            }
        }

        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, props));
    }

    private static boolean hasExplicitSystemJdbcUrl(ConfigurableEnvironment environment) {
        PropertySource<?> sysEnv = environment.getPropertySources()
                .get(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        if (sysEnv == null) {
            return false;
        }
        Object springUrl = firstNonNull(sysEnv.getProperty("SPRING_DATASOURCE_URL"), sysEnv.getProperty("spring.datasource.url"));
        return springUrl instanceof String s && s.trim().toLowerCase(Locale.ROOT).startsWith("jdbc:");
    }

    private static JdbcDataSourceConfig resolvePrimaryDataSource(ConfigurableEnvironment environment) {
        String rawUrl = firstNonBlank(
                getRawEnv(environment, "DATABASE_URL"),
                getRawEnv(environment, "POSTGRES_URL"),
                getRawEnv(environment, "POSTGRESQL_URL")
        );
        if (rawUrl != null) {
            return parseDatabaseUrl(rawUrl);
        }

        String host = getRawEnv(environment, "PGHOST");
        String database = getRawEnv(environment, "PGDATABASE");
        if (host == null || database == null) {
            return null;
        }
        String port = getRawEnv(environment, "PGPORT");
        String user = getRawEnv(environment, "PGUSER");
        String password = getRawEnv(environment, "PGPASSWORD");
        String sslMode = firstNonBlank(getRawEnv(environment, "PGSSLMODE"), "require");

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host.trim());
        if (port != null && !port.isBlank()) {
            jdbc.append(':').append(port.trim());
        }
        jdbc.append('/').append(database.trim());
        if (sslMode != null && !sslMode.isBlank()) {
            jdbc.append("?sslmode=").append(sslMode.trim());
        }
        return new JdbcDataSourceConfig(jdbc.toString(), user, password, "org.postgresql.Driver");
    }

    static JdbcDataSourceConfig parseDatabaseUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("jdbc:")) {
            String driver = lower.startsWith("jdbc:postgresql:") ? "org.postgresql.Driver" : null;
            return new JdbcDataSourceConfig(trimmed, null, null, driver);
        }
        if (!lower.startsWith("postgres://") && !lower.startsWith("postgresql://")) {
            return null;
        }

        String remainder = trimmed.substring(trimmed.indexOf("://") + 3);
        URI uri = URI.create("postgresql://" + remainder);

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return null;
        }
        int port = uri.getPort();
        String path = uri.getRawPath();
        if (path == null || path.isBlank() || "/".equals(path)) {
            path = "/postgres";
        }

        String username = null;
        String password = null;
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null && !userInfo.isEmpty()) {
            int colonIdx = userInfo.indexOf(':');
            if (colonIdx >= 0) {
                username = percentDecode(userInfo.substring(0, colonIdx));
                password = percentDecode(userInfo.substring(colonIdx + 1));
            } else {
                username = percentDecode(userInfo);
            }
        }

        String normalizedQuery = normalizePostgresQuery(uri.getRawQuery());
        StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://").append(host);
        if (port > 0) {
            jdbcUrl.append(':').append(port);
        }
        jdbcUrl.append(path);
        if (!normalizedQuery.isEmpty()) {
            jdbcUrl.append('?').append(normalizedQuery);
        }

        return new JdbcDataSourceConfig(jdbcUrl.toString(), username, password, "org.postgresql.Driver");
    }

    private static String normalizePostgresQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "";
        }
        String[] parts = rawQuery.split("&");
        List<String> normalized = new ArrayList<>(parts.length);
        for (String part : parts) {
            if (part == null || part.isBlank()) {
                continue;
            }
            int eqIdx = part.indexOf('=');
            if (eqIdx > 0) {
                String key = part.substring(0, eqIdx);
                String value = part.substring(eqIdx + 1);
                if ("channel_binding".equalsIgnoreCase(key)) {
                    // pgjdbc expects camelCase channelBinding rather than libpq's channel_binding.
                    key = "channelBinding";
                }
                normalized.add(key + "=" + value);
            } else {
                normalized.add(part);
            }
        }
        return String.join("&", normalized);
    }

    private static String percentDecode(String input) {
        if (input == null || input.indexOf('%') < 0) {
            return input;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '%' && i + 2 < input.length()) {
                int hi = Character.digit(input.charAt(i + 1), 16);
                int lo = Character.digit(input.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    out.write((hi << 4) + lo);
                    i += 2;
                    continue;
                }
            }
            byte[] utf8 = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
            out.write(utf8, 0, utf8.length);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String getRawEnv(ConfigurableEnvironment environment, String name) {
        String prop = environment.getProperty(name);
        return prop != null && !prop.isBlank() ? prop : null;
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }

    private static Object firstNonNull(Object a, Object b) {
        return a != null ? a : b;
    }
}
