#!/bin/bash
# Waits until Cassandra accepts CQL connections, then applies the schema.
# Runs as a dedicated docker-compose service; exits 0 once the schema exists.

set -e

CASSANDRA_HOST="${CASSANDRA_HOST:-cassandra}"
CASSANDRA_PORT="${CASSANDRA_PORT:-9042}"
MAX_RETRIES="${CASSANDRA_INIT_MAX_RETRIES:-30}"

echo "Waiting for Cassandra at ${CASSANDRA_HOST}:${CASSANDRA_PORT}..."

for attempt in $(seq 1 "$MAX_RETRIES"); do
    if cqlsh "$CASSANDRA_HOST" "$CASSANDRA_PORT" -e "SELECT cluster_name FROM system.local" > /dev/null 2>&1; then
        echo "Cassandra is ready after ${attempt} attempt(s); applying schema..."
        cqlsh "$CASSANDRA_HOST" "$CASSANDRA_PORT" -f /schema.cql
        echo "Schema applied successfully."
        exit 0
    fi
    echo "Attempt ${attempt}/${MAX_RETRIES}: Cassandra not ready yet; retrying in 5s..."
    sleep 5
done

echo "Cassandra did not become ready after ${MAX_RETRIES} attempts." >&2
exit 1
