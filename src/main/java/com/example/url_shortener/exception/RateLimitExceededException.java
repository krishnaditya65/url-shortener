package com.example.url_shortener.exception;

import lombok.Getter;

@Getter
public class RateLimitExceededException extends RuntimeException {

    private final String clientIpAddress;

    private final int maxRequestsPerMinuteAllowed;

    public RateLimitExceededException(String clientIpAddress, int maxRequestsPerMinuteAllowed) {
        super("Rate limit exceeded for client IP [" + clientIpAddress + "]: more than "
                + maxRequestsPerMinuteAllowed + " requests within 60 seconds");
        this.clientIpAddress = clientIpAddress;
        this.maxRequestsPerMinuteAllowed = maxRequestsPerMinuteAllowed;
    }
}
