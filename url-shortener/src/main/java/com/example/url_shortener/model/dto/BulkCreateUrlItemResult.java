package com.example.url_shortener.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Per-item outcome inside a bulk creation request. Items are isolated: one
 * invalid or conflicting item never fails the rest of the batch.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkCreateUrlItemResult {

    public static final String OUTCOME_CREATED = "CREATED";
    public static final String OUTCOME_DUPLICATE = "DUPLICATE";
    public static final String OUTCOME_FAILED = "FAILED";

    private String requestedLongUrl;

    private String outcome;

    private String shortCode;

    private String shortUrl;

    private String errorMessage;
}
