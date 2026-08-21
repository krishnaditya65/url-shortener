package com.example.url_shortener.service;

import com.example.url_shortener.model.UrlMapping;
import com.example.url_shortener.repository.UrlByLongUrlRepository;
import com.example.url_shortener.repository.UrlMappingRepository;
import com.example.url_shortener.util.RedisCacheKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Periodically removes expired URL mappings from Cassandra and evicts them from the cache.
 *
 * <p>A Redis {@code SET NX} lock guarantees that only one application instance runs the
 * cleanup pass at a time when multiple instances are deployed.</p>
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ExpirationCleanupService {

    private final UrlMappingRepository urlMappingRepository;

    private final UrlByLongUrlRepository urlByLongUrlRepository;

    private final CacheService cacheService;

    private final StringRedisTemplate stringRedisTemplate;

    @Value("${app.expiration-cleanup.distributed-lock-time-to-live}")
    private Duration distributedLockTimeToLive;

    @Scheduled(
            fixedDelayString = "${app.expiration-cleanup.cleanup-interval}",
            initialDelayString = "PT1M")
    public void runExpirationCleanupIfLockAcquired() {
        String cleanupInstanceId = UUID.randomUUID().toString();
        Boolean lockAcquired = stringRedisTemplate.opsForValue()
                .setIfAbsent(RedisCacheKeys.EXPIRATION_CLEANUP_LOCK_KEY, cleanupInstanceId, distributedLockTimeToLive);
        if (!Boolean.TRUE.equals(lockAcquired)) {
            log.info("Skipping expiration cleanup; another instance holds the distributed lock");
            return;
        }
        try {
            deleteExpiredUrlMappings();
        } finally {
            stringRedisTemplate.delete(RedisCacheKeys.EXPIRATION_CLEANUP_LOCK_KEY);
        }
    }

    private void deleteExpiredUrlMappings() {
        Instant currentMoment = Instant.now();
        long expiredMappingsDeleted = 0;
        for (UrlMapping urlMapping : urlMappingRepository.findAll()) {
            if (!urlMapping.isExpiredAt(currentMoment)) {
                continue;
            }
            urlMappingRepository.delete(urlMapping);
            urlByLongUrlRepository.deleteById(urlMapping.getLongUrl());
            cacheService.evictUrlMapping(urlMapping.getShortCode());
            expiredMappingsDeleted++;
        }
        if (expiredMappingsDeleted > 0) {
            log.info("Expiration cleanup deleted [{}] expired URL mappings", expiredMappingsDeleted);
        }
    }
}
