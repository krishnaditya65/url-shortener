package com.example.url_shortener.exception;

public class AliasAlreadyExistsException extends RuntimeException {

    public AliasAlreadyExistsException(String requestedCustomAlias) {
        super("The custom alias [" + requestedCustomAlias + "] is already taken");
    }
}
