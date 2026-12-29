package com.shrinkr.dto;

import com.shrinkr.entity.UrlMapping;

import java.time.LocalDateTime;

public record UrlResponse(
        Long id,
        String originalUrl,
        String shortCode,
        String shortUrl,
        long clickCount,
        LocalDateTime createdAt
) {

    public static UrlResponse from(UrlMapping mapping, String baseUrl) {
        return new UrlResponse(
                mapping.getId(),
                mapping.getOriginalUrl(),
                mapping.getShortCode(),
                baseUrl + "/" + mapping.getShortCode(),
                mapping.getClickCount(),
                mapping.getCreatedAt()
        );
    }
}
