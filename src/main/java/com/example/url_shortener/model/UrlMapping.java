package com.example.url_shortener.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("url_mappings")
public class UrlMapping {

    @PrimaryKey
    private String shortCode;

    private String longUrl;

    private String customAlias;

    private Instant createdAt;

    private Instant expiresAt;

    private String creatorIpAddress;

    private String ownerAccountId;

    private LinkVisibility visibility;

    private UrlMappingStatus status;

    private Instant lastAccessedAt;

    public boolean isExpiredAt(Instant momentInTime) {
        return expiresAt != null && expiresAt.isBefore(momentInTime);
    }
}
