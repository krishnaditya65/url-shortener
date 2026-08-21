package com.example.url_shortener.service;

import com.example.url_shortener.util.Base62Encoder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Distributed counter with client-side batching.
 *
 * <p>Each instance claims a contiguous range of numeric IDs from Redis with a single
 * {@code INCRBY} call, then serves IDs from that range lock-free via an {@link AtomicLong}.
 * Only one Redis round-trip happens per {@code counter-batch-size} generated IDs.</p>
 */
@Slf4j
@Service
public class ShortCodeCounterService {

    private final RedisShortCodeCounterClient redisShortCodeCounterClient;

    private final long shortCodeCounterBatchSize;

    private final Counter claimedIdBatchesCounter;

    private final AtomicLong lastAllocatedNumericId = new AtomicLong(Long.MIN_VALUE);

    private volatile long allocatedIdRangeEndExclusive = Long.MIN_VALUE;

    private final ReentrantLock idRangeAllocationLock = new ReentrantLock();

    public ShortCodeCounterService(RedisShortCodeCounterClient redisShortCodeCounterClient,
                                   MeterRegistry meterRegistry,
                                   @Value("${app.short-code-generation.counter-batch-size}") long shortCodeCounterBatchSize) {
        this.redisShortCodeCounterClient = redisShortCodeCounterClient;
        this.shortCodeCounterBatchSize = shortCodeCounterBatchSize;
        this.claimedIdBatchesCounter = Counter.builder("url_shortener_counter_batches_claimed_total")
                .description("Number of numeric ID batches claimed from the shared Redis counter")
                .register(meterRegistry);
    }

    public String nextShortCode() {
        long nextNumericId = nextNumericId();
        return Base62Encoder.padToLength(Base62Encoder.encode(nextNumericId), 6);
    }

    private long nextNumericId() {
        while (true) {
            long candidateNumericId = lastAllocatedNumericId.incrementAndGet();
            if (candidateNumericId < allocatedIdRangeEndExclusive) {
                return candidateNumericId;
            }
            claimNextNumericIdRangeFromRedis();
        }
    }

    private void claimNextNumericIdRangeFromRedis() {
        idRangeAllocationLock.lock();
        try {
            if (lastAllocatedNumericId.get() < allocatedIdRangeEndExclusive) {
                return;
            }
            long newAllocatedIdRangeEndExclusive =
                    redisShortCodeCounterClient.incrementShortCodeCounter(shortCodeCounterBatchSize);
            long newAllocatedIdRangeStartInclusive = newAllocatedIdRangeEndExclusive - shortCodeCounterBatchSize;
            lastAllocatedNumericId.set(newAllocatedIdRangeStartInclusive - 1);
            allocatedIdRangeEndExclusive = newAllocatedIdRangeEndExclusive;
            claimedIdBatchesCounter.increment();
            log.info("Claimed new numeric ID range [{}, {}) from the shared Redis counter",
                    newAllocatedIdRangeStartInclusive, newAllocatedIdRangeEndExclusive);
        } finally {
            idRangeAllocationLock.unlock();
        }
    }
}
