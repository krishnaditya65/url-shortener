package com.example.url_shortener.repository;

import com.example.url_shortener.model.UrlMapping;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface UrlMappingRepository extends CassandraRepository<UrlMapping, String> {

    @Query("UPDATE url_mappings SET last_accessed_at = :lastAccessedAt WHERE short_code = :shortCode")
    void updateLastAccessedAt(@Param("shortCode") String shortCode,
                              @Param("lastAccessedAt") Instant lastAccessedAt);
}
