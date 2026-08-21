# Deployment

## Topology (docker-compose.yml)

| Service | Image | Purpose | Memory cap |
|---|---|---|---|
| `cassandra` | `cassandra:5.0` | primary store, port 9042 | 900m |
| `cassandra-init` | `cassandra:5.0` | waits for readiness, applies `schema.cql`, exits | 256m |
| `redis` | `redis:7-alpine` | counter, cache, rate-limit windows, cleanup lock, port 6379 | 128m |
| `url-shortener-app` | built from `Dockerfile` | the service, port 8080 | 512m |

Startup ordering is enforced: app waits for `cassandra-init` to complete
successfully and for Redis to pass its healthcheck.

## Dockerfile

Multi-stage:
1. `maven:3.9-eclipse-temurin-21` — dependency prefetch (`dependency:go-offline`),
   then package (tests skipped).
2. `eclipse-temurin:21-jre` — runtime image containing only the boot jar.

## Run

```bash
cd projects/url-shortener/url-shortener
docker compose up --build
```

First start takes a while (Cassandra init + Maven build inside Docker).

Run only infra and the app on bare metal:

```bash
docker compose up -d cassandra redis cassandra-init
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

## Stop / reset

```bash
docker compose down            # keep data volumes (none configured by default)
docker compose down -v         # also remove Cassandra data
```

## Production notes

- Switch keyspace replication to `NetworkTopologyStrategy`, RF ≥ 3.
- Run ≥2 app replicas; batching counter + Redis-based limiter/lock already assume it.
- Terminate TLS at a proxy and forward `X-Forwarded-For` so rate limiting sees real IPs.
- Replace full-table cleanup scan with time-bucketed expiry tables or Cassandra TTLs.
