package com.example.url_shortener.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ApiKeyHasherTest {

    @Test
    void hashingIsDeterministicAndHexEncoded() {
        String firstHash = ApiKeyHasher.hashApiKey("sk_some_api_key");
        String secondHash = ApiKeyHasher.hashApiKey("sk_some_api_key");

        assertEquals(firstHash, secondHash);
        assertEquals(64, firstHash.length());
        assertNotEquals("sk_some_api_key", firstHash);
    }

    @Test
    void differentKeysProduceDifferentHashes() {
        assertNotEquals(
                ApiKeyHasher.hashApiKey("sk_key_one"),
                ApiKeyHasher.hashApiKey("sk_key_two"));
    }
}
