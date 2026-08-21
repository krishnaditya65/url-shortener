package com.example.url_shortener.repository;

import com.example.url_shortener.model.ClickCountByDay;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClickCountByDayRepository extends CassandraRepository<ClickCountByDay, String> {

    @Query("UPDATE click_counts_by_day SET clicks = clicks + :delta " +
           "WHERE short_code = :shortCode AND day = :dayBucket")
    void incrementClicks(@Param("shortCode") String shortCode,
                         @Param("dayBucket") String dayBucket,
                         @Param("delta") long delta);

    List<ClickCountByDay> findByShortCode(String shortCode);

    Optional<ClickCountByDay> findByShortCodeAndDayBucket(String shortCode, String dayBucket);

    @Query("DELETE FROM click_counts_by_day WHERE short_code = :shortCode")
    void deleteAllClickCountsForShortCode(@Param("shortCode") String shortCode);
}
