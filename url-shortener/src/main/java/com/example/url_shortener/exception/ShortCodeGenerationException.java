package com.example.url_shortener.exception;

public class ShortCodeGenerationException extends RuntimeException {

    public ShortCodeGenerationException(String message, Throwable rootCause) {
        super(message, rootCause);
    }
}
