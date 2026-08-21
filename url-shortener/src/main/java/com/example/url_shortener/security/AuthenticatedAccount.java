package com.example.url_shortener.security;

import com.example.url_shortener.exception.MissingApiKeyException;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The authenticated caller attached to the current request by
 * {@link ApiKeyAuthInterceptor}.
 */
public record AuthenticatedAccount(String accountId, String accountName, AccountRole role) {

    public static final String REQUEST_ATTRIBUTE_KEY = "authenticatedAccount";

    public boolean isAdmin() {
        return role == AccountRole.ADMIN;
    }

    public boolean ownsAccount(String ownerAccountId) {
        return accountId != null && accountId.equals(ownerAccountId);
    }

    public static AuthenticatedAccount fromRequest(HttpServletRequest httpServletRequest) {
        Object authenticatedAccountAttribute = httpServletRequest.getAttribute(REQUEST_ATTRIBUTE_KEY);
        if (authenticatedAccountAttribute instanceof AuthenticatedAccount authenticatedAccount) {
            return authenticatedAccount;
        }
        throw new MissingApiKeyException();
    }
}
