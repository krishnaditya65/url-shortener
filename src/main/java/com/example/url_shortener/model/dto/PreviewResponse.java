package com.example.url_shortener.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Metadata about a short link returned without performing a redirect.
 * For PRIVATE links this payload is only visible to the owner or an admin.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreviewResponse {

    private String shortCode;

    private String shortUrl;

    private String longUrl;

    private String status;

    private Instant createdAt;

    private Instant expiresAt;
}
