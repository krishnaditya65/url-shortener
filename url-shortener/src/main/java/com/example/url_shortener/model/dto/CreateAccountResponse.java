package com.example.url_shortener.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Returned exactly once at account creation; the raw API key is never stored
 * or returned again (only its SHA-256 hash is persisted).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateAccountResponse {

    private String accountId;

    private String accountName;

    private String role;

    private String apiKey;

    private Instant createdAt;
}
