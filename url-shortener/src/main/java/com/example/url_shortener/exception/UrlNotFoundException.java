package com.example.url_shortener.exception;

public class UrlNotFoundException extends RuntimeException {

    public UrlNotFoundException(String shortCode) {
        super("No active URL mapping exists for short code [" + shortCode + "]");
    }
}
