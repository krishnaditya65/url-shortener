# Configuration

All runtime configuration lives in `src/main/resources/application.yml`, with two
profile overrides: `application-local.yml` (bare-metal dev) and
`application-docker.yml` (compose). Activate with `SPRING_PROFILES_ACTIVE=local|docker`.

## Spring Data

| Property | Default | Purpose |
|---|---|---|
| `spring.data.cassandra.contact-points` | `localhost:9042` | Cassandra host(s) |
| `spring.data.cassandra.local-datacenter` | `datacenter1` | driver DC awareness |
| `spring.data.cassandra.keyspace-name` | `url_shortener` | keyspace |
| `spring.data.cassandra.username/password` | `cassandra` | auth |
| `spring.data.cassandra.schema-action` | `none` | schema is applied by the init container, not the app |
| `spring.data.redis.host/port` | `localhost:6379` | Redis |

## Application knobs (`app.*`)

| Property | Default | Purpose |
|---|---|---|
| `app.short-code-generation.counter-batch-size` | `1000` | IDs claimed per Redis `INCRBY`; higher = fewer Redis calls, larger unused gaps on restart |
| `app.short-code-generation.base62-short-code-length` | `6` | zero-pad target for generated codes (≈56B space) |
| `app.short-url.base-url` | `http://localhost:8080` | prefix used when building `shortUrl` in responses |
| `app.rate-limiting.max-requests-per-minute-per-client-ip` | `60` | sliding-window limit on `/api/**` |
| `app.caching.url-mapping-time-to-live` | `2h` | cache TTL ceiling; effective TTL = min(this, time-to-expiry) |
| `app.expiration-cleanup.cleanup-interval` | `PT1H` | scheduled cleanup cadence |
| `app.expiration-cleanup.distributed-lock-time-to-live` | `PT10M` | TTL of the Redis cleanup lock (crash-safety) |
| `app.security.api-key-header` | `X-API-Key` | header carrying the API key |
| `app.security.bootstrap-admin-api-key` | `dev-admin-key-change-me` | seeds the first ADMIN account; override via `BOOTSTRAP_ADMIN_API_KEY` outside dev |
| `app.click-analytics.flush-interval` | `PT15S` | cadence of Redis→Cassandra click flushes |
| `app.click-analytics.initial-flush-delay` | `PT30S` | delay before the first flush after startup |
| `app.click-analytics.max-codes-per-flush` | `500` | max distinct codes drained per pass |
| `app.click-analytics.daily-buffer-time-to-live` | `PT48H` | TTL of buffered daily counters (covers midnight rollover) |
| `app.click-analytics.last-accessed-buffer-time-to-live` | `PT168H` | TTL of the buffered last-accessed timestamp |
| `app.url-management.max-bulk-items` | `50` | cap on bulk-create batch size |
| `app.url-management.stats-history-days` | `30` | daily buckets returned by the stats endpoint |
| `app.qr-codes.default-size` / `min-size` / `max-size` | `256/64/1024` | QR pixel size clamping |

## Resilience4j

Five circuit-breaker instances, all count-based:

| Instance | Guards | Open-state wait |
|---|---|---|
| `redisCache` | cache get/put/evict | 10s |
| `redisCounter` | counter `INCRBY` | 10s |
| `redisRateLimiter` | rate-limit window ops | 10s |
| `redisClickBuffer` | per-click analytics writes | 10s |
| `cassandraDatabase` | create/resolve/auth/stats DB paths | 15s |

Shared tuning: window 10 calls, minimum 5 calls before evaluation, opens at 50%
failure rate, 3 probe calls in half-open.

Fallback behavior per instance:
- `redisCache` → empty reads / silent writes (degrade to DB-only)
- `redisRateLimiter` → allow all traffic
- `redisClickBuffer` → silent skip (analytics never breaks redirects)
- `redisCounter` → **no fallback** — raises 503 (ID generation is hard-dependent)
- `cassandraDatabase` → no fallback — open circuit surfaces as 503

## Observability & logging

- Actuator exposes `health`, `info`, `prometheus`.
- Built-in Cassandra/Redis health indicators are disabled; custom ones provide details.
- Console log pattern embeds `%X{correlationId}` from the MDC.

## Environment variables honored

`CASSANDRA_CONTACT_POINTS`, `CASSANDRA_LOCAL_DATACENTER`, `CASSANDRA_KEYSPACE_NAME`,
`CASSANDRA_USERNAME`, `CASSANDRA_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`,
`SHORT_URL_BASE_URL`, `SPRING_PROFILES_ACTIVE`, `BOOTSTRAP_ADMIN_API_KEY`.

## Schema note

The new tables (`accounts`, `click_counts_by_day`) and the new `url_mappings`
columns (`owner_account_id`, `visibility`, `status`, `last_accessed_at`) require
a fresh Cassandra volume: `docker compose down -v && docker compose up --build`.
