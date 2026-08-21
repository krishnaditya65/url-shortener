package com.example.url_shortener.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkCreateUrlsRequest {

    @Valid
    @NotEmpty(message = "items must not be empty")
    private List<CreateUrlRequest> items;
}
