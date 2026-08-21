# Scaling & Failure Modes

How the system behaves under load, and what happens when parts of it fail.

## Redirect path (hot path)

```
browser → GET /{code}
  → Redis GET cache (≈1 RTT, ~sub-ms)
    → hit:  status/expiry checks in memory → 302 + buffered click INCRs
    → miss: Cassandra PK read → write-through cache → 302
```

- No locks, no coordination. Scales horizontally: add app instances behind a
  load balancer; all shared state lives in Redis/Cassandra.
- Cache stampede on one hot code is bounded: at most one Cassandra read per
  instance per cache TTL (2h). A mutex/singleflight is a future refinement.
- Click recording adds three Redis ops + one SADD per redirect and is
  fire-and-forget with a dedicated circuit breaker (`redisClickBuffer`).

## Click analytics pipeline

Redirects never touch Cassandra for analytics. Per click:

1. `INCR url_shortener:click_total:{code}`
2. `INCR url_shortener:click_daily:{code}:{yyyy-MM-dd}` (TTL 48h)
3. `SET url_shortener:last_accessed:{code}` (TTL 7d)
4. `SADD url_shortener:pending_click_codes {code}`

A scheduled flusher (every 15s) drains up to 500 codes per pass:

- `SPOP` is atomic → concurrent app instances never flush the same code.
- `GETDEL` atomically claims buffered values → no double counting.
- Both today's and yesterday's UTC buckets are drained → midnight rollover safe.
- On Cassandra failure the code is re-added to the pending set (compensation).

Throughput math: 500 codes/flush × 4 flushes/min ≈ 2,000 distinct codes/min can
be persisted per instance; each code may carry unbounded clicks. Raise
`max-codes-per-flush` or shorten `flush-interval` to drain faster.

Memory bounds: pending set ≤ number of active codes; daily keys expire after
48h; totals are drained every flush.

## Failure modes

| Failure | Behavior | Data impact |
|---|---|---|
| Redis down, redirect | cache fallback → Cassandra read; clicks skipped silently | clicks during outage lost |
| Redis down, create | counter circuit opens → `503` | ID generation hard-depends on Redis (by design: gap-free-ish batching) |
| Redis down, rate limit | fail-open (allow) | abuse risk window |
| Cassandra down, redirect | cache serves until TTL expiry, then `503` | stale reads bounded by TTL |
| Cassandra down, click flush | compensation re-buffers into Redis | retried next flush; lost only if Redis also fails |
| Flush crashes mid-code | values were GETDEL'd before write | worst case: one code's buffered delta lost |
| Duplicate dedup race (same long URL twice concurrently) | both may create; last write wins on reverse index | acceptable; documented trade-off |
| Alias check-then-insert race | two writers could take one alias | accepted trade-off (LWT would close it) |
| Clock skew between instances | daily buckets computed per-instance UTC date | ±minutes of bucket drift around midnight |

## Multi-tenancy & security notes

- API keys stored as SHA-256 hashes; auth = single PK read (hash is the
  partition key), so authentication cost is constant regardless of tenant count.
- Rate limiting keys on `account:{id}` when authenticated — one noisy key
  cannot be spread across rotating IPs. Unauthenticated traffic is limited
  per-IP.
- PRIVATE links gate stats/preview/QR/management; redirects stay public by
  design (a shared short link must keep working).
- Bootstrap admin key must be overridden via `BOOTSTRAP_ADMIN_API_KEY` outside dev.

## Capacity knobs

| Property | Effect |
|---|---|
| `app.click-analytics.flush-interval` | lower = fresher stats, more Cassandra writes |
| `app.click-analytics.max-codes-per-flush` | higher = deeper drains per pass |
| `app.caching.url-mapping-time-to-live` | higher = fewer DB reads, staler edits (evicted on edit/delete) |
| `app.rate-limiting.max-requests-per-minute-per-client-ip` | applies per account or IP |
| `app.url-management.max-bulk-items` | bounds bulk request cost |

## Known trade-offs

- Counter tables cannot be deleted row-by-row cheaply; link deletion issues one
  partition-level DELETE (cheap) but historical rows written before deletion of
  a *recreated* alias start from zero.
- Stats lag real time by up to one flush interval.
- No LWT/serial reads: management operations use read-modify-write.
