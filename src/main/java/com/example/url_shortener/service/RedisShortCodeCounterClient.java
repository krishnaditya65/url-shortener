package com.example.url_shortener.service;

import com.example.url_shortener.exception.ShortCodeGenerationException;
import com.example.url_shortener.util.RedisCacheKeys;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component
public class RedisShortCodeCounterClient {

    private final StringRedisTemplate stringRedisTemplate;

    @CircuitBreaker(name = "redisCounter", fallbackMethod = "incrementCounterFallback")
    public long incrementShortCodeCounter(long incrementByBatchSize) {
        Long newCounterValue =
                stringRedisTemplate.opsForValue().increment(RedisCacheKeys.SHORT_CODE_COUNTER_KEY, incrementByBatchSize);
        if (newCounterValue == null) {
            throw new IllegalStateException("Redis INCRBY returned no value for short code counter");
        }
        return newCounterValue;
    }

    private long incrementCounterFallback(long incrementByBatchSize, Throwable rootCause) {
        throw new ShortCodeGenerationException(
                "Short code counter is unavailable because Redis cannot be reached", rootCause);
    }
}
