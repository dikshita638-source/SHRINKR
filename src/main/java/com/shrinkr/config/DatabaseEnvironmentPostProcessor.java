package com.shrinkr.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String rawUrl = firstNonBlank(environment, "DB_URL", "DATABASE_URL", "SPRING_DATASOURCE_URL");
        String host = firstNonBlank(environment, "DB_HOST", "MYSQL_HOST");
        if (rawUrl == null && host == null) {
            return;
        }

        String jdbcUrl;
        String urlUsername = null;
        String urlPassword = null;
        List<String> queryParams = new ArrayList<>();

        if (rawUrl != null) {
            String trimmed = rawUrl.trim();
            if (!trimmed.startsWith("mysql://") && !trimmed.startsWith("jdbc:mysql://")) {
                return;
            }

            URI uri = URI.create(trimmed.startsWith("jdbc:") ? trimmed.substring(5) : trimmed);
            String authority = uri.getRawAuthority();
            if (authority != null && authority.contains("@")) {
                int separator = authority.lastIndexOf('@');
                String userInfo = authority.substring(0, separator);
                int colon = userInfo.indexOf(':');
                urlUsername = decode(colon >= 0 ? userInfo.substring(0, colon) : userInfo);
                if (colon >= 0) {
                    urlPassword = decode(userInfo.substring(colon + 1));
                }
                authority = authority.substring(separator + 1);
            }

            String hostPart = authority == null || authority.isEmpty() ? "localhost" : authority;
            if (!hostPart.contains(":")) {
                hostPart += ":3306";
            }

            String path = uri.getRawPath();
            if (path == null || path.isEmpty() || path.equals("/")) {
                path = "/" + defaultIfBlank(firstNonBlank(environment, "DB_NAME", "MYSQL_DATABASE"), "shrinkr");
            }

            String query = uri.getRawQuery();
            boolean sslRequested = false;
            if (query != null && !query.isBlank()) {
                for (String param : query.split("&")) {
                    String lower = param.toLowerCase();
                    if (lower.startsWith("ssl-mode=")) {
                        sslRequested = !lower.endsWith("disabled") && !lower.endsWith("preferred");
                        continue;
                    }
                    if (lower.startsWith("sslmode=")) {
                        sslRequested = !lower.endsWith("disabled");
                        if (!sslRequested) {
                            queryParams.add(param);
                        }
                        continue;
                    }
                    queryParams.add(param);
                    if (lower.startsWith("usessl=true") || lower.startsWith("requiressl=true")) {
                        sslRequested = true;
                    }
                }
            }

            jdbcUrl = "jdbc:mysql://" + hostPart + path;
            if (queryParams.isEmpty() && !sslRequested) {
                queryParams.add("createDatabaseIfNotExist=true");
                queryParams.add("useSSL=false");
            }
            if (sslRequested) {
                queryParams.removeIf(param -> {
                    String lower = param.toLowerCase();
                    return lower.startsWith("usessl=") || lower.startsWith("requiressl=") || lower.startsWith("sslmode=");
                });
                queryParams.add("sslMode=REQUIRED");
            }
            addParamIfMissing(queryParams, "connectTimeout=10000");
            addParamIfMissing(queryParams, "socketTimeout=30000");
            addParamIfMissing(queryParams, "allowPublicKeyRetrieval=true");
            addParamIfMissing(queryParams, "serverTimezone=UTC");
        } else {
            String port = defaultIfBlank(firstNonBlank(environment, "DB_PORT", "MYSQL_PORT"), "3306");
            String database = defaultIfBlank(firstNonBlank(environment, "DB_NAME", "MYSQL_DATABASE"), "shrinkr");
            jdbcUrl = "jdbc:mysql://" + host + ":" + port + "/" + database;
            if (isLocalHost(host)) {
                queryParams.add("createDatabaseIfNotExist=true");
                queryParams.add("useSSL=false");
            } else {
                queryParams.add("sslMode=REQUIRED");
            }
            queryParams.add("connectTimeout=10000");
            queryParams.add("socketTimeout=30000");
            queryParams.add("allowPublicKeyRetrieval=true");
            queryParams.add("serverTimezone=UTC");
        }

        String username = firstNonBlank(environment, "DB_USERNAME", "DB_USER", "MYSQL_USER");
        if (username == null) {
            username = urlUsername;
        }
        String password = firstNonBlank(environment, "DB_PASSWORD", "MYSQL_PASSWORD", "DB_PASS");
        if (password == null) {
            password = urlPassword;
        }

        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.datasource.url", jdbcUrl + "?" + String.join("&", queryParams));
        properties.put("spring.datasource.driver-class-name", "com.mysql.cj.jdbc.Driver");
        if (username != null) {
            properties.put("spring.datasource.username", username);
        }
        if (password != null) {
            properties.put("spring.datasource.password", password);
        }
        environment.getPropertySources().addFirst(new MapPropertySource("shrinkrDatabase", properties));
    }

    private static void addParamIfMissing(List<String> params, String param) {
        String key = param.substring(0, param.indexOf('=')).toLowerCase();
        boolean present = params.stream().anyMatch(existing -> existing.toLowerCase().startsWith(key + "="));
        if (!present) {
            params.add(param);
        }
    }

    private static String firstNonBlank(ConfigurableEnvironment environment, String... keys) {
        for (String key : keys) {
            String value = environment.getProperty(key);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static boolean isLocalHost(String host) {
        return host.equals("localhost") || host.equals("127.0.0.1");
    }
}
