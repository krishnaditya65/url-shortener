package com.example.url_shortener.health;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.ResultSet;
import com.datastax.oss.driver.api.core.cql.Row;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component("cassandraConnectivityHealthIndicator")
public class CassandraHealthIndicator implements HealthIndicator {

    private static final String CONNECTIVITY_PROBE_QUERY = "SELECT release_version FROM system.local";

    private final CqlSession cqlSession;

    @Override
    public Health health() {
        try {
            ResultSet probeResultSet = cqlSession.execute(CONNECTIVITY_PROBE_QUERY);
            Row probeRow = probeResultSet.one();
            String cassandraReleaseVersion = probeRow == null ? "unknown" : probeRow.getString("release_version");
            return Health.up()
                    .withDetail("cassandraReleaseVersion", cassandraReleaseVersion)
                    .build();
        } catch (Exception connectivityProbeFailure) {
            log.warn("Cassandra connectivity probe failed", connectivityProbeFailure);
            return Health.down(connectivityProbeFailure).build();
        }
    }
}
