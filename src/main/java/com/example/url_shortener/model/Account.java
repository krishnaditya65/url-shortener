package com.example.url_shortener.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;

/**
 * Tenant account. The SHA-256 hash of the API key is the partition key so that
 * request authentication is a single primary-key read at any cluster size.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("accounts")
public class Account {

    @PrimaryKey
    private String apiKeyHash;

    private String accountId;

    private String accountName;

    private String role;

    private String status;

    private Instant createdAt;
}
