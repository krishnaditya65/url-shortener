package com.example.url_shortener.service;

import com.example.url_shortener.model.UrlMapping;
import com.example.url_shortener.model.UrlMappingCacheEntry;
import com.example.url_shortener.util.RedisCacheKeys;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
@Service
public class CacheService {

    private static final Duration MAXIMUM_URL_MAPPING_CACHE_TTL = Duration.ofHours(2);

    private final StringRedisTemplate stringRedisTemplate;

    private final ObjectMapper objectMapper;

    @Value("${app.caching.url-mapping-time-to-live}")
    private Duration configuredUrlMappingCacheTtl;

    @CircuitBreaker(name = "redisCache", fallbackMethod = "findCachedUrlMappingFallback")
    public Optional<UrlMapping> findCachedUrlMapping(String shortCode) {
        String cachedJsonPayload =
                stringRedisTemplate.opsForValue().get(RedisCacheKeys.buildUrlMappingCacheKey(shortCode));
        if (cachedJsonPayload == null) {
            return Optional.empty();
        }
        UrlMappingCacheEntry cacheEntry = objectMapper.readValue(cachedJsonPayload, UrlMappingCacheEntry.class);
        return Optional.of(cacheEntry.toUrlMapping(shortCode));
    }

    @CircuitBreaker(name = "redisCache", fallbackMethod = "writeThroughSilentlyFallback")
    public void cacheUrlMapping(UrlMapping urlMapping) {
        Duration effectiveCacheTtl = computeEffectiveCacheTtl(urlMapping);
        stringRedisTemplate.opsForValue().set(
                RedisCacheKeys.buildUrlMappingCacheKey(urlMapping.getShortCode()),
                objectMapper.writeValueAsString(UrlMappingCacheEntry.fromUrlMapping(urlMapping)),
                effectiveCacheTtl);
    }

    @CircuitBreaker(name = "redisCache", fallbackMethod = "evictSilentlyFallback")
    public void evictUrlMapping(String shortCode) {
        stringRedisTemplate.delete(RedisCacheKeys.buildUrlMappingCacheKey(shortCode));
    }

    private Duration computeEffectiveCacheTtl(UrlMapping urlMapping) {
        if (urlMapping.getExpiresAt() == null) {
            return configuredUrlMappingCacheTtl;
        }
        Duration timeUntilExpiry = Duration.between(Instant.now(), urlMapping.getExpiresAt());
        if (timeUntilExpiry.isNegative() || timeUntilExpiry.isZero()) {
            return Duration.ZERO;
        }
        return timeUntilExpiry.compareTo(MAXIMUM_URL_MAPPING_CACHE_TTL) < 0
                ? timeUntilExpiry
                : MAXIMUM_URL_MAPPING_CACHE_TTL;
    }

    private Optional<UrlMapping> findCachedUrlMappingFallback(String shortCode, Throwable rootCause) {
        log.warn("Redis cache lookup degraded for short code [{}]: {}", shortCode, rootCause.toString());
        return Optional.empty();
    }

    private void writeThroughSilentlyFallback(UrlMapping urlMapping, Throwable rootCause) {
        log.warn("Redis write-through caching degraded for short code [{}]: {}",
                urlMapping.getShortCode(), rootCause.toString());
    }

    private void evictSilentlyFallback(String shortCode, Throwable rootCause) {
        log.warn("Redis cache eviction degraded for short code [{}]: {}", shortCode, rootCause.toString());
    }
}
