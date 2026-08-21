package com.example.url_shortener.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UrlValidatorTest {

    @Test
    void acceptsWellFormedHttpAndHttpsUrls() {
        assertTrue(UrlValidator.isValidLongUrl("https://example.com/articles/distributed-systems"));
        assertTrue(UrlValidator.isValidLongUrl("http://example.com"));
        assertTrue(UrlValidator.isValidLongUrl("HTTPS://EXAMPLE.COM/PATH"));
    }

    @Test
    void rejectsNonHttpSchemesAndMalformedUrls() {
        assertFalse(UrlValidator.isValidLongUrl("ftp://example.com/file"));
        assertFalse(UrlValidator.isValidLongUrl("javascript:alert(1)"));
        assertFalse(UrlValidator.isValidLongUrl("https://"));
        assertFalse(UrlValidator.isValidLongUrl("not a url at all"));
        assertFalse(UrlValidator.isValidLongUrl(""));
        assertFalse(UrlValidator.isValidLongUrl(null));
    }

    @Test
    void customAliasMustMatchLengthAndCharacterRules() {
        assertTrue(UrlValidator.isValidCustomAlias("my-docs_2024"));
        assertTrue(UrlValidator.isValidCustomAlias("abcd"));
        assertFalse(UrlValidator.isValidCustomAlias("abc"));
        assertFalse(UrlValidator.isValidCustomAlias("this-alias-is-far-too-long-to-be-accepted-by-rules"));
        assertFalse(UrlValidator.isValidCustomAlias("has spaces"));
        assertFalse(UrlValidator.isValidCustomAlias(null));
    }

    @Test
    void reservedShortCodesAreCaseInsensitive() {
        assertTrue(UrlValidator.isReservedShortCode("api"));
        assertTrue(UrlValidator.isReservedShortCode("API"));
        assertTrue(UrlValidator.isReservedShortCode("Actuator"));
        assertFalse(UrlValidator.isReservedShortCode("apiculture"));
    }

    @Test
    void base62RoundTripPreservesValues() {
        long[] sampleValues = {0L, 1L, 61L, 62L, 4095L, 4096L, 123456789L, Long.MAX_VALUE};
        for (long sampleValue : sampleValues) {
            String encoded = Base62Encoder.encode(sampleValue);
            assertEquals(sampleValue, Base62Encoder.decode(encoded),
                    "round trip failed for " + sampleValue);
        }
    }

    @Test
    void decodeRejectsInvalidCharacters() {
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.decode("invalid*char"));
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.encode(-1L));
    }

    @Test
    void paddingProducesFixedLengthCodes() {
        String padded = Base62Encoder.padToLength(Base62Encoder.encode(1L), 6);
        assertEquals(6, padded.length());
        assertEquals(1L, Base62Encoder.decode(padded));
    }
}
