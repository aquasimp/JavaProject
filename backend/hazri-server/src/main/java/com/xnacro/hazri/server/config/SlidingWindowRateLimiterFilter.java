package com.xnacro.hazri.server.config;

import com.xnacro.hazri.core.ratelimit.SlidingWindowRateLimiter;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;

/**
 * Servlet filter applying per-IP and per-user {@link SlidingWindowRateLimiter} policies
 * on login, challenge, attendance, and live-secrets endpoints (§9).
 */
public class SlidingWindowRateLimiterFilter extends OncePerRequestFilter {

    private static final Duration ONE_MINUTE = Duration.ofMinutes(1);

    private final SlidingWindowRateLimiter loginLimiter;
    private final SlidingWindowRateLimiter challengeLimiter;
    private final SlidingWindowRateLimiter attendanceLimiter;
    private final SlidingWindowRateLimiter liveSecretsLimiter;
    private final CryptoService cryptoService;

    public SlidingWindowRateLimiterFilter(HazriProperties properties, CryptoService cryptoService, Clock clock) {
        this.loginLimiter = new SlidingWindowRateLimiter(
                properties.security().rateLimit().loginPerMinutePerIp(), ONE_MINUTE, clock);
        this.challengeLimiter = new SlidingWindowRateLimiter(
                properties.security().rateLimit().challengePerMinutePerUser(), ONE_MINUTE, clock);
        this.attendanceLimiter = new SlidingWindowRateLimiter(
                properties.security().rateLimit().attendancePerMinutePerUser(), ONE_MINUTE, clock);
        this.liveSecretsLimiter = new SlidingWindowRateLimiter(60, ONE_MINUTE, clock);
        this.cryptoService = cryptoService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String method = request.getMethod();
        String path = request.getRequestURI();

        SlidingWindowRateLimiter.Decision decision = null;
        if ("POST".equalsIgnoreCase(method) && "/api/v1/auth/login".equals(path)) {
            String ipKey = cryptoService.hashWithPepper(IpResolver.resolveClientIp(request));
            decision = loginLimiter.tryAcquire("login:" + ipKey);
        } else if ("POST".equalsIgnoreCase(method) && path.startsWith("/api/v1/sessions/")
                && path.endsWith("/attendance/challenge")) {
            decision = challengeLimiter.tryAcquire("challenge:" + userOrIpKey(request));
        } else if ("POST".equalsIgnoreCase(method) && path.startsWith("/api/v1/sessions/")
                && path.endsWith("/attendance")) {
            decision = attendanceLimiter.tryAcquire("attendance:" + userOrIpKey(request));
        } else if ("GET".equalsIgnoreCase(method) && path.startsWith("/api/v1/sessions/")
                && path.endsWith("/live-secrets")) {
            decision = liveSecretsLimiter.tryAcquire("secrets:" + userOrIpKey(request));
        }

        if (decision != null && !decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            String body = "{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                    + "\"detail\":\"Too many attempts. Please wait a minute.\",\"code\":\"RATE_LIMITED\"}";
            response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String userOrIpKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return cryptoService.hashWithPepper(IpResolver.resolveClientIp(request));
    }
}
