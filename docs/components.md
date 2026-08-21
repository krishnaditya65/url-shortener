# Components

Package root: `com.example.url_shortener` under
`src/main/java/com/example/url_shortener/`.

## `controller/` — HTTP edge

**`UrlShortenerController`**
- `POST /api/urls` → validates body (`@Valid`), resolves the authenticated
  account, extracts client IP, delegates to `createShortUrl`, returns `201` + `Location`.
- `POST /api/urls/bulk` → per-item isolated batch creation with outcome report.
- `GET /{shortCode}` → resolves, records one buffered click, returns `302` + `Location`.
- `GET /{shortCode}/preview` → metadata without redirect; PRIVATE links require owner/admin.

**`UrlManagementController`** (`/api/urls/**`)
- `PATCH /{code}` edit/disable, `DELETE /{code}` (204), `GET /{code}/stats`,
  `GET /{code}/qr` (PNG via ZXing, size clamped 64–1024). All ownership-checked.

**`AccountController`** (`/api/accounts`)
- `POST` create account (raw key returned once; only ADMINs may mint ADMINs),
  `GET /me` describe the caller.

## `security/` — API keys & RBAC

- **`ApiKeyAuthInterceptor`** (order 0, `/api/**`) — reads `X-API-Key`, resolves
  via `ApiAuthenticationService`, attaches `AuthenticatedAccount` to the request.
- **`ApiAuthenticationService`** — SHA-256 hash of the presented key is looked up
  directly as the accounts partition key: constant-cost auth at any tenant count.
- **`ApiKeyHasher`** — SHA-256 hex digests; raw keys are never persisted.
- **`AuthenticatedAccount`** — record (accountId, accountName, role) with
  request-attribute accessors.
- **`AccountRole`** — `ADMIN` | `USER`.

## `service/` — core business logic

**`UrlShortenerService`** — orchestrator.
- `createShortUrl`: normalize/validate URL → dedup lookup (reverse index) → alias
  reservation or counter-based code generation → dual-table Cassandra write →
  write-through cache. Stamps `ownerAccountId`, `visibility`, `status=ACTIVE`.
  Wrapped in a Micrometer timer and the `cassandraDatabase` circuit breaker.
- `createShortUrlsInBulk`: caps batch size, then per-item isolation — each item's
  failure is captured as a `FAILED` result, never aborting the batch.
- `resolveActiveUrlMapping`: cache-first read, DB fallback populates cache,
  expired mappings raise `UrlNotFoundException`, disabled mappings raise
  `LinkDisabledException` (410). Timed + circuit-broken.
- `patchUrlMapping` / `deleteUrlMapping`: ownership-checked read-modify-write /
  delete with cache eviction; delete also removes the reverse index and click
  counters (best-effort).
- `buildPreviewForActiveUrlMapping`: same resolution rules, no redirect.

**`ClickAnalyticsService`** — buffered click pipeline (see
docs/scaling-and-failure-modes.md). `recordClick` is fire-and-forget behind the
`redisClickBuffer` breaker; `flushBufferedClicksToDatabase` runs every 15s,
SPOPs pending codes, GETDELs total/daily/last-accessed buffers (today + yesterday
for midnight safety), and increments Cassandra counter rows with compensation on
failure. `buildStatsResponse` reads the ALL_TIME row plus up to 30 daily buckets.

**`AccountManagementService`** — idempotent bootstrap of the ADMIN account from
`BOOTSTRAP_ADMIN_API_KEY`; account creation with one-time raw key disclosure;
role-escalation guard.

**`QrCodeService`** — ZXing QR rendering to PNG bytes, error-correction level Q.

**`LinkAccessPolicy`** — single source of truth for ownership/visibility checks:
manage = owner or ADMIN; metadata view = PUBLIC anyone / PRIVATE owner-or-ADMIN.

**`ShortCodeCounterService`** — distributed counter with batching.
- Fast path: `AtomicLong.incrementAndGet()` against a locally cached range — no locks,
  no network for 999 of every 1000 IDs.
- Slow path: `ReentrantLock` + double-check; one thread calls Redis `INCRBY 1000`,
  resets the local range, others re-enter the fast path.

**`RedisShortCodeCounterClient`** — the only class that touches the counter key.
Isolated so its `@CircuitBreaker(name="redisCounter")` proxy works correctly
(Spring AOP does not intercept self-invocation). Failure raises
`ShortCodeGenerationException` → 503: IDs cannot be minted without Redis.

**`CacheService`** — all Redis cache access in one place.
- JSON payload is a flat record (`model/UrlMappingCacheEntry`) with epoch-millis
  timestamps — deliberately avoids polymorphic typing and Java-time serializer setup.
- TTL = min(configured 2h, time until `expiresAt`).
- Every method has a fallback: reads → empty, writes/evictions → logged no-op.

**`ExpirationCleanupService`** — scheduled hourly pass.
- Redis `SET NX` lock (TTL 10 min) ensures single-instance execution.
- Deletes expired rows from both tables and evicts their cache entries.

## `ratelimit/` — distributed rate limiting

**`RateLimitService`** — sliding window per client IP using a Redis sorted set:
trim members older than 60s (`ZREMRANGEBYSCORE`), add unique member scored by
epoch millis (`ZADD`), count (`ZCARD`). State lives in Redis ⇒ global limit across
instances. Circuit-breaker fallback allows all traffic when Redis is down.

**`RateLimitInterceptor`** — `HandlerInterceptor` on `/api/**`; keys the window on
`account:{id}` when a principal is attached (auth interceptor runs first), else
`ip:{addr}` from `X-Forwarded-For` (first hop) or remote address; throws
`RateLimitExceededException`. Also exposes `extractClientIpAddressFrom` reused by
the controller for attribution.

## `exception/` — error model

| Exception | HTTP |
|---|---|
| `InvalidUrlException` / `BulkLimitExceededException` | 400 |
| `MissingApiKeyException` / `InvalidApiKeyException` | 401 |
| `ForbiddenOperationException` | 403 |
| `UrlNotFoundException` | 404 |
| `AliasAlreadyExistsException` / `AccountAlreadyExistsException` | 409 |
| `LinkDisabledException` | 410 |
| `RateLimitExceededException` | 429 (+`Retry-After: 60`) |
| `ShortCodeGenerationException` | 503 |

**`GlobalExceptionHandler`** additionally maps bean-validation failures → 400,
`CallNotPermittedException` (open circuit) → 503, anything else → 500.
Every response uses the `ErrorResponse` envelope.

## `filter/`, `config/`, `health/`

- **`CorrelationIdFilter`** — `OncePerRequestFilter`, highest precedence; honors incoming
  `X-Correlation-ID`, else mints a UUID; MDC key `correlationId` feeds the log pattern.
- **`WebMvcConfig`** — registers interceptors on `/api/**` in order: auth (0) then
  rate limiting (1), plus the correlation filter.
- **`CassandraConfig`** — enables Cassandra repository scanning.
- **`RedisConfig`** — declares `StringRedisTemplate` used by all Redis components.
- **`Resilience4jConfig`** — subscribes to breaker registry entries at singleton init and
  logs every state transition (WARN) — visibility into open/half-open/closed flips.
- **`CassandraHealthIndicator` / `RedisHealthIndicator`** — probe `system.local` / `PING`;
  built-in equivalents are disabled via `management.health.*.enabled=false`.

## `util/`

- **`Base62Encoder`** — overflow-safe (`Math.multiplyExact/addExact`) encode/decode plus
  zero-padding to the configured code length.
- **`UrlValidator`** — http(s) scheme + host check; alias pattern `^[a-zA-Z0-9_-]{4,30}$`;
  reserved short-code list.
- **`RedisCacheKeys`** — single source of truth for every Redis key/prefix.

## `repository/`, `model/`

Thin `CassandraRepository` interfaces. Entities: `UrlMapping` (PK `short_code`,
now with owner/visibility/status/last-accessed), `UrlByLongUrl` (PK `long_url`),
`Account` (PK = API-key hash), `ClickCountByDay` (compound PK short_code+day,
counter column). `UrlMappingRepository.updateLastAccessedAt` and
`ClickCountByDayRepository.incrementClicks/deleteAllClickCountsForShortCode` are
`@Query` methods. DTOs cover create/bulk/patch/preview/stats/accounts.

## Tests

Infra-free unit tests (`mvn test`): `Base62Encoder` round-trips/padding,
`UrlValidator` scheme/alias/reserved rules, `ApiKeyHasher` determinism.
Integration verification against the compose stack is a manual checklist:
docs/verification.md.
