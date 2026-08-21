package com.example.url_shortener.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateAccountRequest {

    @NotBlank(message = "accountName must not be blank")
    private String accountName;

    /** Optional; defaults to USER. Only ADMIN callers may create ADMIN accounts. */
    private String role;
}
