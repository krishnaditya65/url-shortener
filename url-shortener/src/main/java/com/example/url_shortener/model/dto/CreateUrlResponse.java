package com.example.url_shortener.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateUrlResponse {

    private String shortCode;

    private String shortUrl;

    private String longUrl;

    private Instant createdAt;

    private Instant expiresAt;
}
