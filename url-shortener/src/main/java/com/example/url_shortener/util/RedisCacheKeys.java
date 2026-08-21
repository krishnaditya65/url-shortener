package com.example.url_shortener.util;

public final class RedisCacheKeys {

    private static final String KEY_NAMESPACE = "url_shortener";

    public static final String SHORT_CODE_COUNTER_KEY = KEY_NAMESPACE + ":short_code_counter";

    public static final String EXPIRATION_CLEANUP_LOCK_KEY = KEY_NAMESPACE + ":expiration_cleanup_lock";

    public static final String PENDING_CLICK_CODES_SET_KEY = KEY_NAMESPACE + ":pending_click_codes";

    private static final String URL_MAPPING_CACHE_KEY_PREFIX = KEY_NAMESPACE + ":url_mapping:";

    private static final String RATE_LIMIT_WINDOW_KEY_PREFIX = KEY_NAMESPACE + ":rate_limit_window:";

    private static final String CLICK_TOTAL_COUNTER_KEY_PREFIX = KEY_NAMESPACE + ":click_total:";

    private static final String CLICK_DAILY_COUNTER_KEY_PREFIX = KEY_NAMESPACE + ":click_daily:";

    private static final String LAST_ACCESSED_TIMESTAMP_KEY_PREFIX = KEY_NAMESPACE + ":last_accessed:";

    private RedisCacheKeys() {
    }

    public static String buildUrlMappingCacheKey(String shortCode) {
        return URL_MAPPING_CACHE_KEY_PREFIX + shortCode;
    }

    public static String buildRateLimitWindowKey(String clientIdentifier) {
        return RATE_LIMIT_WINDOW_KEY_PREFIX + clientIdentifier;
    }

    public static String buildClickTotalCounterKey(String shortCode) {
        return CLICK_TOTAL_COUNTER_KEY_PREFIX + shortCode;
    }

    public static String buildClickDailyCounterKey(String shortCode, String dayBucket) {
        return CLICK_DAILY_COUNTER_KEY_PREFIX + shortCode + ":" + dayBucket;
    }

    public static String buildLastAccessedTimestampKey(String shortCode) {
        return LAST_ACCESSED_TIMESTAMP_KEY_PREFIX + shortCode;
    }
}
