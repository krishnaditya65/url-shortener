package com.example.url_shortener.model.dto;

import com.example.url_shortener.model.LinkVisibility;
import com.example.url_shortener.model.UrlMappingStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Partial update of an existing short link. Every field is optional; only the
 * fields that are non-null are applied.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PatchUrlRequest {

    private String longUrl;

    private Instant expiresAt;

    private LinkVisibility visibility;

    private UrlMappingStatus status;
}
