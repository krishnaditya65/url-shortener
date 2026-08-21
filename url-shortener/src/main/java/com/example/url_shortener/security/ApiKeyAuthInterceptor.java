package com.example.url_shortener.security;

import com.example.url_shortener.exception.InvalidApiKeyException;
import com.example.url_shortener.exception.MissingApiKeyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Authenticates every request it is registered for by resolving the
 * {@code X-API-Key} header to an {@link AuthenticatedAccount} and attaching it
 * as a request attribute for downstream handlers (including the rate limiter).
 */
@Component
@RequiredArgsConstructor
public class ApiKeyAuthInterceptor implements HandlerInterceptor {

    private final ApiAuthenticationService apiAuthenticationService;

    @Value("${app.security.api-key-header}")
    private String apiKeyHeaderName;

    @Override
    public boolean preHandle(HttpServletRequest httpServletRequest,
                             HttpServletResponse httpServletResponse,
                             Object handler) {
        String presentedApiKey = httpServletRequest.getHeader(apiKeyHeaderName);
        if (presentedApiKey == null || presentedApiKey.isBlank()) {
            throw new MissingApiKeyException();
        }
        AuthenticatedAccount authenticatedAccount =
                apiAuthenticationService.resolveAccountByApiKey(presentedApiKey);
        httpServletRequest.setAttribute(AuthenticatedAccount.REQUEST_ATTRIBUTE_KEY, authenticatedAccount);
        return true;
    }
}
