package com.example.url_shortener.exception;

public class MissingApiKeyException extends RuntimeException {

    public MissingApiKeyException() {
        super("This endpoint requires an API key; supply it in the X-API-Key header");
    }
}
