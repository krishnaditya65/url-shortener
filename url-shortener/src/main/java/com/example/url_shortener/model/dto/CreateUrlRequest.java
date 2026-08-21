package com.example.url_shortener.model.dto;

import com.example.url_shortener.model.LinkVisibility;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateUrlRequest {

    @NotBlank(message = "longUrl must not be blank")
    private String longUrl;

    private String customAlias;

    private Instant expiresAt;

    private LinkVisibility visibility;
}
