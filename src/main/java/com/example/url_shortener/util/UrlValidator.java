package com.example.url_shortener.util;

import java.net.URI;
import java.util.Set;

public final class UrlValidator {

    private static final Set<String> ALLOWED_URL_SCHEMES = Set.of("http", "https");

    private static final String CUSTOM_ALIAS_PATTERN = "^[a-zA-Z0-9_-]{4,30}$";

    private static final Set<String> RESERVED_SHORT_CODES = Set.of(
            "api", "actuator", "health", "metrics", "docs", "admin", "login", "logout", "static", "assets");

    private UrlValidator() {
    }

    public static boolean isValidLongUrl(String candidateUrl) {
        if (candidateUrl == null || candidateUrl.isBlank()) {
            return false;
        }
        try {
            URI parsedUri = URI.create(candidateUrl.trim());
            String scheme = parsedUri.getScheme();
            return scheme != null
                    && ALLOWED_URL_SCHEMES.contains(scheme.toLowerCase())
                    && parsedUri.getHost() != null
                    && !parsedUri.getHost().isBlank();
        } catch (IllegalArgumentException malformedUri) {
            return false;
        }
    }

    public static boolean isValidCustomAlias(String candidateAlias) {
        return candidateAlias != null && candidateAlias.matches(CUSTOM_ALIAS_PATTERN);
    }

    public static boolean isReservedShortCode(String candidateShortCode) {
        return RESERVED_SHORT_CODES.contains(candidateShortCode.toLowerCase());
    }
}
