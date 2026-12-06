package com.xnacro.hazri.server.config;

import com.xnacro.hazri.server.common.CryptoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;

/**
 * Stateless Spring Security 7 configuration enforcing JWT authentication, closed CORS,
 * strict security headers, and profile-gated dev tools (Swagger & H2 console).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter,
            CorsConfigurationSource corsConfigurationSource,
            HazriProperties properties,
            CryptoService cryptoService,
            Clock clock,
            Environment environment,
            @Value("${spring.h2.console.enabled:false}") boolean h2Enabled,
            @Value("${springdoc.swagger-ui.enabled:false}") boolean swaggerEnabled
    ) throws Exception {
        boolean nonProdToolsAllowed = environment.acceptsProfiles(Profiles.of("dev", "demo", "test"));
        SlidingWindowRateLimiterFilter rateLimiterFilter =
                new SlidingWindowRateLimiterFilter(properties, cryptoService, clock);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> {
                    headers.contentTypeOptions(with -> {});
                    headers.httpStrictTransportSecurity(hsts -> hsts
                            .includeSubDomains(true)
                            .maxAgeInSeconds(31536000));
                    if (nonProdToolsAllowed && h2Enabled) {
                        headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin);
                    } else {
                        headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::deny);
                    }
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            res.setStatus(HttpStatus.UNAUTHORIZED.value());
                            res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                            String body = "{\"type\":\"about:blank\",\"title\":\"Unauthorized\",\"status\":401,"
                                    + "\"detail\":\"Authentication required\",\"code\":\"UNAUTHORIZED\"}";
                            res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
                        })
                        .accessDeniedHandler((req, res, deniedEx) -> {
                            res.setStatus(HttpStatus.FORBIDDEN.value());
                            res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                            String body = "{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,"
                                    + "\"detail\":\"Access denied\",\"code\":\"FORBIDDEN\"}";
                            res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
                        })
                )
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.POST,
                            "/api/v1/auth/activate",
                            "/api/v1/auth/login",
                            "/api/v1/auth/refresh"
                    ).permitAll();
                    auth.requestMatchers(HttpMethod.GET,
                            "/",
                            "/index.html",
                            "/favicon.ico",
                            "/api/v1/public/meta",
                            "/actuator/health"
                    ).permitAll();

                    if (nonProdToolsAllowed && swaggerEnabled) {
                        auth.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll();
                    }
                    if (nonProdToolsAllowed && h2Enabled) {
                        auth.requestMatchers("/h2-console/**").permitAll();
                    }
                    if (properties != null && properties.features() != null
                            && properties.features().projectorModeEnabled()) {
                        auth.requestMatchers(HttpMethod.GET, "/present/*", "/present/*/otp").permitAll();
                    }

                    auth.requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
                    auth.requestMatchers("/api/v1/**").authenticated();
                    auth.anyRequest().denyAll();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .addFilterAfter(rateLimiterFilter, BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(HazriProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = properties != null && properties.security() != null
                && properties.security().cors() != null
                && properties.security().cors().allowedOrigins() != null
                ? properties.security().cors().allowedOrigins()
                : List.of();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "If-None-Match", "X-Request-Id"));
        config.setExposedHeaders(List.of("ETag", "Retry-After"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", config);
        return source;
    }
}
