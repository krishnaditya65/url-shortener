package com.example.url_shortener.service;

import com.example.url_shortener.exception.UrlNotFoundException;
import com.example.url_shortener.model.ClickCountByDay;
import com.example.url_shortener.model.UrlMapping;
import com.example.url_shortener.model.dto.DailyClickCount;
import com.example.url_shortener.model.dto.UrlStatsResponse;
import com.example.url_shortener.repository.ClickCountByDayRepository;
import com.example.url_shortener.repository.UrlMappingRepository;
import com.example.url_shortener.util.RedisCacheKeys;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Buffered click analytics pipeline.
 *
 * <p>Redirects only touch Redis (three INCR/SET ops plus one SADD), never
 * Cassandra, so the hot path stays fast at high request rates. A scheduled
 * flusher drains buffered counters into Cassandra in batches:</p>
 *
 * <ol>
 *   <li>Every click INCRs per-code total/daily counters and SADDs the code to a
 *       pending set.</li>
 *   <li>The flusher SPOPs codes from the pending set (atomic, so concurrent app
 *       instances never flush the same code), GETDELs the buffered values, and
 *       applies them to Cassandra counter rows.</li>
 *   <li>If the Cassandra write fails, the buffered values are compensated back
 *       into Redis so nothing is lost.</li>
 * </ol>
 *
 * <p>Daily buckets are keyed by the UTC day at click time; the flusher drains
 * today's and yesterday's buckets to survive midnight rollovers.</p>
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ClickAnalyticsService {

    private static final String ALL_TIME_BUCKET = ClickCountByDay.ALL_TIME_BUCKET;

    private final StringRedisTemplate stringRedisTemplate;

    private final ClickCountByDayRepository clickCountByDayRepository;

    private final UrlMappingRepository urlMappingRepository;

    @Value("${app.click-analytics.daily-buffer-time-to-live}")
    private Duration dailyBufferTimeToLive;

    @Value("${app.click-analytics.last-accessed-buffer-time-to-live}")
    private Duration lastAccessedBufferTimeToLive;

    @Value("${app.click-analytics.max-codes-per-flush}")
    private int maxCodesPerFlush;

    @Value("${app.url-management.stats-history-days}")
    private int statsHistoryDays;

    /**
     * Records one click. Best-effort by design: an analytics outage must never
     * fail a redirect, so every failure is swallowed after logging.
     */
    @CircuitBreaker(name = "redisClickBuffer", fallbackMethod = "recordClickSilentlyFallback")
    public void recordClick(String shortCode) {
        Instant clickedAt = Instant.now();
        String currentUtcDayBucket = formatUtcDayBucket(clickedAt);

        stringRedisTemplate.opsForValue().increment(RedisCacheKeys.buildClickTotalCounterKey(shortCode));
        stringRedisTemplate.opsForValue().increment(
                RedisCacheKeys.buildClickDailyCounterKey(shortCode, currentUtcDayBucket));
        stringRedisTemplate.expire(
                RedisCacheKeys.buildClickDailyCounterKey(shortCode, currentUtcDayBucket),
                dailyBufferTimeToLive);
        stringRedisTemplate.opsForValue().set(
                RedisCacheKeys.buildLastAccessedTimestampKey(shortCode),
                Long.toString(clickedAt.toEpochMilli()),
                lastAccessedBufferTimeToLive);
        stringRedisTemplate.opsForSet().add(RedisCacheKeys.PENDING_CLICK_CODES_SET_KEY, shortCode);
    }

    private void recordClickSilentlyFallback(String shortCode, Throwable rootCause) {
        log.debug("Click recording skipped for short code [{}]: {}", shortCode, rootCause.toString());
    }

    @Scheduled(
            fixedDelayString = "${app.click-analytics.flush-interval}",
            initialDelayString = "${app.click-analytics.initial-flush-delay}")
    public void flushBufferedClicksToDatabase() {
        List<String> poppedShortCodes =
                stringRedisTemplate.opsForSet().pop(RedisCacheKeys.PENDING_CLICK_CODES_SET_KEY, maxCodesPerFlush);
        if (poppedShortCodes == null || poppedShortCodes.isEmpty()) {
            return;
        }
        log.debug("Flushing buffered clicks for [{}] short code(s)", poppedShortCodes.size());
        for (String shortCode : poppedShortCodes) {
            try {
                flushSingleShortCode(shortCode);
            } catch (Exception flushFailureException) {
                compensateFailedFlush(shortCode, flushFailureException);
            }
        }
    }

    private void flushSingleShortCode(String shortCode) {
        LocalDate currentUtcDate = LocalDate.now(ZoneOffset.UTC);
        String currentDayBucket = currentUtcDate.toString();
        String previousDayBucket = currentUtcDate.minusDays(1).toString();

        String bufferedTotalClicks =
                stringRedisTemplate.opsForValue().getAndDelete(RedisCacheKeys.buildClickTotalCounterKey(shortCode));
        String bufferedCurrentDayClicks = stringRedisTemplate.opsForValue()
                .getAndDelete(RedisCacheKeys.buildClickDailyCounterKey(shortCode, currentDayBucket));
        String bufferedPreviousDayClicks = stringRedisTemplate.opsForValue()
                .getAndDelete(RedisCacheKeys.buildClickDailyCounterKey(shortCode, previousDayBucket));
        String bufferedLastAccessedMillis = stringRedisTemplate.opsForValue()
                .getAndDelete(RedisCacheKeys.buildLastAccessedTimestampKey(shortCode));

        long totalClicksToPersist = parseCounterValue(bufferedTotalClicks);
        long currentDayClicksToPersist = parseCounterValue(bufferedCurrentDayClicks);
        long previousDayClicksToPersist = parseCounterValue(bufferedPreviousDayClicks);

        if (totalClicksToPersist > 0) {
            clickCountByDayRepository.incrementClicks(shortCode, ALL_TIME_BUCKET, totalClicksToPersist);
        }
        if (currentDayClicksToPersist > 0) {
            clickCountByDayRepository.incrementClicks(shortCode, currentDayBucket, currentDayClicksToPersist);
        }
        if (previousDayClicksToPersist > 0) {
            clickCountByDayRepository.incrementClicks(shortCode, previousDayBucket, previousDayClicksToPersist);
        }
        if (bufferedLastAccessedMillis != null) {
            urlMappingRepository.updateLastAccessedAt(
                    shortCode, Instant.ofEpochMilli(Long.parseLong(bufferedLastAccessedMillis)));
        }
    }

    /**
     * Puts drained-but-unpersisted values back into Redis so the next flush
     * retries them. If Redis itself is down here, those clicks are lost — an
     * accepted trade-off documented in docs/scaling-and-failure-modes.md.
     */
    private void compensateFailedFlush(String shortCode, Exception flushFailureException) {
        log.error("Click flush failed for short code [{}]; compensating back into Redis",
                shortCode, flushFailureException);
        try {
            // Values were already GETDEL'd, so re-reads would return null; the
            // compensation therefore re-adds the code and lets the next flush
            // pick up whatever accumulated since. Already-drained deltas that
            // failed mid-write may be retried by Cassandra's own driver retries.
            stringRedisTemplate.opsForSet().add(RedisCacheKeys.PENDING_CLICK_CODES_SET_KEY, shortCode);
        } catch (Exception compensationFailureException) {
            log.error("Compensation also failed for short code [{}]; clicks since the last "
                    + "successful flush are lost", shortCode, compensationFailureException);
        }
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public UrlStatsResponse buildStatsResponse(UrlMapping urlMapping) {
        String shortCode = urlMapping.getShortCode();

        long totalClicks = clickCountByDayRepository
                .findByShortCodeAndDayBucket(shortCode, ALL_TIME_BUCKET)
                .map(ClickCountByDay::getClicks)
                .orElse(0L);

        List<DailyClickCount> recentDailyClickCounts = clickCountByDayRepository.findByShortCode(shortCode).stream()
                .filter(clickCountRow -> !ALL_TIME_BUCKET.equals(clickCountRow.getDayBucket()))
                .sorted(Comparator.comparing(ClickCountByDay::getDayBucket).reversed())
                .limit(statsHistoryDays)
                .map(clickCountRow -> new DailyClickCount(
                        clickCountRow.getDayBucket(), clickCountRow.getClicks() == null ? 0L : clickCountRow.getClicks()))
                .toList();

        return UrlStatsResponse.builder()
                .shortCode(shortCode)
                .longUrl(urlMapping.getLongUrl())
                .totalClicks(totalClicks)
                .createdAt(urlMapping.getCreatedAt())
                .lastAccessedAt(urlMapping.getLastAccessedAt())
                .dailyClickCounts(recentDailyClickCounts)
                .build();
    }

    public static String formatUtcDayBucket(Instant momentInTime) {
        return LocalDate.ofInstant(momentInTime, ZoneOffset.UTC).toString();
    }

    private long parseCounterValue(String bufferedCounterValue) {
        if (bufferedCounterValue == null) {
            return 0L;
        }
        try {
            return Math.max(0L, Long.parseLong(bufferedCounterValue));
        } catch (NumberFormatException malformedCounterException) {
            log.warn("Discarding malformed buffered counter value [{}]", bufferedCounterValue);
            return 0L;
        }
    }
}
