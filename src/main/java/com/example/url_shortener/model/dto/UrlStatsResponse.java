package com.example.url_shortener.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UrlStatsResponse {

    private String shortCode;

    private String longUrl;

    private long totalClicks;

    private Instant createdAt;

    private Instant lastAccessedAt;

    private List<DailyClickCount> dailyClickCounts;
}
