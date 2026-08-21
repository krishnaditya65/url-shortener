package com.example.url_shortener.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * API keys are stored only as SHA-256 hex digests; the raw key exists solely
 * at creation time and in the caller's configuration.
 */
public final class ApiKeyHasher {

    private ApiKeyHasher() {
    }

    public static String hashApiKey(String rawApiKey) {
        try {
            MessageDigest sha256MessageDigest = MessageDigest.getInstance("SHA-256");
            byte[] digestBytes = sha256MessageDigest.digest(rawApiKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digestBytes);
        } catch (NoSuchAlgorithmException impossibleOnStandardJvmException) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable on this JVM", impossibleOnStandardJvmException);
        }
    }
}
