package com.shrinkr.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateUrlRequest(

        @NotBlank(message = "Please enter a URL.")
        @Size(max = 2048, message = "The URL is too long. Keep it under 2048 characters.")
        String originalUrl,

        @JsonAlias("customShortCode")
        @Size(max = 30, message = "The custom short code must be 30 characters or fewer.")
        String customCode
) {
}
