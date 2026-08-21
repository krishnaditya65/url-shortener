package com.example.url_shortener.health;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component("redisConnectivityHealthIndicator")
public class RedisHealthIndicator implements HealthIndicator {

    private final RedisConnectionFactory redisConnectionFactory;

    @Override
    public Health health() {
        try (var redisConnection = redisConnectionFactory.getConnection()) {
            String pingResponse = redisConnection.ping();
            return Health.up().withDetail("pingResponse", pingResponse).build();
        } catch (Exception connectivityProbeFailure) {
            log.warn("Redis connectivity probe failed", connectivityProbeFailure);
            return Health.down(connectivityProbeFailure).build();
        }
    }
}
