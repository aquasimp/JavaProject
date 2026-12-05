package com.xnacro.hazri.core.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe sliding-window rate limiter implemented using per-key {@link Deque} timestamps
 * inside a {@link ConcurrentHashMap} (§9).
 */
public final class SlidingWindowRateLimiter {

    public record Decision(boolean allowed, int remaining, long retryAfterSeconds) {
    }

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> buckets = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(int maxRequests, Duration window, Clock clock) {
        if (maxRequests < 1) {
            throw new IllegalArgumentException("maxRequests must be >= 1");
        }
        this.maxRequests = maxRequests;
        this.window = Objects.requireNonNull(window, "window is required");
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("window must be positive");
        }
        this.clock = Objects.requireNonNull(clock, "clock is required");
    }

    /**
     * Attempts to record one request under {@code key} and reports whether it is permitted.
     */
    public Decision tryAcquire(String key) {
        Objects.requireNonNull(key, "key is required");
        Instant now = clock.instant();
        Instant cutoff = now.minus(window);
        Deque<Instant> timestamps = buckets.computeIfAbsent(key, ignored -> new ArrayDeque<>());

        synchronized (timestamps) {
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= maxRequests) {
                Instant oldest = timestamps.peekFirst();
                long millisUntilExpiry = Math.max(1000L, Duration.between(now, oldest.plus(window)).toMillis());
                long retryAfterSeconds = (millisUntilExpiry + 999L) / 1000L;
                return new Decision(false, 0, retryAfterSeconds);
            }
            timestamps.addLast(now);
            int remaining = maxRequests - timestamps.size();
            return new Decision(true, remaining, 0L);
        }
    }

    /**
     * Removes completely expired buckets to bound memory in long-running processes.
     */
    public void evictExpired() {
        Instant cutoff = clock.instant().minus(window);
        buckets.entrySet().removeIf(entry -> {
            Deque<Instant> timestamps = entry.getValue();
            synchronized (timestamps) {
                while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                    timestamps.removeFirst();
                }
                return timestamps.isEmpty();
            }
        });
    }
}
