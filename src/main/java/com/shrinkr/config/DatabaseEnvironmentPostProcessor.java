package com.shrinkr.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String rawUrl = firstNonBlank(environment, "DB_URL", "DATABASE_URL", "MYSQL_URL");
        String host = firstNonBlank(environment, "DB_HOST", "MYSQL_HOST");
        if (rawUrl == null && host == null) {
            rawUrl = firstNonBlank(environment, "SPRING_DATASOURCE_URL");
        }
        if (rawUrl == null && host == null) {
            return;
        }

        String jdbcUrl;
        String urlUsername = null;
        String urlPassword = null;
        List<String> queryParams = new ArrayList<>();
        boolean localDatabase;

        if (rawUrl != null) {
            String trimmed = rawUrl.trim();
            if (!trimmed.startsWith("mysql://") && !trimmed.startsWith("jdbc:mysql://")) {
                return;
            }

            String remainder = trimmed.startsWith("jdbc:")
                    ? trimmed.substring("jdbc:mysql://".length())
                    : trimmed.substring("mysql://".length());
            int queryStart = remainder.indexOf('?');
            String query = queryStart >= 0 ? remainder.substring(queryStart + 1) : null;
            String authorityAndPath = queryStart >= 0 ? remainder.substring(0, queryStart) : remainder;

            int atIndex = authorityAndPath.lastIndexOf('@');
            int slash = authorityAndPath.indexOf('/', atIndex >= 0 ? atIndex : 0);
            String authority = slash >= 0 ? authorityAndPath.substring(0, slash) : authorityAndPath;
            String path = slash >= 0 ? authorityAndPath.substring(slash) : "";
            if (path.isEmpty() || path.equals("/")) {
                path = "/" + defaultIfBlank(firstNonBlank(environment, "DB_NAME", "MYSQL_DATABASE"), "shrinkr");
            }

            if (authority.contains("@")) {
                int separator = authority.lastIndexOf('@');
                String userInfo = authority.substring(0, separator);
                int colon = userInfo.indexOf(':');
                urlUsername = decode(colon >= 0 ? userInfo.substring(0, colon) : userInfo);
                if (colon >= 0) {
                    urlPassword = decode(userInfo.substring(colon + 1));
                }
                authority = authority.substring(separator + 1);
            }

            int portSeparator = authority.lastIndexOf(':');
            String hostOnly = portSeparator >= 0 ? authority.substring(0, portSeparator) : authority;
            localDatabase = isLocalHost(hostOnly);
            String hostPart = authority.isEmpty() ? "localhost:3306"
                    : (portSeparator < 0 ? authority + ":3306" : authority);

            jdbcUrl = "jdbc:mysql://" + hostPart + path;
            applyQueryParams(queryParams, query, localDatabase);
        } else {
            String port = defaultIfBlank(firstNonBlank(environment, "DB_PORT", "MYSQL_PORT"), "3306");
            String database = defaultIfBlank(firstNonBlank(environment, "DB_NAME", "MYSQL_DATABASE"), "shrinkr");
            localDatabase = isLocalHost(host);
            jdbcUrl = "jdbc:mysql://" + host + ":" + port + "/" + database;
            applyQueryParams(queryParams, null, localDatabase);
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

    private static void applyQueryParams(List<String> queryParams, String query, boolean localDatabase) {
        String sslMode = localDatabase ? "DISABLED" : "REQUIRED";
        boolean explicitSsl = false;

        if (query != null && !query.isBlank()) {
            for (String param : query.split("&")) {
                if (param.isBlank()) {
                    continue;
                }
                int separator = param.indexOf('=');
                String key = (separator >= 0 ? param.substring(0, separator) : param).toLowerCase(Locale.ROOT);
                String value = separator >= 0 ? param.substring(separator + 1) : "";

                if (key.equals("ssl-mode") || key.equals("sslmode")) {
                    sslMode = normalizeSslMode(value);
                    explicitSsl = true;
                    continue;
                }
                if (key.equals("usessl") || key.equals("requiressl")) {
                    boolean enabled = value.equalsIgnoreCase("true") || value.equalsIgnoreCase("yes") || value.equals("1");
                    sslMode = enabled ? "REQUIRED" : "DISABLED";
                    explicitSsl = true;
                    continue;
                }
                queryParams.add(param);
            }
        }

        queryParams.removeIf(param -> {
            int separator = param.indexOf('=');
            String key = (separator >= 0 ? param.substring(0, separator) : param).toLowerCase(Locale.ROOT);
            return key.equals("usessl") || key.equals("requiressl") || key.equals("sslmode")
                    || key.equals("ssl-mode") || key.equals("createdatabaseifnotexist");
        });

        if (!explicitSsl && localDatabase) {
            queryParams.removeIf(param -> param.toLowerCase(Locale.ROOT).startsWith("createdatabaseifnotexist="));
            queryParams.add("createDatabaseIfNotExist=true");
        }

        queryParams.add("sslMode=" + sslMode);
        addParamIfMissing(queryParams, "connectTimeout=10000");
        addParamIfMissing(queryParams, "socketTimeout=30000");
        addParamIfMissing(queryParams, "allowPublicKeyRetrieval=true");
        addParamIfMissing(queryParams, "serverTimezone=UTC");
        addParamIfMissing(queryParams, "characterEncoding=UTF-8");
    }

    private static String normalizeSslMode(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.equals("REQUIRE")) {
            return "REQUIRED";
        }
        if (normalized.equals("NONE") || normalized.equals("FALSE") || normalized.equals("0")) {
            return "DISABLED";
        }
        if (normalized.equals("TRUE") || normalized.equals("YES") || normalized.equals("1")) {
            return "REQUIRED";
        }
        if (normalized.equals("DISABLED") || normalized.equals("PREFERRED")
                || normalized.equals("REQUIRED") || normalized.equals("VERIFY_CA")
                || normalized.equals("VERIFY_IDENTITY")) {
            return normalized;
        }
        return "REQUIRED";
    }

    private static void addParamIfMissing(List<String> params, String param) {
        String key = param.substring(0, param.indexOf('=')).toLowerCase(Locale.ROOT);
        boolean present = params.stream().anyMatch(existing -> {
            int separator = existing.indexOf('=');
            String existingKey = (separator >= 0 ? existing.substring(0, separator) : existing).toLowerCase(Locale.ROOT);
            return existingKey.equals(key);
        });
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
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            return value;
        }
    }

    private static boolean isLocalHost(String host) {
        String normalized = host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("localhost") || normalized.equals("127.0.0.1") || normalized.equals("::1");
    }
}
