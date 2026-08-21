package com.example.url_shortener.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkCreateUrlsResponse {

    private List<BulkCreateUrlItemResult> results;

    private int createdCount;

    private int duplicateCount;

    private int failedCount;
}
