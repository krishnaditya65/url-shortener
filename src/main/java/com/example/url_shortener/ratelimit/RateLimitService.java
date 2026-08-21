package com.example.url_shortener.ratelimit;

import com.example.url_shortener.util.RedisCacheKeys;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Distributed sliding-window rate limiter backed by a Redis sorted set per client IP.
 *
 * <p>Each request adds a uniquely-scored member (current epoch millis); members older than
 * the 60-second window are trimmed before counting. The window state lives entirely in Redis,
 * so the limit holds globally across all application instances.</p>
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class RateLimitService {

    private static final long RATE_LIMIT_WINDOW_SECONDS = 60;

    private final StringRedisTemplate stringRedisTemplate;

    @Value("${app.rate-limiting.max-requests-per-minute-per-client-ip}")
    private int maxRequestsPerMinutePerClientIp;

    @CircuitBreaker(name = "redisRateLimiter", fallbackMethod = "allowRequestFallback")
    public boolean allowRequest(String clientIpAddress) {
        String rateLimitWindowKey = RedisCacheKeys.buildRateLimitWindowKey(clientIpAddress);
        long currentEpochMillis = Instant.now().toEpochMilli();
        long windowStartEpochMillis = currentEpochMillis - RATE_LIMIT_WINDOW_SECONDS * 1000;

        stringRedisTemplate.opsForZSet()
                .removeRangeByScore(rateLimitWindowKey, 0, windowStartEpochMillis);
        stringRedisTemplate.opsForZSet()
                .add(rateLimitWindowKey, UUID.randomUUID() + ":" + currentEpochMillis, currentEpochMillis);
        stringRedisTemplate.expire(rateLimitWindowKey, Duration.ofSeconds(RATE_LIMIT_WINDOW_SECONDS));

        Long requestsWithinCurrentWindow = stringRedisTemplate.opsForZSet().zCard(rateLimitWindowKey);
        return requestsWithinCurrentWindow != null && requestsWithinCurrentWindow <= maxRequestsPerMinutePerClientIp;
    }

    public int getMaxRequestsPerMinuteAllowed() {
        return maxRequestsPerMinutePerClientIp;
    }

    private boolean allowRequestFallback(String clientIpAddress, Throwable rootCause) {
        log.warn("Rate limiting degraded for client IP [{}]; allowing request: {}",
                clientIpAddress, rootCause.toString());
        return true;
    }
}
