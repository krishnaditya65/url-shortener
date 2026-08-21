# Architecture

## System Overview

A single Spring Boot 4 application (modular monolith) fronting two infrastructure stores:

```
                ┌──────────────────────────────────────────────────────────────┐
                │                        url-shortener-app                     │
 Client ──────► │  CorrelationIdFilter → RateLimitInterceptor → Controller     │
                │                              ↓                               │
                │                        UrlShortenerService                  │
                │                       /        |         \                   │
                │          ShortCodeCounterService  CacheService  Repositories │
                │                       \        |         /                   │
                └───────────────────────┼────────┼─────────┼──────────────────┘
                                        ▼        ▼         ▼
                                     Redis     Redis    Cassandra
                                  (counter,   (cache,    (url_mappings,
                                   rate limit, locks)    url_by_long_url)
                                   cleanup lock)
```

Infra (Cassandra + Redis) lives **only** in `docker-compose.yml`; the app never embeds or replaces it.

## Request Flows

### Write path — `POST /api/urls`

1. `CorrelationIdFilter` assigns/propagates `X-Correlation-ID` (MDC + response header).
2. `RateLimitInterceptor` enforces the per-IP sliding window (`/api/**` only).
3. `UrlShortenerService.createShortUrl`:
   - normalize + validate long URL (http/https, host present)
   - dedup via reverse index `url_by_long_url` → return existing short code if hit
   - custom alias: validate format, reject reserved words, reject if taken
   - otherwise: `ShortCodeCounterService.nextShortCode()` → Base62, zero-padded to 6 chars
   - persist to both Cassandra tables, then write-through to Redis cache
4. Respond `201 Created` with `Location: {shortUrl}`.

### Read path — `GET /{shortCode}`

1. Cache lookup in Redis.
2. On miss: Cassandra `url_mappings` lookup → populate cache.
3. Expiry check (`expires_at`) → expired codes behave as unknown (404).
4. Respond `302 Found` with `Location: <long url>`.

## Distributed Patterns

| Pattern | Where | Mechanism |
|---|---|---|
| Distributed counter w/ batching | `ShortCodeCounterService` | Redis `INCRBY 1000` claims a range; local `AtomicLong` serves IDs lock-free; `ReentrantLock` double-check avoids redundant claims |
| Base62 short codes | `Base62Encoder` | counter value → `[0-9a-zA-Z]`, padded to 6 chars (≈56B space) |
| Idempotent creation | `url_by_long_url` table | long URL → short code reverse index |
| Cache-aside read + write-through create | `CacheService` | TTL = min(2h, time-to-expiry) |
| Graceful degradation | fallbacks on all Redis breakers | cache reads return empty, writes no-op, rate limiter allows all |
| Hard dependency on Redis for ID generation | `RedisShortCodeCounterClient` fallback | raises `ShortCodeGenerationException` → 503 |
| Circuit breakers | Resilience4j instances: `redisCache`, `redisCounter`, `redisRateLimiter`, `cassandraDatabase` | 50% failure over 10 calls opens circuit; state transitions logged |
| Distributed cleanup lock | `ExpirationCleanupService` | Redis `SET NX` + TTL; one instance cleans per pass |
| Correlation tracing | `CorrelationIdFilter` | UUID in MDC; every log line and response carries it |
| Observability | Micrometer | timers for create/resolve, counters for batches claimed, resolutions by outcome, creations; exposed at `/actuator/prometheus` |

## Why a Modular Monolith (not microservices)

At this scope the write path is ~3 ms of work and the read path is a single key lookup;
splitting into separate services would add network hops, deployment overhead, and
distributed-transaction complexity without benefit. The package boundaries are deliberately
service-shaped so extraction later is mechanical:

- `service/ShortCodeCounterService` + `RedisShortCodeCounterClient` → standalone ID service
- `ratelimit/*` → standalone edge/gateway filter service
- `service/ExpirationCleanupService` → standalone scheduled worker

## Data Model (Cassandra)

```
url_mappings                          url_by_long_url
─────────────────────────────         ───────────────────────
short_code (PK)      text             long_url (PK)  text
long_url             text             short_code     text
custom_alias         text
created_at           timestamp
expires_at           timestamp
creator_ip_address   text
owner_account_id     text             accounts
visibility           text             ─────────────────────
status               text             api_key_hash (PK) text
last_accessed_at     timestamp        account_id        text
                                      account_name      text
click_counts_by_day                   role, status      text
─────────────────────────────         created_at        timestamp
short_code (PK)  text
day (CK)         text    ← 'ALL_TIME' row + one row per UTC day
clicks           counter
```

Keyspace `url_shortener`, SimpleStrategy RF=1 (dev). Schema applied by the
`cassandra-init` compose service from `src/main/resources/schema.cql`.

## Multi-Tenancy & Click Analytics

- **API-key auth**: `ApiKeyAuthInterceptor` resolves `X-API-Key` → account via a
  single PK read (the SHA-256 key hash *is* the partition key). Principals are
  attached to the request; the rate limiter keys on `account:{id}` when present.
- **RBAC**: `LinkAccessPolicy` centralizes rules — owner or ADMIN may manage;
  PUBLIC metadata is world-readable, PRIVATE requires owner/ADMIN. Redirects are
  always public.
- **Click pipeline**: redirects buffer counters in Redis (total, UTC daily
  bucket, last-accessed) and SADD the code to a pending set; a scheduled flusher
  SPOPs codes, GETDELs values, and applies them to Cassandra counter rows with
  compensation on failure. See docs/scaling-and-failure-modes.md.

## Known Trade-offs

- Cleanup scans the full table (`findAll`) — fine at dev scale; production would use
  time-bucketed tables or Cassandra TTLs.
- Alias reservation is check-then-insert; two concurrent identical alias requests can race.
  Generated codes cannot collide across instances (batched counter ranges are disjoint).
- Same-long-URL dedup has a small concurrent-create race (both insert; reverse index converges).
- Click analytics is eventually consistent: stats lag by up to one flush interval,
  and clicks during a simultaneous Redis+Cassandra outage are lost.
- `resilience4j-spring-boot3` 2.2.0 targets Boot 3; upgrade to a Boot-4-native release when
  available. All resilience4j usage is annotation-based and isolated in three classes.
