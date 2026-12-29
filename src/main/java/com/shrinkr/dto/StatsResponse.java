package com.shrinkr.dto;

public record StatsResponse(
        long totalLinks,
        long totalClicks,
        long linksThisMonth,
        long activeLinks
) {
}
