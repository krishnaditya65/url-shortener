package com.example.url_shortener.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;
import org.springframework.data.cassandra.core.mapping.Table;

import java.io.Serializable;

/**
 * Counter row keyed by (short code, day bucket). The reserved {@link #ALL_TIME_BUCKET}
 * row holds the lifetime total; dated rows hold per-day counts for charting.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table("click_counts_by_day")
public class ClickCountByDay implements Serializable {

    public static final String ALL_TIME_BUCKET = "ALL_TIME";

    @PrimaryKeyColumn(name = "short_code")
    private String shortCode;

    @PrimaryKeyColumn(name = "day", ordinal = 1)
    private String dayBucket;

    private Long clicks;
}
