package com.example.url_shortener.model;

import java.time.Instant;

/**
 * Flat, JSON-friendly projection of {@link UrlMapping} used as the Redis cache entry format.
 * Epoch-millis timestamps keep the payload independent of any specific JSON time-module setup.
 */
public record UrlMappingCacheEntry(
        String longUrl,
        String customAlias,
        long createdAtEpochMillis,
        Long expiresAtEpochMillis,
        String creatorIpAddress,
        String ownerAccountId,
        String visibility,
        String status) {

    public static UrlMappingCacheEntry fromUrlMapping(UrlMapping urlMapping) {
        return new UrlMappingCacheEntry(
                urlMapping.getLongUrl(),
                urlMapping.getCustomAlias(),
                urlMapping.getCreatedAt().toEpochMilli(),
                urlMapping.getExpiresAt() == null ? null : urlMapping.getExpiresAt().toEpochMilli(),
                urlMapping.getCreatorIpAddress(),
                urlMapping.getOwnerAccountId(),
                urlMapping.getVisibility() == null ? null : urlMapping.getVisibility().name(),
                urlMapping.getStatus() == null ? null : urlMapping.getStatus().name());
    }

    public UrlMapping toUrlMapping(String shortCode) {
        return UrlMapping.builder()
                .shortCode(shortCode)
                .longUrl(longUrl)
                .customAlias(customAlias)
                .createdAt(Instant.ofEpochMilli(createdAtEpochMillis))
                .expiresAt(expiresAtEpochMillis == null ? null : Instant.ofEpochMilli(expiresAtEpochMillis))
                .creatorIpAddress(creatorIpAddress)
                .ownerAccountId(ownerAccountId)
                .visibility(visibility == null ? null : LinkVisibility.valueOf(visibility))
                .status(status == null ? null : UrlMappingStatus.valueOf(status))
                .build();
    }
}
