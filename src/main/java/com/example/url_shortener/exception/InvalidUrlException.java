package com.example.url_shortener.exception;

public class InvalidUrlException extends RuntimeException {

    public InvalidUrlException(String rejectedLongUrl) {
        super("The provided value is not a valid http(s) URL: [" + rejectedLongUrl + "]");
    }
}
