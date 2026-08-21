# Verification Checklist

Prereq: `docker compose down -v && docker compose up --build` completed and all
services healthy (fresh volume required for the new schema).

```bash
BASE=http://localhost:8080
ADMIN='dev-admin-key-change-me'   # or $BOOTSTRAP_ADMIN_API_KEY
```

1. **Health**
   ```bash
   curl -s $BASE/actuator/health | jq .
   ```
   Expect overall `UP` with both custom connectivity indicators `UP`.

2. **Auth is enforced**
   ```bash
   curl -si -X POST $BASE/api/urls -H 'Content-Type: application/json' \
     -d '{"longUrl":"https://example.com/a"}'
   # 401 missing key
   curl -si $BASE/api/accounts/me -H 'X-API-Key: wrong-key'
   # 401 invalid key
   curl -s $BASE/api/accounts/me -H "X-API-Key: $ADMIN"
   # 200 with accountId/accountName/role=ADMIN
   ```

3. **Create a user account**
   ```bash
   USER_KEY=$(curl -s -X POST $BASE/api/accounts -H "X-API-Key: $ADMIN" \
     -H 'Content-Type: application/json' \
     -d '{"accountName":"tester"}' | jq -r .apiKey)
   echo $USER_KEY    # shown ONCE; sk_...
   ```
   Role escalation guard: repeat with `"role":"ADMIN"` using `$USER_KEY` → 403.

4. **Create / redirect / dedup**
   ```bash
   curl -si -X POST $BASE/api/urls -H "X-API-Key: $USER_KEY" \
     -H 'Content-Type: application/json' \
     -d '{"longUrl":"https://example.com/articles/distributed-systems"}'
   # 201 + Location header
   curl -si $BASE/<shortCode>          # 302 to target
   # repeat create → same shortCode (dedup)
   ```

5. **Click analytics**
   ```bash
   for i in $(seq 1 5); do curl -s -o /dev/null $BASE/<shortCode>; done
   sleep 20                            # flush interval is 15s
   curl -s $BASE/api/urls/<shortCode>/stats -H "X-API-Key: $USER_KEY" | jq .
   ```
   Expect `totalClicks >= 5`, non-empty `dailyClickCounts`, `lastAccessedAt` set.

6. **Edit / disable / delete**
   ```bash
   curl -s -X PATCH $BASE/api/urls/<code> -H "X-API-Key: $USER_KEY" \
     -H 'Content-Type: application/json' -d '{"status":"DISABLED"}'
   curl -si $BASE/<code>               # 410 Gone
   curl -s -X PATCH ... -d '{"status":"ACTIVE"}'
   curl -si $BASE/<code>               # 302 again
   curl -si -X DELETE $BASE/api/urls/<code> -H "X-API-Key: $USER_KEY"
   curl -si $BASE/<code>               # 404
   ```

7. **Ownership**
   ```bash
   # as ADMIN, create another user, have them try to patch tester's link → 403
   ```

8. **Private links & preview**
   ```bash
   curl -s -X POST $BASE/api/urls -H "X-API-Key: $USER_KEY" \
     -H 'Content-Type: application/json' \
     -d '{"longUrl":"https://example.com/secret","visibility":"PRIVATE"}'
   curl -si $BASE/<privateCode>/preview                 # 401 (needs key)
   curl -s $BASE/<privateCode>/preview -H "X-API-Key: $USER_KEY"   # 200
   curl -s $BASE/<privateCode>/stats -H "X-API-Key: $OTHER_USER"   # 403
   curl -si $BASE/<privateCode>                         # 302 — redirects stay public
   ```

9. **Bulk create**
   ```bash
   curl -s -X POST $BASE/api/urls/bulk -H "X-API-Key: $USER_KEY" \
     -H 'Content-Type: application/json' \
     -d '{"items":[{"longUrl":"https://a.example/1"},{"longUrl":"bad"},{"longUrl":"https://a.example/1"}]}'
   ```
   Expect outcomes `CREATED`, `FAILED`, `DUPLICATE` and matching counts.
   51+ items → 400.

10. **QR code**
    ```bash
    curl -s "$BASE/api/urls/<code>/qr?size=128" -H "X-API-Key: $USER_KEY" \
      -o qr.png && file qr.png    # PNG image data, 128x128
    ```

11. **Rate limiting** — ~70 rapid `/api/**` calls with one key → mix of 2xx then
    `429` + `Retry-After: 60`. Redirects are never limited.

12. **Validation errors** — bad scheme → 400; unknown code → 404;
    past `expiresAt` → 400; taken alias → 409.

13. **Metrics & tracing**
    ```bash
    curl -s $BASE/actuator/prometheus | grep url_shortener
    curl -si -H 'X-Correlation-ID: test-123' ... | grep -i x-correlation-id
    ```

14. **Graceful degradation (optional)**
    ```bash
    docker compose stop redis
    curl -si $BASE/<known-code>     # still 302 via Cassandra fallback
    curl -si -X POST $BASE/api/urls -H "X-API-Key: $USER_KEY" ...  # 503 eventually
    docker compose start redis
    ```
