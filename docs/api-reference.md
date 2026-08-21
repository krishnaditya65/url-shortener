# API Reference

Base URL (local/docker): `http://localhost:8080`

## Authentication

Every `/api/**` endpoint requires an API key in the `X-API-Key` header.
Redirects (`GET /{code}`) and public previews never require a key.

- Keys are issued once via `POST /api/accounts` and shown **only** in that response.
- The server stores only the SHA-256 hash of each key.
- Roles: `USER` (manage own links) and `ADMIN` (manage anything, create admins).
- Rate limits key on the authenticated account when present, else on client IP.

A fresh deployment bootstraps an ADMIN account from
`BOOTSTRAP_ADMIN_API_KEY` (default dev key: `dev-admin-key-change-me` — rotate it).

## Accounts

### Create an account

```
POST /api/accounts
X-API-Key: <admin-or-user-key>
```

```json
{ "accountName": "acme-marketing", "role": "USER" }
```

- `role` is optional (default `USER`). Only ADMIN callers may request `ADMIN`.
- `201 Created` returns the raw `apiKey` exactly once.

### Who am I

```
GET /api/accounts/me   → 200 { accountId, accountName, role }
```

## Create a short URL

```
POST /api/urls
X-API-Key: <key>
Content-Type: application/json
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `longUrl` | string | yes | must be a valid http(s) URL with a host |
| `customAlias` | string | no | 4–30 chars, `[a-zA-Z0-9_-]`, not reserved (`api`, `actuator`, …) |
| `expiresAt` | ISO-8601 instant | no | must be in the future |
| `visibility` | `PUBLIC` \| `PRIVATE` | no | default `PUBLIC`; PRIVATE hides stats/preview/QR from non-owners |

```bash
curl -i -X POST http://localhost:8080/api/urls \
  -H 'Content-Type: application/json' \
  -H 'X-API-Key: sk_...' \
  -d '{"longUrl": "https://example.com/some/very/long/path?q=1"}'
```

`201 Created` with body `{shortCode, shortUrl, longUrl, createdAt, expiresAt}`
and header `Location: <shortUrl>`.

Notes:
- Same long URL again → same short code (idempotent dedup).
- Taken alias → `409 Conflict`.

## Bulk create

```
POST /api/urls/bulk
X-API-Key: <key>
```

```json
{ "items": [ { "longUrl": "https://a.example.com/x" }, { "longUrl": "https://b.example.com/y", "customAlias": "b-y" } ] }
```

- Max 50 items per call (`app.url-management.max-bulk-items`).
- Items are isolated: one failure never aborts the batch. Response is `200 OK`
  with per-item outcomes:

```json
{
  "results": [
    { "requestedLongUrl": "https://a.example.com/x", "outcome": "CREATED", "shortCode": "0000aB", "shortUrl": "http://localhost:8080/0000aB" },
    { "requestedLongUrl": "https://bad", "outcome": "FAILED", "errorMessage": "..." }
  ],
  "createdCount": 1, "duplicateCount": 0, "failedCount": 1
}
```

Outcomes: `CREATED`, `DUPLICATE` (dedup hit), `FAILED`.

## Redirect

```
GET /{shortCode}
```

- `302 Found` with `Location: <original long url>`; records one click (buffered).
- `404 Not Found` — unknown or expired code
- `410 Gone` — link disabled by its owner

## Preview

```
GET /{shortCode}/preview
```

Returns metadata without redirecting:
`{shortCode, shortUrl, longUrl, status, createdAt, expiresAt}`.

- PUBLIC links: readable by anyone.
- PRIVATE links: require the owner's or an admin's `X-API-Key`.

## Manage a link

All require `X-API-Key`; non-owner non-admin callers get `403 Forbidden`.

### Edit / disable

```
PATCH /api/urls/{shortCode}
```

Any subset of:

```json
{ "longUrl": "https://new-target.example.com", "expiresAt": "2027-01-01T00:00:00Z",
  "visibility": "PRIVATE", "status": "DISABLED" }
```

Disabled links answer redirects with `410 Gone`. Re-enable with `"status": "ACTIVE"`.

### Delete

```
DELETE /api/urls/{shortCode}   → 204 No Content
```

Removes the mapping, reverse index, cache entry, and click counters.

### Stats

```
GET /api/urls/{shortCode}/stats
```

```json
{
  "shortCode": "0000aB",
  "longUrl": "https://example.com/x",
  "totalClicks": 12345,
  "createdAt": "...", "lastAccessedAt": "...",
  "dailyClickCounts": [ { "day": "2026-08-21", "clicks": 340 }, ... ]
}
```

Daily buckets are UTC days, newest first, capped at
`app.url-management.stats-history-days` (30). Counters lag real time by at most
one flush interval (15s default) because clicks buffer in Redis.

### QR code

```
GET /api/urls/{shortCode}/qr?size=256   → image/png
```

Encodes the public short URL. `size` clamps to 64–1024 (default 256).
PRIVATE links require owner/admin.

## Errors

All errors share one envelope:

```json
{ "status": 409, "error": "Conflict", "message": "...", "path": "/api/urls", "timestamp": "..." }
```

| Status | Cause |
|---|---|
| 400 | malformed body, invalid long URL, bad alias format, past `expiresAt`, bulk over limit |
| 401 | missing or invalid API key |
| 403 | account does not own the link / role escalation attempt |
| 404 | unknown or expired short code |
| 409 | custom alias already taken or reserved |
| 410 | link disabled by its owner |
| 429 | more than 60 requests/min per account (or IP); includes `Retry-After: 60` |
| 503 | Redis unreachable during ID generation, or an open circuit breaker |

## Operational endpoints

| Endpoint | Purpose |
|---|---|
| `GET /actuator/health` | aggregate health incl. custom Cassandra/Redis indicators |
| `GET /actuator/prometheus` | Micrometer metrics |

Custom metrics:

| Metric | Meaning |
|---|---|
| `url_shortener_url_creation_duration` | timer around create/dedup |
| `url_shortener_url_resolution_duration` | timer around redirect resolution |
| `url_shortener_urls_created_total{outcome}` | creations (`created`) |
| `url_shortener_url_resolution_total{outcome}` | `cache_hit` / `database_hit` / `not_found` |
| `url_shortener_counter_batches_claimed_total` | Redis `INCRBY` batch claims |
| `url_shortener_url_management_total{operation}` | `patch` / `delete` operations |

## Tracing

Send `X-Correlation-ID: <your-id>` to correlate; otherwise a UUID is generated.
It is echoed in the response header and attached to every log line for the request.
