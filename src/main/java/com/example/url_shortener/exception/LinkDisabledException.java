package com.example.url_shortener.exception;

public class LinkDisabledException extends RuntimeException {

    public LinkDisabledException(String shortCode) {
        super("Short link [" + shortCode + "] has been disabled by its owner");
    }
}
