package com.medexa.auth.service;

import com.medexa.auth.config.AuthProperties;
import com.medexa.common.exception.RateLimitExceededException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LoginRateLimiterService {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final AuthProperties authProperties;
    private final Map<String, Deque<Instant>> attemptsByKey = new ConcurrentHashMap<>();

    public void assertAllowed(String email, String ipAddress) {
        Instant now = Instant.now();
        Duration window = Duration.ofMinutes(authProperties.getRateLimit().getWindowMinutes());
        int maxAttempts = authProperties.getRateLimit().getMaxAttempts();

        checkBucket(buildKey(email, ipAddress), maxAttempts, now, window);
        if (email != null && !email.isBlank()) {
            checkBucket(buildEmailKey(email), Math.max(maxAttempts * 2, maxAttempts), now, window);
        }
    }

    public void recordFailure(String email, String ipAddress) {
        Instant now = Instant.now();
        Duration window = Duration.ofMinutes(authProperties.getRateLimit().getWindowMinutes());
        evictIfOversized(now, window);

        recordInBucket(buildKey(email, ipAddress), now, window);
        if (email != null && !email.isBlank()) {
            recordInBucket(buildEmailKey(email), now, window);
        }
    }

    public void reset(String email, String ipAddress) {
        attemptsByKey.remove(buildKey(email, ipAddress));
        if (email != null && !email.isBlank()) {
            attemptsByKey.remove(buildEmailKey(email));
        }
    }

    private void checkBucket(String key, int limit, Instant now, Duration window) {
        Deque<Instant> timestamps = attemptsByKey.get(key);
        if (timestamps == null) {
            return;
        }
        synchronized (timestamps) {
            pruneExpired(timestamps, now, window);
            if (timestamps.size() >= limit) {
                Instant oldest = timestamps.peekFirst();
                long retryAfterSeconds = oldest != null
                        ? Math.max(1L, Duration.between(now, oldest.plus(window)).getSeconds())
                        : window.getSeconds();
                throw new RateLimitExceededException(
                        "Too many failed login attempts. Please wait before trying again.",
                        retryAfterSeconds
                );
            }
        }
    }

    private void recordInBucket(String key, Instant now, Duration window) {
        Deque<Instant> timestamps = attemptsByKey.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            pruneExpired(timestamps, now, window);
            timestamps.addLast(now);
        }
    }

    private void evictIfOversized(Instant now, Duration window) {
        if (attemptsByKey.size() <= MAX_TRACKED_KEYS) {
            return;
        }
        attemptsByKey.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                pruneExpired(deque, now, window);
                return deque.isEmpty();
            }
        });
    }

    private void pruneExpired(Deque<Instant> timestamps, Instant now, Duration window) {
        Instant cutoff = now.minus(window);
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.pollFirst();
        }
    }

    private String buildKey(String email, String ipAddress) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        String normalizedIp = ipAddress == null ? "unknown" : ipAddress.trim();
        return normalizedEmail + "|" + normalizedIp;
    }

    private String buildEmailKey(String email) {
        return "email|" + email.trim().toLowerCase();
    }
}
