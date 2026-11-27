package com.shrinkr.util;

import com.shrinkr.exception.InvalidUrlException;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

public final class UrlUtils {

    private static final int MAX_URL_LENGTH = 2048;

    private UrlUtils() {
    }

    public static String normalizeHttpUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("Please enter a URL.");
        }

        String value = rawUrl.trim();

        if (value.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException("The URL is too long. Keep it under 2048 characters.");
        }

        if (value.chars().anyMatch(Character::isWhitespace)) {
            throw new InvalidUrlException("The URL cannot contain spaces. Please check the address and try again.");
        }

        if (!value.contains("://")) {
            value = "https://" + value;
        }

        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException exception) {
            throw new InvalidUrlException("That doesn't look like a valid URL. Please check it and try again.");
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new InvalidUrlException("Only http:// and https:// links can be shortened.");
        }

        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new InvalidUrlException("That URL is missing a website address. Please check it and try again.");
        }

        if (value.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException("The URL is too long. Keep it under 2048 characters.");
        }

        return value;
    }

    public static boolean isSafeHttpUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }

        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            return (scheme.equals("http") || scheme.equals("https"))
                    && uri.getHost() != null
                    && !uri.getHost().isBlank();
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
