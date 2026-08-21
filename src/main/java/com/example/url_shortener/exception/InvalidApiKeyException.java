package com.example.url_shortener.exception;

public class InvalidApiKeyException extends RuntimeException {

    public InvalidApiKeyException() {
        super("The supplied API key is not valid");
    }
}
