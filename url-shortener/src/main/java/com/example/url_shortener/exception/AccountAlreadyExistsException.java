package com.example.url_shortener.exception;

public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException(String accountName) {
        super("An account named [" + accountName + "] already exists");
    }
}
